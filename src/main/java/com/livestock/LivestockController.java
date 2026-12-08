package com.livestock;

import java.time.LocalDate;
import java.time.Period;
import java.time.format.DateTimeParseException;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/livestock")
public class LivestockController {

    private final LivestockRepository livestockRepository;
    private final UserRepository userRepository;
    private final PurchaseRequestRepository purchaseRepository;
    private final HealthRecordRepository healthRecordRepository;
    private final MedicationTreatmentRepository medicationTreatmentRepository;
    private final NotificationSupport notifications;
    private final AnimalPhotoStorage photoStorage;
    private final AuthSupport auth;

    public LivestockController(LivestockRepository livestockRepository, UserRepository userRepository,
                               PurchaseRequestRepository purchaseRepository,
                               HealthRecordRepository healthRecordRepository,
                               MedicationTreatmentRepository medicationTreatmentRepository,
                               NotificationSupport notifications,
                                AnimalPhotoStorage photoStorage,
                               AuthSupport auth) {
        this.livestockRepository = livestockRepository;
        this.userRepository = userRepository;
        this.purchaseRepository = purchaseRepository;
        this.healthRecordRepository = healthRecordRepository;
        this.medicationTreatmentRepository = medicationTreatmentRepository;
        this.notifications = notifications;
        this.photoStorage = photoStorage;
        this.auth = auth;
    }

    private String normalizeStatus(String status) {
        if (status == null || status.isBlank()) {
            return "ACTIVE";
        }
        String normalized = status.trim().toUpperCase();
        if ("SOLD".equals(normalized) || "DEAD".equals(normalized) || "ARCHIVED".equals(normalized)) {
            return normalized;
        }
        return "ACTIVE";
    }

    private String statusOrDefault(Livestock animal) {
        return animal.getStatus() == null || animal.getStatus().isBlank()
                ? "ACTIVE" : animal.getStatus().trim().toUpperCase();
    }

    private boolean isActive(Livestock animal) {
        return "ACTIVE".equals(statusOrDefault(animal));
    }

    private boolean containsIgnoreCase(String value, String search) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(search);
    }

    private void ensureIdTagAvailable(String idTag, String excludeId) {
        if (idTag == null || idTag.isBlank()) {
            return;
        }
        String normalized = idTag.trim();
        boolean taken = livestockRepository.findAll().stream()
                .anyMatch(a -> a.getIdTag() != null
                        && a.getIdTag().trim().equalsIgnoreCase(normalized)
                        && (excludeId == null || !excludeId.equals(a.getId())));
        if (taken) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "An animal with ID tag '" + normalized + "' already exists. ID tags must be unique.");
        }
    }

    private void ensureRfidTagAvailable(String rfidTag, String excludeId) {
        if (rfidTag == null || rfidTag.isBlank()) return;
        String normalized = rfidTag.trim();
        if (normalized.length() > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "RFID tag must be 100 characters or fewer.");
        }
        boolean taken = livestockRepository.findAll().stream()
                .anyMatch(a -> a.getRfidTag() != null
                        && a.getRfidTag().trim().equalsIgnoreCase(normalized)
                        && (excludeId == null || !excludeId.equals(a.getId())));
        if (taken) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "An animal with RFID tag '" + normalized + "' already exists. RFID tags must be unique.");
        }
    }

    private void requireNonBuyer(HttpSession session) {
        String role = auth.currentUserRole(session);
        if ("BUYER".equalsIgnoreCase(role)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Buyers cannot manage livestock records");
        }
    }

    @GetMapping({"", "/"})
    public List<Map<String, Object>> list(@RequestParam(name = "q", required = false) String q,
                                          @RequestParam(name = "filter", required = false) String filter,
                                          @RequestParam(name = "sort", required = false) String sort,
                                          @RequestParam(name = "status", required = false) String status,
                                          @RequestParam(name = "species", required = false) String species,
                                          @RequestParam(name = "breed", required = false) String breed,
                                          @RequestParam(name = "gender", required = false) String gender,
                                          @RequestParam(name = "page", defaultValue = "0") int page,
                                          @RequestParam(name = "limit", defaultValue = "50") int limit,
                                          HttpSession session) {
        auth.requireEmail(session);

        String role = auth.currentUserRole(session);
        if ("BUYER".equalsIgnoreCase(role)) return List.of();

        String search = q == null || q.isBlank() ? null : q.trim().toLowerCase(Locale.ROOT);
        String speciesFilter = species == null || species.isBlank() ? null : species.trim();
        String breedFilter = breed == null || breed.isBlank() ? null : breed.trim().toLowerCase(Locale.ROOT);
        String genderFilter = gender == null || gender.isBlank() ? null : gender.trim();
        String statusFilter = status == null ? "" : status.trim().toUpperCase(Locale.ROOT);

        List<Livestock> all = livestockRepository.findAll().stream()
                .filter(animal -> search == null
                        || containsIgnoreCase(animal.getSpecies(), search)
                        || containsIgnoreCase(animal.getBreed(), search)
                        || containsIgnoreCase(animal.getIdTag(), search)
                        || containsIgnoreCase(animal.getRfidTag(), search)
                        || containsIgnoreCase(animal.getColorMarkings(), search))
                .filter(animal -> speciesFilter == null || speciesFilter.equals(animal.getSpecies()))
                .filter(animal -> breedFilter == null || containsIgnoreCase(animal.getBreed(), breedFilter))
                .filter(animal -> genderFilter == null || genderFilter.equals(animal.getGender()))
                .filter(animal -> !"healthy".equalsIgnoreCase(filter)
                        || "Healthy".equalsIgnoreCase(animal.getHealthStatus()))
                .filter(animal -> !"sick".equalsIgnoreCase(filter)
                        || !"Healthy".equalsIgnoreCase(animal.getHealthStatus()))
                .filter(animal -> {
                    if ("SOLD".equals(statusFilter) || "DEAD".equals(statusFilter)
                            || "ARCHIVED".equals(statusFilter)) {
                        return statusFilter.equalsIgnoreCase(statusOrDefault(animal));
                    }
                    return "ALL".equals(statusFilter) || isActive(animal);
                })
                .collect(Collectors.toList());
        Comparator<Livestock> comparator = comparatorFor(sort);
        if (comparator != null) {
            all.sort(comparator);
        }

        int safeLimit = Math.max(1, limit);
        int from = Math.min(Math.max(0, page) * safeLimit, all.size());
        int to = Math.min(from + safeLimit, all.size());

        return all.subList(from, to).stream().map(this::toJson).collect(Collectors.toList());
    }

    @GetMapping("/marketplace")
    public List<Map<String, Object>> marketplace(HttpSession session) {
        String email = auth.requireEmail(session);
        return livestockRepository.findAll().stream()
                .filter(animal -> !Boolean.FALSE.equals(animal.getForSale()))
                .filter(this::isActive)
                .map(animal -> {
                    Map<String, Object> json = toMarketplaceJson(animal);
                    // Surface pending purchase requests so the buyer who made
                    // one sees "waiting for approval" and everyone else sees
                    // that a purchase is already in progress.
                    List<PurchaseRequest> pending = purchaseRepository
                            .findByLivestockIdAndStatus(animal.getId(), PurchaseRequest.STATUS_PENDING);
                    boolean pendingRequest = !pending.isEmpty();
                    boolean ownRequest = email != null && pending.stream().anyMatch(r ->
                            r.getBuyerEmail() != null && r.getBuyerEmail().equalsIgnoreCase(email));
                    json.put("pending_request", pendingRequest);
                    json.put("pending_request_mine", ownRequest);
                    json.put("pending_buyer", pendingRequest ? pending.get(0).getBuyerName() : null);
                    return json;
                })
                .collect(Collectors.toList());
    }

    @GetMapping("/{id}")
    public Map<String, Object> getById(@PathVariable("id") String id, HttpSession session) {
        auth.requireEmail(session);
        Livestock animal = livestockRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Record not found"));
        String role = auth.currentUserRole(session);
        boolean publicListing = isActive(animal)
                && (animal.getForSale() == null || Boolean.TRUE.equals(animal.getForSale()));
        if ("BUYER".equalsIgnoreCase(role) && !publicListing) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Buyers can access active marketplace listings only");
        }
        return "BUYER".equalsIgnoreCase(role) ? toMarketplaceJson(animal) : toJson(animal);
    }

    // Vaccination records due within 30 days (or overdue) for the animals the
    // signed-in user can see; powers the dashboard reminder panel and creates
    // the matching in-app notifications.
    @GetMapping("/vaccinations-due")
    public List<Map<String, Object>> vaccinationsDue(HttpSession session) {
        String email = auth.requireEmail(session);
        String role = auth.currentUserRole(session);
        if ("BUYER".equalsIgnoreCase(role)) {
            return List.of();
        }

        List<Livestock> animals = livestockRepository.findAll();
        List<Map<String, Object>> due = new java.util.ArrayList<>();
        for (HealthRecord record : healthRecordRepository.findAll()) {
            if (!HealthRecordController.isReminderCandidate(record)) {
                continue;
            }
            Livestock animal = animals.stream()
                    .filter(a -> a.getId() != null && a.getId().equals(record.getLivestockId()))
                    .findFirst().orElse(null);
            if (animal == null || !isActive(animal)) {
                continue;
            }
            boolean admin = "ADMIN".equalsIgnoreCase(role);
            String ownerEmail = animal.getCreatedByEmail() != null
                    ? animal.getCreatedByEmail() : animal.getCreatedBy();
            if (!admin && (ownerEmail == null || !ownerEmail.equalsIgnoreCase(email))) {
                continue;
            }

            Integer daysUntilDue = HealthRecordController.daysUntilDue(record);
            Map<String, Object> json = new LinkedHashMap<>();
            json.put("livestock_id", animal.getId());
            json.put("id_tag", animal.getIdTag());
            json.put("species", animal.getSpecies());
            json.put("breed", animal.getBreed());
            json.put("record_type", record.getType());
            json.put("next_due_date", record.getNextDueDate());
            json.put("overdue", daysUntilDue != null && daysUntilDue < 0);
            json.put("days_until_due", daysUntilDue);
            json.put("owner_email", ownerEmail);
            due.add(json);

            String summary = (animal.getSpecies() == null ? "Animal" : animal.getSpecies())
                    + (animal.getIdTag() != null && !animal.getIdTag().isBlank()
                            ? " (" + animal.getIdTag() + ")" : "");
            notifications.notifyHealthTaskDue(ownerEmail, summary, record.getType(),
                    "health?livestockId=" + animal.getId() + "&recordId=" + record.getId());
        }
        return due;
    }

    @GetMapping("/stats")
    public Map<String, Object> stats(HttpSession session) {
        auth.requireEmail(session);

        List<Livestock> all = livestockRepository.findAll();
        String role = auth.currentUserRole(session);
        if ("BUYER".equalsIgnoreCase(role)) all = List.of();
        long healthy = all.stream().filter(a -> "Healthy".equals(a.getHealthStatus())).count();
        long sick = all.stream().filter(a -> a.getHealthStatus() != null && !"Healthy".equals(a.getHealthStatus())).count();
        long speciesCount = all.stream().map(Livestock::getSpecies).filter(Objects::nonNull).distinct().count();
        double avgAge = all.stream().filter(a -> a.getAge() != null).mapToInt(Livestock::getAge).average().orElse(0);
        double avgWeight = all.stream().filter(a -> a.getWeight() != null).mapToDouble(Livestock::getWeight).average().orElse(0);

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("total", all.size());
        stats.put("healthy", healthy);
        stats.put("sick", sick);
        stats.put("species_count", speciesCount);
        stats.put("avg_age", round2(avgAge));
        stats.put("avg_weight", round2(avgWeight));
        return stats;
    }

    @PostMapping({"", "/"})
    public ResponseEntity<Map<String, Object>> create(@RequestBody Livestock animal, HttpSession session) {
        String email = auth.requireEmail(session);
        requireNonBuyer(session);

        boolean newlyListed = Boolean.TRUE.equals(animal.getForSale())
                && !Boolean.TRUE.equals(existing.getForSale());
        boolean beingMarkedSold = animal.getStatus() != null
                && "SOLD".equals(normalizeStatus(animal.getStatus()))
                && !"SOLD".equals(statusOrDefault(existing));
        if (newlyListed || beingMarkedSold) {
            assertNoActiveMedicationWithdrawal(existing.getId());
        }

        Integer computedAge = calculateAgeFromDateOfBirth(animal.getDateOfBirth());
        if (computedAge == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Date of birth is required in YYYY-MM-DD format and cannot be in the future");
        }
        ensureIdTagAvailable(animal.getIdTag(), null);
        ensureRfidTagAvailable(animal.getRfidTag(), null);
        validateAnimalRelationships(animal, null);

        // An admin must assign the animal to a seller (a USER account); everyone
        // else owns the records they create.
        String creatorEmail = email;
        String creatorName = UserDisplayNameSupport.resolve(userRepository, email);
        if ("ADMIN".equalsIgnoreCase(auth.currentUserRole(session))) {
            User seller = requireSeller(animal.getOwnerEmail());
            creatorEmail = seller.getEmail();
            creatorName = seller.getName() != null && !seller.getName().isBlank()
                    ? seller.getName() : seller.getEmail();
        }

        Date now = new Date();
        animal.setId(null);
        animal.setAge(computedAge);
        animal.setStatus(normalizeStatus(animal.getStatus()));
        animal.setCreatedBy(creatorName);
        animal.setUpdatedBy(creatorName);
        animal.setCreatedByEmail(creatorEmail);
        animal.setUpdatedByEmail(creatorEmail);
        animal.setRegistrationDate(now);
        animal.setOwnershipHistory(new java.util.ArrayList<>(List.of(ownershipEvent(
                null, creatorEmail, now, email, "Animal registered"))));
        animal.setCreatedAt(now);
        animal.setUpdatedAt(now);
        saveHandlingDuplicateIdTag(animal);

        Map<String, Object> response = success("Record saved successfully", HttpStatus.CREATED.value());
        response.put("id", animal.getId());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PutMapping("/{id}")
    public Map<String, Object> update(@PathVariable("id") String id, @RequestBody Livestock animal, HttpSession session) {
        String email = auth.requireEmail(session);
        requireNonBuyer(session);
        Livestock existing = requireOwnedRecord(id, session, email);

        Integer computedAge = calculateAgeFromDateOfBirth(animal.getDateOfBirth());
        if (computedAge == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Date of birth is required in YYYY-MM-DD format and cannot be in the future");
        }

        existing.setSpecies(animal.getSpecies());
        existing.setBreed(animal.getBreed());
        existing.setAge(computedAge);
        existing.setWeight(animal.getWeight());
        existing.setHealthStatus(animal.getHealthStatus());
        existing.setGender(animal.getGender());
        existing.setClassification(animal.getClassification());
        existing.setDateOfBirth(animal.getDateOfBirth());
        existing.setAcquisitionDate(animal.getAcquisitionDate());
        existing.setProductionType(animal.getProductionType());
        existing.setVaccinationStatus(animal.getVaccinationStatus());
        existing.setLocation(animal.getLocation());
        if (animal.getRfidTag() != null) {
            existing.setRfidTag(animal.getRfidTag());
            ensureRfidTagAvailable(existing.getRfidTag(), id);
        }
        existing.setColorMarkings(animal.getColorMarkings());
        existing.setDamId(animal.getDamId());
        existing.setSireId(animal.getSireId());
        validateAnimalRelationships(existing, id);
        // The ID tag is immutable once the record exists, so an update never
        // changes it and never re-checks it for uniqueness.
        existing.setNotes(animal.getNotes());
        if (animal.getForSale() != null) {
            existing.setForSale(animal.getForSale());
        }
        existing.setPrice(animal.getPrice());
        // Only change the lifecycle status when one was explicitly provided so a
        // partial update never silently reactivates a Sold/Dead record
        if (animal.getStatus() != null && !animal.getStatus().isBlank()) {
            existing.setStatus(normalizeStatus(animal.getStatus()));
        } else if (existing.getStatus() == null || existing.getStatus().isBlank()) {
            existing.setStatus("ACTIVE");
        }

        // An admin may reassign the record to a different seller (USER account)
        if ("ADMIN".equalsIgnoreCase(auth.currentUserRole(session))
                && animal.getOwnerEmail() != null && !animal.getOwnerEmail().isBlank()) {
            User seller = requireSeller(animal.getOwnerEmail());
            if (!seller.getEmail().equalsIgnoreCase(existing.getCreatedByEmail() == null
                    ? existing.getCreatedBy() : existing.getCreatedByEmail())) {
                if (existing.getOwnershipHistory() == null) existing.setOwnershipHistory(new java.util.ArrayList<>());
                existing.getOwnershipHistory().add(ownershipEvent(
                        existing.getCreatedByEmail() == null ? existing.getCreatedBy() : existing.getCreatedByEmail(),
                        seller.getEmail(), new Date(), email, "Ownership reassigned by administrator"));
            }
            existing.setCreatedByEmail(seller.getEmail());
            existing.setCreatedBy(seller.getName() != null && !seller.getName().isBlank()
                    ? seller.getName() : seller.getEmail());
        }

        existing.setUpdatedBy(UserDisplayNameSupport.resolve(userRepository, email));
        existing.setUpdatedByEmail(email);
        existing.setUpdatedAt(new Date());
        saveHandlingDuplicateIdTag(existing);

        return success("Record updated successfully", HttpStatus.OK.value());
    }

    @PutMapping("/{id}/status")
    public Map<String, Object> updateStatus(@PathVariable("id") String id,
                                            @RequestBody Map<String, String> input,
                                            HttpSession session) {
        String email = auth.requireEmail(session);
        requireNonBuyer(session);
        Livestock existing = requireOwnedRecord(id, session, email);

        String requested = input.getOrDefault("status", "");
        String normalized = requested == null ? "" : requested.trim().toUpperCase();
        // Only allow marking a live animal as dead or undoing that (back to
        // active); SOLD stays managed by the purchase flow.
        if (!"DEAD".equals(normalized) && !"ACTIVE".equals(normalized) && !"ARCHIVED".equals(normalized)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Status must be ACTIVE, DEAD or ARCHIVED");
        }
        if ("SOLD".equals(statusOrDefault(existing))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "A sold animal cannot change status");
        }

        existing.setStatus(normalized);
        existing.setUpdatedBy(UserDisplayNameSupport.resolve(userRepository, email));
        existing.setUpdatedByEmail(email);
        existing.setUpdatedAt(new Date());
        livestockRepository.save(existing);
        return success("Animal marked as " + normalized.toLowerCase(), HttpStatus.OK.value());
    }

    @DeleteMapping("/{id}")
    public Map<String, Object> delete(@PathVariable("id") String id, HttpSession session) {        String email = auth.requireEmail(session);
        requireNonBuyer(session);
        Livestock existing = requireOwnedRecord(id, session, email);
        if (medicationTreatmentRepository.existsByLivestockId(existing.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This animal has medication treatment and withdrawal history and cannot be deleted; archive it instead");
        }
        livestockRepository.delete(existing);
        try {
            healthRecordRepository.deleteByLivestockId(existing.getId());
        } catch (Exception e) {
            System.err.println("Could not clean up health records for animal "
                    + existing.getId() + ": " + e.getMessage());
        }
        try {
            if (existing.getPhotoUrls() != null) {
                for (String photoUrl : existing.getPhotoUrls()) {
                    String photoId = photoUrl == null ? "" : photoUrl.substring(photoUrl.lastIndexOf('/') + 1);
                    if (!photoId.isBlank()) photoStorage.delete(photoId);
                }
            }
        } catch (Exception e) {
            System.err.println("Could not clean up photos for animal "
                    + existing.getId() + ": " + e.getMessage());
        }
        return success("Record deleted successfully", HttpStatus.OK.value());
    }

    // The unique id_tag index protects against concurrent creates that both
    // pass the application-level check; translate the duplicate-key error
    // into the same 409 the check produces.

    private void assertNoActiveMedicationWithdrawal(String livestockId) {
        LocalDate today = LocalDate.now();
        boolean active = medicationTreatmentRepository.findByLivestockId(livestockId).stream()
                .anyMatch(t -> LocalDate.parse(t.getMeatReleaseDate()).isAfter(today)
                        || LocalDate.parse(t.getMilkReleaseDate()).isAfter(today));
        if (active) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This animal is within a medication withdrawal period and cannot be listed or marked sold until its release dates have passed");
        }
    }

    private void saveHandlingDuplicateIdTag(Livestock animal) {
        try {
            livestockRepository.save(animal);
        } catch (org.springframework.dao.DataIntegrityViolationException e) {
            String detail = e.getMessage() == null ? "" : e.getMessage();
            if (detail.contains("livestock_rfid_tag_normalized_uq") || detail.contains("rfid_tag_normalized")) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "An animal with RFID tag '" + (animal.getRfidTag() == null ? "" : animal.getRfidTag().trim())
                                + "' already exists. RFID tags must be unique.");
            }
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "An animal with ID tag '" + (animal.getIdTag() == null ? "" : animal.getIdTag().trim())
                            + "' already exists. ID tags must be unique.");
        }
    }

    private boolean isOwnedBy(Livestock animal, String email) {
        if (animal == null || email == null) return false;
        String ownerEmail = animal.getCreatedByEmail();
        if (ownerEmail != null && ownerEmail.equalsIgnoreCase(email)) return true;
        String createdBy = animal.getCreatedBy();
        if (createdBy == null) return false;
        return createdBy.equalsIgnoreCase(email)
                || createdBy.equalsIgnoreCase(UserDisplayNameSupport.resolve(userRepository, email));
    }

    private Map<String, Object> ownershipEvent(String from, String to, Date changedAt,
                                               String changedBy, String reason) {
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("from_owner", from);
        event.put("to_owner", to);
        event.put("changed_at", changedAt);
        event.put("changed_by", changedBy);
        event.put("reason", reason);
        return event;
    }

    private void validateAnimalRelationships(Livestock animal, String currentId) {
        validateParent(animal.getDamId(), currentId, animal, "Female", "dam");
        validateParent(animal.getSireId(), currentId, animal, "Male", "sire");
        if (animal.getDamId() != null && animal.getDamId().equals(animal.getSireId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Dam and sire must be different animals");
        }
    }

    private void validateParent(String parentId, String currentId, Livestock animal,
                                String requiredGender, String relationship) {
        if (parentId == null || parentId.isBlank()) return;
        if (parentId.equals(currentId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An animal cannot be its own " + relationship);
        }
        Livestock parent = livestockRepository.findById(parentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Selected " + relationship + " was not found"));
        if (animal.getSpecies() == null || parent.getSpecies() == null
                || !animal.getSpecies().equalsIgnoreCase(parent.getSpecies())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "The " + relationship + " must be the same species");
        }
        if (parent.getGender() == null || !requiredGender.equalsIgnoreCase(parent.getGender())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "The selected " + relationship + " must be " + requiredGender.toLowerCase());
        }
    }

    private User requireSeller(String ownerEmail) {
        if (ownerEmail == null || ownerEmail.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Admins must assign the animal to a seller (owner_email is required)");
        }
        String normalized = ownerEmail.trim();
        Optional<User> seller = userRepository.findAll().stream()
                .filter(u -> u.getEmail() != null && u.getEmail().equalsIgnoreCase(normalized))
                .findFirst();
        if (seller.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Seller '" + normalized + "' was not found. The user must sign in at least once.");
        }
        String role = auth.normalizeRole(seller.get().getRole());
        if (!"USER".equals(role)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Animals can only be assigned to sellers (users with the USER role)");
        }
        return seller.get();
    }

    private Livestock requireOwnedRecord(String id, HttpSession session, String email) {        Optional<Livestock> found = livestockRepository.findById(id);
        if (found.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Record not found");
        }
        Livestock existing = found.get();
        String role = auth.currentUserRole(session);
        String ownerEmail = existing.getCreatedByEmail() != null ? existing.getCreatedByEmail() : existing.getCreatedBy();
        if (!"ADMIN".equalsIgnoreCase(role)
                && (ownerEmail == null || !email.equalsIgnoreCase(ownerEmail))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only modify your own records");
        }
        return existing;
    }

    private Comparator<Livestock> comparatorFor(String sort) {
        if ("age_desc".equals(sort)) {
            return Comparator.comparing(Livestock::getAge, Comparator.nullsLast(Comparator.reverseOrder()));
        }
        if ("weight_desc".equals(sort)) {
            return Comparator.comparing(Livestock::getWeight, Comparator.nullsLast(Comparator.reverseOrder()));
        }
        return null; // default: insertion order
    }

    private Integer calculateAgeFromDateOfBirth(String dateOfBirth) {
        if (dateOfBirth == null || dateOfBirth.isBlank()) {
            return null;
        }
        try {
            LocalDate dob = LocalDate.parse(dateOfBirth.trim());
            LocalDate today = LocalDate.now();
            if (dob.isAfter(today)) {
                return null;
            }
            return Period.between(dob, today).getYears();
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private Map<String, Object> success(String message, int status) {
        return ApiResponseSupport.success(message, status);
    }

    private Map<String, Object> toMarketplaceJson(Livestock animal) {
        Map<String, Object> json = toJson(animal);
        json.remove("ownership_history");
        json.remove("created_by_email");
        json.remove("updated_by_email");
        json.remove("updated_by");
        json.remove("notes");
        return json;
    }

    private Map<String, Object> toJson(Livestock a) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("id", a.getId());
        json.put("species", a.getSpecies());
        json.put("breed", a.getBreed());
        json.put("age", a.getAge());
        json.put("weight", a.getWeight());
        json.put("health_status", a.getHealthStatus());
        json.put("gender", a.getGender() != null ? a.getGender() : "N/A");
        json.put("classification", a.getClassification() != null ? a.getClassification() : "N/A");
        json.put("date", a.getRegistrationDate());
        json.put("date_of_birth", a.getDateOfBirth());
        json.put("acquisition_date", a.getAcquisitionDate());
        json.put("production_type", a.getProductionType());
        json.put("vaccination_status", a.getVaccinationStatus());
        json.put("location", a.getLocation());
        json.put("color_markings", a.getColorMarkings());
        json.put("dam_id", a.getDamId());
        json.put("sire_id", a.getSireId());
        json.put("offspring_ids", livestockRepository.findAll().stream()
                .filter(child -> a.getId() != null && (a.getId().equals(child.getDamId())
                        || a.getId().equals(child.getSireId())))
                .map(Livestock::getId).filter(Objects::nonNull).toList());
        json.put("ownership_history", a.getOwnershipHistory() == null ? List.of() : a.getOwnershipHistory());
        json.put("id_tag", a.getIdTag());
        json.put("rfid_tag", a.getRfidTag());
        json.put("notes", a.getNotes());
        json.put("created_by", a.getCreatedBy());
        json.put("updated_by", a.getUpdatedBy());
        json.put("created_by_email", a.getCreatedByEmail());
        json.put("updated_by_email", a.getUpdatedByEmail());
        json.put("created_at", a.getCreatedAt());
        json.put("updated_at", a.getUpdatedAt());
        json.put("for_sale", a.getForSale() == null || a.getForSale());
        json.put("price", a.getPrice());
        json.put("status", statusOrDefault(a));
        json.put("photo_urls", a.getPhotoUrls() == null ? List.of() : a.getPhotoUrls());
        return json;
    }
}
