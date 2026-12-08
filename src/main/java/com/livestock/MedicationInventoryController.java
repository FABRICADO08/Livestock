package com.livestock;

import jakarta.servlet.http.HttpSession;
import jakarta.transaction.Transactional;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Comparator;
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
public class MedicationInventoryController {
    private final MedicationProductRepository repository;
    private final MedicationTreatmentRepository treatments;
    private final AuthSupport auth;

    public MedicationInventoryController(MedicationProductRepository repository, MedicationTreatmentRepository treatments, AuthSupport auth) {
        this.repository = repository;
        this.treatments = treatments;
        this.auth = auth;
    }

    @GetMapping({"", "/"})
    public List<Map<String, Object>> list(HttpSession session) {
        String email = auth.requireEmail(session);
        String role = auth.currentUserRole(session);
        requireStaff(role);
        List<MedicationProduct> products = "ADMIN".equalsIgnoreCase(role)
                ? repository.findAll()
                : repository.findByOwnerEmailIgnoreCaseOrderByProductNameAsc(email);
        return products.stream()
                .sorted(Comparator.comparing(MedicationProduct::getProductName,
                        Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .map(this::toJson)
                .toList();
    }

    @PostMapping({"", "/"})
    public Map<String, Object> create(@RequestBody MedicationProduct input, HttpSession session) {
        String email = auth.requireEmail(session);
        requireStaff(auth.currentUserRole(session));
        validate(input);
        input.setId(null);
        input.setOwnerEmail(email);
        return toJson(repository.save(input));
    }

    @PutMapping("/{id}")
    @Transactional
    public Map<String, Object> update(@PathVariable String id, @RequestBody MedicationProduct input,
                                      HttpSession session) {
        String email = auth.requireEmail(session);
        String role = auth.currentUserRole(session);
        requireStaff(role);
        MedicationProduct existing = ownedProduct(id, email, role);
        validate(input);
        existing.setProductName(input.getProductName().trim());
        existing.setBatchNumber(blankToNull(input.getBatchNumber()));
        existing.setQuantity(input.getQuantity());
        existing.setUnit(input.getUnit().trim());
        existing.setExpiryDate(blankToNull(input.getExpiryDate()));
        existing.setSupplier(blankToNull(input.getSupplier()));
        existing.setLowStockThreshold(input.getLowStockThreshold());
        return toJson(repository.save(existing));
    }

    @DeleteMapping("/{id}")
    @Transactional
    public Map<String, Object> delete(@PathVariable String id, HttpSession session) {
        String email = auth.requireEmail(session);
        String role = auth.currentUserRole(session);
        requireStaff(role);
        MedicationProduct existing = ownedProduct(id, email, role);
        if (treatments.existsByProductId(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This product has treatment history and cannot be deleted; set its stock to zero instead");
        }
        repository.delete(existing);
        return Map.of("status", "success", "message", "Medication product deleted");
    }

    private MedicationProduct ownedProduct(String id, String email, String role) {
        MedicationProduct product = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Medication product not found"));
        if (!"ADMIN".equalsIgnoreCase(role) && !product.getOwnerEmail().equalsIgnoreCase(email)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Medication product not found");
        }
        return product;
    }

    private void requireStaff(String role) {
        if ("BUYER".equalsIgnoreCase(role)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Buyers cannot manage medication inventory");
        }
    }

    private void validate(MedicationProduct product) {
        if (product == null || product.getProductName() == null || product.getProductName().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Product name is required");
        }
        if (product.getProductName().trim().length() > 180) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Product name must be 180 characters or fewer");
        }
        if (product.getUnit() == null || product.getUnit().isBlank() || product.getUnit().trim().length() > 40) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A valid stock unit is required");
        }
        if (product.getQuantity() == null || product.getQuantity().signum() < 0
                || product.getLowStockThreshold() == null || product.getLowStockThreshold().signum() < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Quantity and low-stock threshold must be zero or greater");
        }
        if (product.getQuantity().stripTrailingZeros().scale() > 3
                || product.getLowStockThreshold().stripTrailingZeros().scale() > 3) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Stock quantities support at most three decimal places");
        }
        product.setProductName(product.getProductName().trim());
        product.setUnit(product.getUnit().trim());
        product.setBatchNumber(blankToNull(product.getBatchNumber()));
        product.setSupplier(blankToNull(product.getSupplier()));
        product.setExpiryDate(blankToNull(product.getExpiryDate()));
        if (product.getExpiryDate() != null) {
            try { product.setExpiryDate(LocalDate.parse(product.getExpiryDate()).toString()); }
            catch (DateTimeParseException e) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Expiry date must use YYYY-MM-DD");
            }
        }
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private Map<String, Object> toJson(MedicationProduct product) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("id", product.getId());
        json.put("owner_email", product.getOwnerEmail());
        json.put("product_name", product.getProductName());
        json.put("batch_number", product.getBatchNumber());
        json.put("quantity", product.getQuantity());
        json.put("unit", product.getUnit());
        json.put("expiry_date", product.getExpiryDate());
        json.put("supplier", product.getSupplier());
        json.put("low_stock_threshold", product.getLowStockThreshold());
        json.put("low_stock", product.getQuantity().compareTo(product.getLowStockThreshold()) <= 0);
        boolean expired = false;
        boolean expiringSoon = false;
        if (product.getExpiryDate() != null && !product.getExpiryDate().isBlank()) {
            LocalDate expiry = LocalDate.parse(product.getExpiryDate());
            expired = expiry.isBefore(LocalDate.now());
            expiringSoon = !expired && !expiry.isAfter(LocalDate.now().plusDays(30));
        }
        json.put("expired", expired);
        json.put("expiring_soon", expiringSoon);
        json.put("created_at", product.getCreatedAt());
        json.put("updated_at", product.getUpdatedAt());
        return json;
    }
}
