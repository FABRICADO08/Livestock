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
@RequestMapping("/api/livestock/{livestockId}")
public class AnimalFinancialController {
    private final LivestockRepository livestock;
    private final FarmTransactionRepository transactions;
    private final FarmTransactionAllocationRepository allocations;
    private final AnimalValuationRepository valuations;
    private final AuthSupport auth;

    public AnimalFinancialController(LivestockRepository livestock, FarmTransactionRepository transactions,
            FarmTransactionAllocationRepository allocations, AnimalValuationRepository valuations, AuthSupport auth) {
        this.livestock = livestock;
        this.transactions = transactions;
        this.allocations = allocations;
        this.valuations = valuations;
        this.auth = auth;
    }

    @GetMapping("/financial-summary")
    public Map<String, Object> summary(@PathVariable String livestockId,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to, HttpSession session) {
        Livestock animal = requireAnimal(livestockId, session);
        LocalDate fromDate = parseDate(from, "from");
        LocalDate toDate = parseDate(to, "to");
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw badRequest("from must be on or before to");
        }
        String owner = ownerOf(animal);
        Map<String, Map<String, Object>> actual = new TreeMap<>();
        List<Map<String, Object>> actualTransactions = new java.util.ArrayList<>();

        for (FarmTransaction transaction : transactions.findByLivestockIdOrderByTransactionDateDescCreatedAtDesc(livestockId)) {
            if (!transaction.getOwnerEmail().equalsIgnoreCase(owner)
                    || !inRange(transaction.getTransactionDate(), fromDate, toDate)) continue;
            addActual(actual, actualTransactions, transaction, transaction.getAmount(), "DIRECT", livestockId);
        }

        for (FarmTransactionAllocation allocation : allocations.findByLivestockIdOrderByCreatedAtDesc(livestockId)) {
            if (!allocation.getOwnerEmail().equalsIgnoreCase(owner)) continue;
            FarmTransaction transaction = transactions.findById(allocation.getTransactionId()).orElse(null);
            if (transaction == null || !transaction.getOwnerEmail().equalsIgnoreCase(owner)
                    || !inRange(transaction.getTransactionDate(), fromDate, toDate)) continue;
            addActual(actual, actualTransactions, transaction, allocation.getAllocatedAmount(), "ALLOCATED", livestockId);
        }

        List<AnimalValuation> valuationHistory = valuations
                .findByLivestockIdOrderByValuationDateDescCreatedAtDesc(livestockId).stream()
                .filter(item -> item.getOwnerEmail().equalsIgnoreCase(owner))
                .filter(item -> inRange(item.getValuationDate(), fromDate, toDate))
                .toList();
        AnimalValuation latest = valuationHistory.stream().max(
                Comparator.comparing(AnimalValuation::getValuationDate)
                        .thenComparing(AnimalValuation::getCreatedAt, Comparator.nullsFirst(Comparator.naturalOrder())))
                .orElse(null);

        Map<String, Object> profitability = new LinkedHashMap<>();
        actual.forEach((currency, totals) -> {
            Map<String, Object> result = new LinkedHashMap<>(totals);
            if (latest != null && latest.getCurrency().equals(currency)) {
                BigDecimal estimatedValue = latest.getEstimatedValue();
                BigDecimal expenses = (BigDecimal) result.get("expenses");
                result.put("estimated_value", estimatedValue);
                result.put("estimated_value_less_costs", estimatedValue.subtract(expenses));
            }
            profitability.put(currency, result);
        });
        if (latest != null && !profitability.containsKey(latest.getCurrency())) {
            Map<String, Object> estimateOnly = new LinkedHashMap<>();
            estimateOnly.put("income", BigDecimal.ZERO.setScale(2));
            estimateOnly.put("expenses", BigDecimal.ZERO.setScale(2));
            estimateOnly.put("realized_net", BigDecimal.ZERO.setScale(2));
            estimateOnly.put("estimated_value", latest.getEstimatedValue());
            estimateOnly.put("estimated_value_less_costs", latest.getEstimatedValue());
            profitability.put(latest.getCurrency(), estimateOnly);
        }

        actualTransactions.sort(Comparator.comparing(
                item -> (String) item.get("transaction_date"), Comparator.reverseOrder()));
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("livestock_id", livestockId);
        response.put("currency_note", "Actual cash transactions and estimated valuations are reported separately; different currencies are never combined.");
        response.put("actual_transactions", actualTransactions);
        response.put("actual_totals_by_currency", actual);
        response.put("estimated_valuations", valuationHistory.stream().map(this::valuationJson).toList());
        response.put("latest_valuation", latest == null ? null : valuationJson(latest));
        response.put("profitability_by_currency", profitability);
        response.put("filters", Map.of("from", fromDate == null ? "" : fromDate.toString(),
                "to", toDate == null ? "" : toDate.toString()));
        return response;
    }

    @GetMapping("/valuations")
    public Map<String, Object> listValuations(@PathVariable String livestockId, HttpSession session) {
        Livestock animal = requireAnimal(livestockId, session);
        String owner = ownerOf(animal);
        List<Map<String, Object>> values = valuations
                .findByLivestockIdOrderByValuationDateDescCreatedAtDesc(livestockId).stream()
                .filter(item -> item.getOwnerEmail().equalsIgnoreCase(owner))
                .map(this::valuationJson).toList();
        return Map.of("valuations", values);
    }

    @PostMapping("/valuations")
    @Transactional
    public Map<String, Object> createValuation(@PathVariable String livestockId,
            @RequestBody ValuationInput input, HttpSession session) {
        Livestock animal = requireAnimal(livestockId, session);
        validate(input);
        AnimalValuation valuation = new AnimalValuation();
        applyValuation(valuation, input);
        valuation.setLivestockId(livestockId);
        valuation.setOwnerEmail(ownerOf(animal));
        return valuationJson(valuations.save(valuation));
    }

    @PutMapping("/valuations/{valuationId}")
    @Transactional
    public Map<String, Object> updateValuation(@PathVariable String livestockId, @PathVariable String valuationId,
            @RequestBody ValuationInput input, HttpSession session) {
        Livestock animal = requireAnimal(livestockId, session);
        validate(input);
        AnimalValuation valuation = valuations.findByIdAndLivestockId(valuationId, livestockId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Valuation not found"));
        if (!"ADMIN".equalsIgnoreCase(auth.currentUserRole(session))
                && !valuation.getOwnerEmail().equalsIgnoreCase(auth.requireEmail(session))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot edit another farm's valuation");
        }
        applyValuation(valuation, input);
        valuation.setOwnerEmail(ownerOf(animal));
        return valuationJson(valuations.save(valuation));
    }

    private Livestock requireAnimal(String livestockId, HttpSession session) {
        String email = auth.requireEmail(session);
        String role = auth.currentUserRole(session);
        if ("BUYER".equalsIgnoreCase(role)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Buyers cannot access animal financial records");
        }
        Livestock animal = livestock.findById(livestockId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Animal not found"));
        if (!"ADMIN".equalsIgnoreCase(role) && !ownerOf(animal).equalsIgnoreCase(email)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot access another farm's animal financial records");
        }
        return animal;
    }

    private String ownerOf(Livestock animal) {
        return animal.getCreatedByEmail() != null ? animal.getCreatedByEmail() : animal.getCreatedBy();
    }

    private void addActual(Map<String, Map<String, Object>> totals, List<Map<String, Object>> rows,
            FarmTransaction transaction, BigDecimal amount, String source, String animalId) {
        Map<String, Object> currencyTotals = totals.computeIfAbsent(transaction.getCurrency(), ignored -> {
            Map<String, Object> initial = new LinkedHashMap<>();
            initial.put("income", BigDecimal.ZERO.setScale(2));
            initial.put("expenses", BigDecimal.ZERO.setScale(2));
            initial.put("realized_net", BigDecimal.ZERO.setScale(2));
            return initial;
        });
        BigDecimal income = (BigDecimal) currencyTotals.get("income");
        BigDecimal expenses = (BigDecimal) currencyTotals.get("expenses");
        if ("INCOME".equals(transaction.getType())) income = income.add(amount);
        else expenses = expenses.add(amount);
        currencyTotals.put("income", income);
        currencyTotals.put("expenses", expenses);
        currencyTotals.put("realized_net", income.subtract(expenses));

        Map<String, Object> row = new LinkedHashMap<>();
        row.put("transaction_id", transaction.getId());
        row.put("transaction_date", transaction.getTransactionDate());
        row.put("type", transaction.getType());
        row.put("category", transaction.getCategory());
        row.put("description", transaction.getDescription());
        row.put("amount", amount);
        row.put("currency", transaction.getCurrency());
        row.put("source", source);
        row.put("supplier", transaction.getSupplier());
        row.put("livestock_id", animalId);
        rows.add(row);
    }

    private boolean inRange(String value, LocalDate from, LocalDate to) {
        LocalDate date = parseDate(value, "date");
        return (from == null || !date.isBefore(from)) && (to == null || !date.isAfter(to));
    }

    private void validate(ValuationInput input) {
        if (input == null || input.estimated_value() == null || input.estimated_value().signum() <= 0) {
            throw badRequest("Estimated value must be greater than zero");
        }
        try { input.estimated_value().setScale(2, RoundingMode.UNNECESSARY); }
        catch (ArithmeticException ex) { throw badRequest("Valuations support at most two decimal places"); }
        if (input.estimated_value().precision() - input.estimated_value().scale() > 12) {
            throw badRequest("Estimated value exceeds the supported maximum");
        }
        if (input.valuation_date() == null) throw badRequest("Valuation date is required");
        parseDate(input.valuation_date(), "valuation_date");
        String currency = input.currency() == null || input.currency().isBlank() ? "ZAR" : input.currency().trim();
        if (!currency.matches("(?i)[a-z]{3}")) throw badRequest("Currency must be a three-letter ISO currency code");
        if (input.source() == null || input.source().isBlank() || input.source().trim().length() > 180) {
            throw badRequest("Valuation source is required and must be at most 180 characters");
        }
    }

    private void applyValuation(AnimalValuation valuation, ValuationInput input) {
        valuation.setEstimatedValue(input.estimated_value().setScale(2, RoundingMode.UNNECESSARY));
        valuation.setCurrency(input.currency() == null || input.currency().isBlank()
                ? "ZAR" : input.currency().trim().toUpperCase(Locale.ROOT));
        valuation.setValuationDate(LocalDate.parse(input.valuation_date().trim()).toString());
        valuation.setSource(input.source().trim());
    }

    private LocalDate parseDate(String value, String field) {
        if (value == null || value.isBlank()) return null;
        try { return LocalDate.parse(value.trim()); }
        catch (DateTimeParseException ex) { throw badRequest(field + " must use YYYY-MM-DD"); }
    }

    private ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private Map<String, Object> valuationJson(AnimalValuation valuation) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", valuation.getId());
        result.put("livestock_id", valuation.getLivestockId());
        result.put("owner_email", valuation.getOwnerEmail());
        result.put("estimated_value", valuation.getEstimatedValue());
        result.put("currency", valuation.getCurrency());
        result.put("valuation_date", valuation.getValuationDate());
        result.put("source", valuation.getSource());
        result.put("created_at", valuation.getCreatedAt());
        result.put("updated_at", valuation.getUpdatedAt());
        return result;
    }

    public record ValuationInput(BigDecimal estimated_value, String currency, String valuation_date, String source) {}
}
