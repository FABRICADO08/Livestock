package com.livestock;

import jakarta.servlet.http.HttpSession;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/medications")
public class MedicationStockController {
    private final MedicationStockRepository stockRepository;
    private final HealthRecordRepository healthRecordRepository;
    private final AuthSupport auth;

    public MedicationStockController(MedicationStockRepository stockRepository,
                                     HealthRecordRepository healthRecordRepository,
                                     AuthSupport auth) {
        this.stockRepository = stockRepository;
        this.healthRecordRepository = healthRecordRepository;
        this.auth = auth;
    }

    @GetMapping
    public List<Map<String, Object>> list(HttpSession session) {
        String email = auth.requireEmail(session);
        requireNonBuyer(session);
        List<MedicationStock> stocks = "ADMIN".equalsIgnoreCase(auth.currentUserRole(session))
                ? stockRepository.findAll() : stockRepository.findByOwnerEmailIgnoreCase(email);
        return stocks.stream().sorted((a, b) -> a.getProductName().compareToIgnoreCase(b.getProductName()))
                .map(this::toJson).toList();
    }

    @PostMapping
    public Map<String, Object> create(@RequestBody MedicationStock input, HttpSession session) {
        String email = auth.requireEmail(session);
        requireNonBuyer(session);
        validate(input);
        input.setId(null);
        input.setOwnerEmail(email);
        input.setCreatedAt(new Date());
        input.setUpdatedAt(new Date());
        return Map.of("status", "success", "medication", toJson(stockRepository.save(input)));
    }

    @PutMapping("/{id}")
    public Map<String, Object> update(@PathVariable String id, @RequestBody MedicationStock input,
                                      HttpSession session) {
        String email = auth.requireEmail(session);
        requireNonBuyer(session);
        MedicationStock existing = requireOwned(id, email, session);
        validate(input);
        existing.setProductName(input.getProductName().trim());
        existing.setBatchNumber(input.getBatchNumber().trim());
        existing.setQuantity(input.getQuantity());
        existing.setUnit(input.getUnit().trim());
        existing.setExpiryDate(input.getExpiryDate());
        existing.setSupplier(blankToNull(input.getSupplier()));
        existing.setLowStockThreshold(input.getLowStockThreshold());
        existing.setUpdatedAt(new Date());
        return Map.of("status", "success", "medication", toJson(stockRepository.save(existing)));
    }

    @DeleteMapping("/{id}")
    public Map<String, Object> delete(@PathVariable String id, HttpSession session) {
        String email = auth.requireEmail(session);
        requireNonBuyer(session);
        MedicationStock existing = requireOwned(id, email, session);
        if (healthRecordRepository.countByMedicationId(id) > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This product is linked to treatment history and cannot be deleted. Set its quantity to zero instead.");
        }
        stockRepository.delete(existing);
        return Map.of("status", "success", "message", "Medication stock item deleted");
    }

    private MedicationStock requireOwned(String id, String email, HttpSession session) {
        MedicationStock item = stockRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Medication stock item not found"));
        if (!"ADMIN".equalsIgnoreCase(auth.currentUserRole(session))
                && (item.getOwnerEmail() == null || !item.getOwnerEmail().equalsIgnoreCase(email))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only manage your own medication stock");
        }
        return item;
    }

    private void requireNonBuyer(HttpSession session) {
        if ("BUYER".equalsIgnoreCase(auth.currentUserRole(session))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Buyers cannot access medication inventory");
        }
    }

    private void validate(MedicationStock input) {
        if (input == null || input.getProductName() == null || input.getProductName().isBlank()
                || input.getBatchNumber() == null || input.getBatchNumber().isBlank()
                || input.getUnit() == null || input.getUnit().isBlank()
                || input.getExpiryDate() == null || input.getExpiryDate().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Product name, batch number, quantity unit and expiry date are required");
        }
        if (!Double.isFinite(input.getQuantity()) || input.getQuantity() < 0
                || !Double.isFinite(input.getLowStockThreshold()) || input.getLowStockThreshold() < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Quantity and low-stock threshold must be finite, non-negative numbers");
        }
        try {
            LocalDate.parse(input.getExpiryDate());
        } catch (DateTimeParseException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Expiry date must use YYYY-MM-DD");
        }
    }

    private Map<String, Object> toJson(MedicationStock item) {
        LocalDate expiry = LocalDate.parse(item.getExpiryDate());
        LocalDate today = LocalDate.now();
        boolean expired = expiry.isBefore(today);
        boolean expiringSoon = !expired && !expiry.isAfter(today.plusDays(30));
        boolean lowStock = item.getQuantity() <= item.getLowStockThreshold();
        String status = expired ? "EXPIRED" : expiringSoon ? "EXPIRING_SOON" : lowStock ? "LOW_STOCK" : "OK";
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("id", item.getId());
        json.put("product_name", item.getProductName());
        json.put("batch_number", item.getBatchNumber());
        json.put("quantity", item.getQuantity());
        json.put("unit", item.getUnit());
        json.put("expiry_date", item.getExpiryDate());
        json.put("supplier", item.getSupplier());
        json.put("low_stock_threshold", item.getLowStockThreshold());
        json.put("owner_email", item.getOwnerEmail());
        json.put("created_at", item.getCreatedAt());
        json.put("updated_at", item.getUpdatedAt());
        json.put("is_expired", expired);
        json.put("is_expiring_soon", expiringSoon);
        json.put("is_low_stock", lowStock);
        json.put("status", status);
        return json;
    }

    private String blankToNull(String value) { return value == null || value.isBlank() ? null : value.trim(); }
}
