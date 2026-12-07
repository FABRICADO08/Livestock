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
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import jakarta.servlet.http.HttpSession;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.gridfs.GridFsTemplate;
import org.springframework.http.HttpStatus;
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
    private final NotificationSupport notifications;
    private final MongoTemplate mongoTemplate;
    private final GridFsTemplate gridFsTemplate;
    private final AuthSupport auth;

    public LivestockController(LivestockRepository livestockRepository, UserRepository userRepository,
                               PurchaseRequestRepository purchaseRepository,
                               HealthRecordRepository healthRecordRepository,
                               NotificationSupport notifications,
                               MongoTemplate mongoTemplate, GridFsTemplate gridFsTemplate,
                               AuthSupport auth) {
        this.livestockRepository = livestockRepository;
        this.userRepository = userRepository;
        this.purchaseRepository = purchaseRepository;
        this.healthRecordRepository = healthRecordRepository;
        this.notifications = notifications;
        this.mongoTemplate = mongoTemplate;
        this.gridFsTemplate = gridFsTemplate;
        this.auth = auth;
    }

    private String normalizeStatus(String status) {
        if (status == null || status.isBlank()) {
            return "ACTIVE";
        }
        String normalized = status.trim().toUpperCase();
        if ("SOLD".equals(normalized) || "DEAD".equals(normalized)) {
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
        boolean taken = livestockRepository.findAll().stream()
                .anyMatch(a -> a.getRfidTag() != null
                        && a.getRfidTag().trim().equalsIgnoreCase(normalized)
                        && (excludeId == null || !excludeId.equals(a.getId())));
        if (taken) throw new ResponseStatusException(HttpStatus.CONFLICT,
                "An animal with RFID tag '" + normalized + "' already exists.");
    }

    private void validateAnimalProfile(Livestock animal) {
        if (animal.getSpecies() == null || animal.getSpecies().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Species is required.");
        }
        validateLength("Species", animal.getSpecies(), 80);
        validateLength("Breed", animal.getBreed(), 100);
        validateLength("RFID tag", animal.getRfidTag(), 100);
        validateLength("Colour", animal.getColour(), 80);
        validateLength("Markings", animal.getMarkings(), 500);
        validateLength("Location", animal.getLocation(), 160);
        if (animal.getGender() != null && !animal.getGender().isBlank()
                && !List.of("Male", "Female", "Unknown", "N/A").contains(animal.getGender().trim())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Gender must be Male, Female or Unknown.");
        }
        if (animal.getAcquisitionDate() != null && !animal.getAcquisitionDate().isBlank()) {
            try {
                LocalDate acquisition = LocalDate.parse(animal.getAcquisitionDate().trim());
                LocalDate birth = LocalDate.parse(animal.getDateOfBirth().trim());
                if (acquisition.isBefore(birth)) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                            "Acquisition date cannot be before the animal's date of birth.");
                }
            } catch (DateTimeParseException e) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Acquisition date must use YYYY-MM-DD format.");
            }
        }
    }

    private void validateLength(String field, String value, int maximum) {
        if (value != null && value.length() > maximum) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    field + " must be " + maximum + " characters or fewer.");
        }
    }

    private void validateAnimalRelationships(Livestock animal, String currentId) {
        if (animal.getDamId() != null && !animal.getDamId().isBlank()) {
            if (animal.getDamId().equals(currentId)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An animal cannot be its own dam.");
            }
            if (!ObjectId.isValid(animal.getDamId())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Dam reference is invalid.");
            Livestock dam = livestockRepository.findById(animal.getDamId()).orElseThrow(() ->
                    new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selected dam was not found."));
            if (dam.getGender() != null && !"Female".equalsIgnoreCase(dam.getGender())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The selected dam must be female.");
            }
            if (animal.getSpecies() != null && dam.getSpecies() != null
                    && !animal.getSpecies().equalsIgnoreCase(dam.getSpecies())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Dam and offspring must be the same species.");
            }
        }
        if (animal.getSireId() != null && !animal.getSireId().isBlank()) {
            if (animal.getSireId().equals(currentId)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An animal cannot be its own sire.");
            }
            if (!ObjectId.isValid(animal.getSireId())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Sire reference is invalid.");
            Livestock sire = livestockRepository.findById(animal.getSireId()).orElseThrow(() ->
                    new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selected sire was not found."));
            if (sire.getGender() != null && !"Male".equalsIgnoreCase(sire.getGender())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The selected sire must be male.");
            }
            if (animal.getSpecies() != null && sire.getSpecies() != null
                    && !animal.getSpecies().equalsIgnoreCase(sire.getSpecies())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Sire and offspring must be the same species.");
            }
        }
        if (animal.getDamId() != null && animal.getDamId().equals(animal.getSireId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Dam and sire must be different animals.");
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
                                          @RequestParam(name = "include_archived", defaultValue = "false") boolean includeArchived,
                                          @RequestParam(name = "page", defaultValue = "0") int page,
                                          @RequestParam(name = "limit", defaultValue = "50") int limit,
                                          HttpSession session) {
        auth.requireEmail(session);
        if ("BUYER".equalsIgnoreCase(auth.currentUserRole(session))) return List.of();

        Query query = new Query();
        if (!includeArchived) query.addCriteria(Criteria.where("archived").ne(true));
        if (q != null && !q.trim().isEmpty()) {
            Pattern pattern = Pattern.compile(Pattern.quote(q.trim()), Pattern.CASE_INSENSITIVE);
            query.addCriteria(new Criteria().orOperator(
                    Criteria.where("species").regex(pattern),
                    Criteria.where("breed").regex(pattern),
                    Criteria.where("id_tag").regex(pattern),
                    Criteria.where("rfid_tag").regex(pattern),
                    Criteria.where("colour").regex(pattern),
                    Criteria.where("markings").regex(pattern)));
        }
        if (species != null && !species.isBlank()) query.addCriteria(Criteria.where("species").is(species.trim()));
        if (breed != null && !breed.isBlank()) query.addCriteria(Criteria.where("breed").regex(Pattern.quote(breed.trim()), "i"));
        if (gender != null && !gender.isBlank()) query.addCriteria(Criteria.where("gender").is(gender.trim()));

        if ("healthy".equalsIgnoreCase(filter)) {
            query.addCriteria(Criteria.where("health_status").is("Healthy"));
        } else if ("sick".equalsIgnoreCase(filter)) {
            query.addCriteria(Criteria.where("health_status").ne("Healthy"));
        }

        // By default the list only shows live (ACTIVE) animals; Sold/Dead are
        // separated out and only returned when explicitly requested.
        String statusFilter = status == null ? "" : status.trim().toUpperCase();
        if ("SOLD".equals(statusFilter) || "DEAD".equals(statusFilter)) {
            query.addCriteria(Criteria.where("status").is(statusFilter));
        } else if (!"ALL".equals(statusFilter)) {
            query.addCriteria(new Criteria().orOperator(
                    Criteria.where("status").is("ACTIVE"),
                    Criteria.where("status").exists(false),
                    Criteria.where("status").is(null),
                    Criteria.where("status").is("")));
        }

        List<Livestock> all = mongoTemplate.find(query, Livestock.class);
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
        Query query = new Query();
        query.addCriteria(Criteria.where("for_sale").ne(Boolean.FALSE));
        query.addCriteria(Criteria.where("archived").ne(true));
        return mongoTemplate.find(query, Livestock.class).stream()
                .filter(this::isActive)
                .map(animal -> {
                    Map<String, Object> json = toJson(animal);
                    json.put("dam_id", null);
                    json.put("sire_id", null);
                    json.put("ownership_history", List.of());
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
        String role = auth.currentUserRole(session);
        Livestock animal = livestockRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Record not found"));
        if ("BUYER".equalsIgnoreCase(role)
                && (!isActive(animal) || animal.isArchived() || Boolean.FALSE.equals(animal.getForSale()))) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Record not found");
        }
        Map<String, Object> json = toJson(animal);
        if ("BUYER".equalsIgnoreCase(role)) {
            json.put("dam_id", null);
            json.put("sire_id", null);
            json.put("ownership_history", List.of());
        }
        json.put("offspring_ids", livestockRepository.findAll().stream()
                .filter(child -> child.getId() != null && !child.getId().equals(animal.getId()))
                .filter(child -> id.equals(child.getDamId()) || id.equals(child.getSireId()))
                .filter(child -> !"BUYER".equalsIgnoreCase(role)
                        || (isActive(child) && !child.isArchived() && !Boolean.FALSE.equals(child.getForSale())))
                .map(Livestock::getId)
                .toList());
        return json;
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
            notifications.notifyVaccinationDue(ownerEmail, summary, "health?livestockId=" + animal.getId());
        }
        return due;
    }

    @GetMapping("/stats")
    public Map<String, Object> stats(HttpSession session) {
        auth.requireEmail(session);

        List<Livestock> all = livestockRepository.findAll().stream()
                .filter(animal -> !animal.isArchived())
                .toList();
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
    public Map<String, Object> create(@RequestBody Livestock animal, HttpSession session) {
        String email = auth.requireEmail(session);
        requireNonBuyer(session);

        Integer computedAge = calculateAgeFromDateOfBirth(animal.getDateOfBirth());
        if (computedAge == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Date of birth is required in YYYY-MM-DD format and cannot be in the future");
        }
        validateAnimalProfile(animal);
        ensureIdTagAvailable(animal.getIdTag(), null);
        ensureRfidTagAvailable(animal.getRfidTag(), null);
        validateAnimalRelationships(animal, null);

        // An admin must assign the animal to a seller (a USER account); everyone
        // else owns the records they create.
        String creatorEmail = email;
        String creatorName = UserDisplayNameSupport.resolve(mongoTemplate, email);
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
        animal.setArchived(false);
        animal.setCreatedBy(creatorName);
        animal.setUpdatedBy(creatorName);
        animal.setCreatedByEmail(creatorEmail);
        animal.setUpdatedByEmail(creatorEmail);
        animal.setRegistrationDate(now);
        Map<String, Object> initialOwner = new LinkedHashMap<>();
        initialOwner.put("owner_name", creatorName);
        initialOwner.put("owner_email", creatorEmail);
        initialOwner.put("started_at", now);
        initialOwner.put("reason", "Animal registered");
        animal.setOwnershipHistory(new java.util.ArrayList<>(List.of(initialOwner)));
        animal.setCreatedAt(now);
        animal.setUpdatedAt(now);
        saveHandlingDuplicateIdTag(animal);

        Map<String, Object> response = success("Record saved successfully", HttpStatus.CREATED.value());
        response.put("id", animal.getId());
        return response;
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

        validateAnimalProfile(animal);
        existing.setSpecies(animal.getSpecies());
        existing.setBreed(animal.getBreed());
        existing.setRfidTag(animal.getRfidTag());
        existing.setColour(animal.getColour());
        existing.setMarkings(animal.getMarkings());
        existing.setDamId(animal.getDamId());
        existing.setSireId(animal.getSireId());
        ensureRfidTagAvailable(animal.getRfidTag(), id);
        validateAnimalRelationships(animal, id);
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
            String previousEmail = existing.getCreatedByEmail();
            String previousName = existing.getCreatedBy();
            if (previousEmail == null || !previousEmail.equalsIgnoreCase(seller.getEmail())) {
                Map<String, Object> transfer = new LinkedHashMap<>();
                transfer.put("owner_name", seller.getName() != null && !seller.getName().isBlank() ? seller.getName() : seller.getEmail());
                transfer.put("owner_email", seller.getEmail());
                transfer.put("previous_owner_name", previousName);
                transfer.put("previous_owner_email", previousEmail);
                transfer.put("started_at", new Date());
                transfer.put("reason", "Ownership reassigned by administrator");
                List<Map<String, Object>> history = new java.util.ArrayList<>(existing.getOwnershipHistory());
                history.add(transfer);
                existing.setOwnershipHistory(history);
                existing.setCreatedByEmail(seller.getEmail());
                existing.setCreatedBy(seller.getName() != null && !seller.getName().isBlank()
                        ? seller.getName() : seller.getEmail());
            }
        }

        existing.setUpdatedBy(UserDisplayNameSupport.resolve(mongoTemplate, email));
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
        if (!"DEAD".equals(normalized) && !"ACTIVE".equals(normalized)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Status must be DEAD or ACTIVE");
        }
        if ("SOLD".equals(statusOrDefault(existing))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "A sold animal cannot change status");
        }

        existing.setStatus(normalized);
        existing.setUpdatedBy(UserDisplayNameSupport.resolve(mongoTemplate, email));
        existing.setUpdatedByEmail(email);
        existing.setUpdatedAt(new Date());
        livestockRepository.save(existing);
        return success("Animal marked as " + normalized.toLowerCase(), HttpStatus.OK.value());
    }


    @PutMapping("/{id}/archive")
    public Map<String, Object> archive(@PathVariable("id") String id, HttpSession session) {
        String email = auth.requireEmail(session);
        requireNonBuyer(session);
        Livestock existing = requireOwnedRecord(id, session, email);
        existing.setArchived(true);
        existing.setArchivedAt(new Date());
        existing.setUpdatedBy(UserDisplayNameSupport.resolve(mongoTemplate, email));
        existing.setUpdatedByEmail(email);
        existing.setUpdatedAt(new Date());
        livestockRepository.save(existing);
        return success("Animal archived successfully", HttpStatus.OK.value());
    }

    @PutMapping("/{id}/restore")
    public Map<String, Object> restore(@PathVariable("id") String id, HttpSession session) {
        String email = auth.requireEmail(session);
        requireNonBuyer(session);
        Livestock existing = requireOwnedRecord(id, session, email);
        existing.setArchived(false);
        existing.setRestoredAt(new Date());
        existing.setUpdatedBy(UserDisplayNameSupport.resolve(mongoTemplate, email));
        existing.setUpdatedByEmail(email);
        existing.setUpdatedAt(new Date());
        livestockRepository.save(existing);
        return success("Animal restored successfully", HttpStatus.OK.value());
    }

    @DeleteMapping("/{id}")
    public Map<String, Object> delete(@PathVariable("id") String id, HttpSession session) {        String email = auth.requireEmail(session);
        requireNonBuyer(session);
        Livestock existing = requireOwnedRecord(id, session, email);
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
                    if (ObjectId.isValid(photoId)) {
                        gridFsTemplate.delete(new Query(Criteria.where("_id").is(new ObjectId(photoId))));
                    }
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
    private void saveHandlingDuplicateIdTag(Livestock animal) {
        try {
            livestockRepository.save(animal);
        } catch (org.springframework.dao.DuplicateKeyException e) {
            boolean rfidConflict = e.getMessage() != null && e.getMessage().contains("rfid_tag_normalized");
            String message = rfidConflict
                    ? "An animal with RFID tag '" + (animal.getRfidTag() == null ? "" : animal.getRfidTag().trim()) + "' already exists."
                    : "An animal with ID tag '" + (animal.getIdTag() == null ? "" : animal.getIdTag().trim())
                            + "' already exists. ID tags must be unique.";
            throw new ResponseStatusException(HttpStatus.CONFLICT, message);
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

    private Map<String, Object> toJson(Livestock a) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("id", a.getId());
        json.put("species", a.getSpecies());
        json.put("breed", a.getBreed());
        json.put("rfid_tag", a.getRfidTag());
        json.put("colour", a.getColour());
        json.put("markings", a.getMarkings());
        json.put("dam_id", a.getDamId());
        json.put("sire_id", a.getSireId());
        json.put("ownership_history", a.getOwnershipHistory() == null ? List.of() : a.getOwnershipHistory());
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
        json.put("id_tag", a.getIdTag());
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
        json.put("archived", a.isArchived());
        json.put("archived_at", a.getArchivedAt());
        json.put("restored_at", a.getRestoredAt());
        json.put("photo_urls", a.getPhotoUrls() == null ? List.of() : a.getPhotoUrls());
        return json;
    }
}
