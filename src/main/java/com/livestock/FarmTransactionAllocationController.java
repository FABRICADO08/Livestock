package com.livestock;

import jakarta.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/finance/transactions/{transactionId}/allocations")
public class FarmTransactionAllocationController {
    private final FarmTransactionRepository transactions;
    private final FarmTransactionAllocationRepository allocations;
    private final LivestockRepository livestock;
    private final AuthSupport auth;

    public FarmTransactionAllocationController(FarmTransactionRepository transactions,
            FarmTransactionAllocationRepository allocations, LivestockRepository livestock, AuthSupport auth) {
        this.transactions = transactions;
        this.allocations = allocations;
        this.livestock = livestock;
        this.auth = auth;
    }

    @GetMapping
    public Map<String, Object> list(@PathVariable String transactionId, HttpSession session) {
        FarmTransaction transaction = requireTransaction(transactionId, session);
        return Map.of("allocations", allocations.findByTransactionIdOrderByCreatedAtAsc(transactionId)
                .stream().map(this::toJson).toList(),
                "transaction_amount", transaction.getAmount(),
                "currency", transaction.getCurrency());
    }

    @PutMapping
    @Transactional
    public Map<String, Object> replace(@PathVariable String transactionId,
            @RequestBody AllocationRequest request, HttpSession session) {
        FarmTransaction transaction = requireTransaction(transactionId, session);
        if (transaction.getLivestockId() != null && !transaction.getLivestockId().isBlank()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This transaction is already linked directly to an animal");
        }
        if (request == null || request.allocations() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "allocations is required");
        }

        Set<String> animalIds = new HashSet<>();
        List<FarmTransactionAllocation> replacements = new ArrayList<>();
        BigDecimal allocatedTotal = BigDecimal.ZERO.setScale(2);
        for (AllocationInput input : request.allocations()) {
            if (input == null || input.livestock_id() == null || input.livestock_id().isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Each allocation needs an animal ID");
            }
            String animalId = input.livestock_id().trim();
            if (!animalIds.add(animalId)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An animal can only be allocated once per transaction");
            }
            if (input.amount() == null || input.amount().signum() <= 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Allocated amounts must be greater than zero");
            }
            BigDecimal amount;
            try { amount = input.amount().setScale(2, RoundingMode.UNNECESSARY); }
            catch (ArithmeticException ex) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Allocations support at most two decimal places");
            }
            if (amount.precision() - amount.scale() > 12) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Allocated amount exceeds the supported maximum");
            }
            Livestock animal = livestock.findById(animalId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Animal not found: " + animalId));
            String animalOwner = animal.getCreatedByEmail() != null ? animal.getCreatedByEmail() : animal.getCreatedBy();
            if (animalOwner == null || !animalOwner.equalsIgnoreCase(transaction.getOwnerEmail())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "All allocated animals must belong to the transaction's farm");
            }
            FarmTransactionAllocation allocation = new FarmTransactionAllocation();
            allocation.setTransactionId(transactionId);
            allocation.setLivestockId(animalId);
            allocation.setOwnerEmail(transaction.getOwnerEmail());
            allocation.setAllocatedAmount(amount);
            replacements.add(allocation);
            allocatedTotal = allocatedTotal.add(amount);
        }
        if (allocatedTotal.compareTo(transaction.getAmount()) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Total animal allocations cannot exceed the transaction amount");
        }

        allocations.deleteByTransactionId(transactionId);
        List<FarmTransactionAllocation> saved = allocations.saveAll(replacements);
        return Map.of(
                "allocations", saved.stream().map(this::toJson).toList(),
                "allocated_total", allocatedTotal,
                "unallocated_amount", transaction.getAmount().subtract(allocatedTotal),
                "currency", transaction.getCurrency());
    }

    private FarmTransaction requireTransaction(String id, HttpSession session) {
        String email = auth.requireEmail(session);
        String role = auth.currentUserRole(session);
        if ("BUYER".equalsIgnoreCase(role)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Buyers cannot access farm finances");
        }
        FarmTransaction transaction = transactions.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Transaction not found"));
        if (!"ADMIN".equalsIgnoreCase(role) && !transaction.getOwnerEmail().equalsIgnoreCase(email)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot allocate another farm's transaction");
        }
        return transaction;
    }

    private Map<String, Object> toJson(FarmTransactionAllocation allocation) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", allocation.getId());
        result.put("transaction_id", allocation.getTransactionId());
        result.put("livestock_id", allocation.getLivestockId());
        result.put("owner_email", allocation.getOwnerEmail());
        result.put("amount", allocation.getAllocatedAmount());
        result.put("created_at", allocation.getCreatedAt());
        return result;
    }

    public record AllocationRequest(List<AllocationInput> allocations) {}
    public record AllocationInput(String livestock_id, BigDecimal amount) {}
}
