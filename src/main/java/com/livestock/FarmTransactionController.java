package com.livestock;

import jakarta.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/finance/transactions")
public class FarmTransactionController {
    private final FarmTransactionRepository transactions;
    private final LivestockRepository livestock;
    private final UserRepository users;
    private final FarmTransactionAllocationRepository allocations;
    private final AuthSupport auth;

    public FarmTransactionController(FarmTransactionRepository transactions,
            LivestockRepository livestock, UserRepository users,
            FarmTransactionAllocationRepository allocations, AuthSupport auth) {
        this.transactions = transactions;
        this.livestock = livestock;
        this.users = users;
        this.allocations = allocations;
        this.auth = auth;
    }

    @GetMapping
    public Map<String, Object> list(
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String type,
            @RequestParam(name = "farm_owner", required = false) String farmOwnerValue,
            HttpSession session) {
        String email = auth.requireEmail(session);
        String role = requireStaff(session);
        LocalDate fromDate = parseDate(from, "from");
        LocalDate toDate = parseDate(to, "to");
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw badRequest("from must be on or before to");
        }
        String farmOwner = "ADMIN".equals(role)
                ? blankToNull(farmOwnerValue) : resolveFarmOwner(farmOwnerValue, email, role, null);
        if (farmOwner != null && "ALL".equalsIgnoreCase(farmOwner)) farmOwner = null;
        final String selectedFarmOwner = farmOwner;
        List<FarmTransaction> visible = "ADMIN".equals(role)
                ? transactions.findAll().stream()
                    .filter(item -> selectedFarmOwner == null || item.getOwnerEmail().equalsIgnoreCase(selectedFarmOwner))
                    .toList()
                : transactions.findByOwnerEmailIgnoreCaseOrderByTransactionDateDescCreatedAtDesc(email);

        String categoryFilter = blankToNull(category);
        String typeFilter = blankToNull(type);
        if (typeFilter != null && !List.of("INCOME", "EXPENSE").contains(typeFilter.toUpperCase(Locale.ROOT))) {
            throw badRequest("type must be INCOME or EXPENSE");
        }
        List<String> categories = visible.stream().map(FarmTransaction::getCategory).distinct().sorted().toList();
        List<FarmTransaction> filtered = visible.stream()
                .filter(item -> fromDate == null || !LocalDate.parse(item.getTransactionDate()).isBefore(fromDate))
                .filter(item -> toDate == null || !LocalDate.parse(item.getTransactionDate()).isAfter(toDate))
                .filter(item -> categoryFilter == null || item.getCategory().equalsIgnoreCase(categoryFilter))
                .filter(item -> typeFilter == null || item.getType().equalsIgnoreCase(typeFilter))
                .sorted(Comparator.comparing(FarmTransaction::getTransactionDate).reversed()
                        .thenComparing(FarmTransaction::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("transactions", filtered.stream().map(this::toJson).toList());
        response.put("totals_by_currency", totalsByCurrency(filtered));
        response.put("transaction_count", filtered.size());
        response.put("categories", categories);
        response.put("farm_options", farmOptions(email, role));
        response.put("filters", Map.of(
                "from", fromDate == null ? "" : fromDate.toString(),
                "to", toDate == null ? "" : toDate.toString(),
                "category", categoryFilter == null ? "" : categoryFilter,
                "type", typeFilter == null ? "ALL" : typeFilter.toUpperCase(Locale.ROOT),
                "farm_owner", farmOwner == null ? "ALL" : farmOwner));
        return response;
    }

    @PostMapping
    @Transactional
    public Map<String, Object> create(@RequestBody FarmTransactionInput input, HttpSession session) {
        String email = auth.requireEmail(session);
        String role = requireStaff(session);
        validate(input);
        String owner = resolveFarmOwner(input.farm_owner(), email, role, null);
        validateAnimalOwner(input.livestock_id(), owner);
        FarmTransaction transaction = new FarmTransaction();
        applyInput(transaction, input);
        transaction.setOwnerEmail(owner);
        return toJson(transactions.save(transaction));
    }

    @PutMapping("/{id}")
    @Transactional
    public Map<String, Object> update(@PathVariable String id,
            @RequestBody FarmTransactionInput input, HttpSession session) {
        String email = auth.requireEmail(session);
        String role = requireStaff(session);
        FarmTransaction existing = ownedTransaction(id, email, role);
        validate(input);
        List<FarmTransactionAllocation> existingAllocations = allocations.findByTransactionIdOrderByCreatedAtAsc(id);
        if (!existingAllocations.isEmpty()) {
            if (blankToNull(input.livestock_id()) != null) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Remove group allocations before assigning the transaction directly to one animal");
            }
            BigDecimal allocatedTotal = existingAllocations.stream()
                    .map(FarmTransactionAllocation::getAllocatedAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            if (allocatedTotal.compareTo(input.amount()) > 0) {
                throw badRequest("Transaction amount cannot be lower than its existing animal allocations");
            }
        }
        String owner = resolveFarmOwner(input.farm_owner(), email, role, existing.getOwnerEmail());
        if (!existingAllocations.isEmpty() && !existing.getOwnerEmail().equalsIgnoreCase(owner)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "A transaction with animal allocations cannot be moved to another farm");
        }
        validateAnimalOwner(input.livestock_id(), owner);
        applyInput(existing, input);
        existing.setOwnerEmail(owner);
        return toJson(transactions.save(existing));
    }

    @DeleteMapping("/{id}")
    @Transactional
    public Map<String, Object> delete(@PathVariable String id, HttpSession session) {
        String email = auth.requireEmail(session);
        String role = requireStaff(session);
        FarmTransaction existing = ownedTransaction(id, email, role);
        transactions.delete(existing);
        return Map.of("success", true, "id", id);
    }

    private void applyInput(FarmTransaction transaction, FarmTransactionInput input) {
        transaction.setType(input.type().trim().toUpperCase(Locale.ROOT));
        transaction.setTransactionDate(LocalDate.parse(input.transaction_date().trim()).toString());
        transaction.setAmount(input.amount().setScale(2, RoundingMode.UNNECESSARY));
        transaction.setCurrency(blankToNull(input.currency()) == null
                ? "ZAR" : input.currency().trim().toUpperCase(Locale.ROOT));
        transaction.setCategory(input.category().trim());
        transaction.setDescription(blankToNull(input.description()));
        transaction.setPaymentMethod(blankToNull(input.payment_method()));
        transaction.setLivestockId(blankToNull(input.livestock_id()));
        transaction.setSupplier(blankToNull(input.supplier()));
    }

    private void validate(FarmTransactionInput input) {
        if (input == null) throw badRequest("Transaction details are required");
        if (input.type() == null || !List.of("INCOME", "EXPENSE").contains(input.type().trim().toUpperCase(Locale.ROOT))) {
            throw badRequest("Type must be INCOME or EXPENSE");
        }
        if (input.transaction_date() == null) throw badRequest("Transaction date is required");
        parseDate(input.transaction_date(), "transaction_date");
        if (input.amount() == null || input.amount().signum() <= 0) {
            throw badRequest("Amount must be greater than zero");
        }
        try {
            input.amount().setScale(2, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException ex) {
            throw badRequest("Amount supports at most two decimal places");
        }
        if (input.amount().precision() - input.amount().scale() > 12) {
            throw badRequest("Amount exceeds the supported maximum");
        }
        String currency = blankToNull(input.currency());
        if (currency != null && !currency.trim().matches("(?i)[a-z]{3}")) {
            throw badRequest("Currency must be a three-letter ISO currency code");
        }
        if (input.category() == null || input.category().isBlank() || input.category().trim().length() > 80) {
            throw badRequest("Category is required and must be at most 80 characters");
        }
        if (input.description() != null && input.description().length() > 4000) {
            throw badRequest("Description must be at most 4000 characters");
        }
        if (input.payment_method() != null && input.payment_method().trim().length() > 80) {
            throw badRequest("Payment method must be at most 80 characters");
        }
        if (input.supplier() != null && input.supplier().trim().length() > 180) {
            throw badRequest("Supplier must be at most 180 characters");
        }
    }

    private void validateAnimalOwner(String animalId, String ownerEmail) {
        String id = blankToNull(animalId);
        if (id == null) return;
        Livestock animal = livestock.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Referenced animal not found"));
        String animalOwner = animal.getCreatedByEmail() != null ? animal.getCreatedByEmail() : animal.getCreatedBy();
        if (animalOwner == null || !animalOwner.equalsIgnoreCase(ownerEmail)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Referenced animal belongs to another farm");
        }
    }

    private FarmTransaction ownedTransaction(String id, String email, String role) {
        FarmTransaction transaction = transactions.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Transaction not found"));
        if (!"ADMIN".equals(role) && !transaction.getOwnerEmail().equalsIgnoreCase(email)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot access another farm's transaction");
        }
        return transaction;
    }

    private String resolveFarmOwner(String requested, String email, String role, String existingOwner) {
        String requestedOwner = blankToNull(requested);
        if (requestedOwner != null && "ALL".equalsIgnoreCase(requestedOwner)) requestedOwner = null;
        if (!"ADMIN".equals(role)) {
            if (requestedOwner != null && !requestedOwner.equalsIgnoreCase(email)) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only manage your own farm's transactions");
            }
            return email;
        }
        if (requestedOwner != null) return requestedOwner;
        return existingOwner == null ? email : existingOwner;
    }

    private String requireStaff(HttpSession session) {
        String role = auth.currentUserRole(session);
        if ("BUYER".equalsIgnoreCase(role)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Buyers cannot access farm finances");
        }
        return role == null ? "USER" : role.toUpperCase(Locale.ROOT);
    }

    private LocalDate parseDate(String value, String field) {
        if (value == null || value.isBlank()) return null;
        try { return LocalDate.parse(value.trim()); }
        catch (DateTimeParseException ex) { throw badRequest(field + " must use YYYY-MM-DD"); }
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private List<Map<String, Object>> farmOptions(String email, String role) {
        Map<String, Map<String, Object>> options = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        if ("ADMIN".equals(role)) {
            for (User user : users.findAll()) {
                if (!"USER".equalsIgnoreCase(user.getRole()) || user.getEmail() == null) continue;
                Map<String, Object> option = new LinkedHashMap<>();
                option.put("email", user.getEmail());
                option.put("name", user.getName() == null ? user.getEmail() : user.getName());
                options.putIfAbsent(user.getEmail(), option);
            }
            for (Livestock animal : livestock.findAll()) {
                String owner = animal.getCreatedByEmail() != null ? animal.getCreatedByEmail() : animal.getCreatedBy();
                if (owner == null || owner.isBlank()) continue;
                Map<String, Object> option = new LinkedHashMap<>();
                option.put("email", owner);
                option.put("name", owner);
                options.putIfAbsent(owner, option);
            }
            Map<String, Object> adminOption = new LinkedHashMap<>();
            adminOption.put("email", email);
            adminOption.put("name", "Admin account");
            options.putIfAbsent(email, adminOption);
            for (FarmTransaction transaction : transactions.findAll()) {
                String owner = transaction.getOwnerEmail();
                if (owner == null || owner.isBlank()) continue;
                Map<String, Object> option = new LinkedHashMap<>();
                option.put("email", owner);
                option.put("name", owner);
                options.putIfAbsent(owner, option);
            }
        } else {
            Map<String, Object> option = new LinkedHashMap<>();
            option.put("email", email);
            option.put("name", email);
            options.put(email, option);
        }
        return new java.util.ArrayList<>(options.values());
    }

    private Map<String, Object> totalsByCurrency(List<FarmTransaction> values) {
        Map<String, BigDecimal[]> totals = new TreeMap<>();
        for (FarmTransaction item : values) {
            BigDecimal[] amount = totals.computeIfAbsent(item.getCurrency(), ignored ->
                    new BigDecimal[]{BigDecimal.ZERO.setScale(2), BigDecimal.ZERO.setScale(2)});
            if ("INCOME".equals(item.getType())) amount[0] = amount[0].add(item.getAmount());
            else amount[1] = amount[1].add(item.getAmount());
        }
        Map<String, Object> result = new LinkedHashMap<>();
        totals.forEach((currency, amounts) -> {
            Map<String, Object> total = new LinkedHashMap<>();
            total.put("income", amounts[0]);
            total.put("expenses", amounts[1]);
            total.put("net", amounts[0].subtract(amounts[1]));
            result.put(currency, total);
        });
        return result;
    }

    private Map<String, Object> toJson(FarmTransaction transaction) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", transaction.getId());
        result.put("owner_email", transaction.getOwnerEmail());
        result.put("type", transaction.getType());
        result.put("transaction_date", transaction.getTransactionDate());
        result.put("amount", transaction.getAmount());
        result.put("currency", transaction.getCurrency());
        result.put("category", transaction.getCategory());
        result.put("description", transaction.getDescription());
        result.put("payment_method", transaction.getPaymentMethod());
        result.put("livestock_id", transaction.getLivestockId());
        result.put("supplier", transaction.getSupplier());
        result.put("created_at", transaction.getCreatedAt());
        result.put("updated_at", transaction.getUpdatedAt());
        return result;
    }

    public record FarmTransactionInput(String type, String transaction_date, BigDecimal amount,
            String currency, String category, String description, String payment_method,
            String livestock_id, String supplier, String farm_owner) {}
}
