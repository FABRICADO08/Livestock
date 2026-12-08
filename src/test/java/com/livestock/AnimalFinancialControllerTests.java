package com.livestock;

import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AnimalFinancialController.class)
class AnimalFinancialControllerTests {
    @Autowired MockMvc mvc;
    @MockitoBean LivestockRepository livestock;
    @MockitoBean FarmTransactionRepository transactions;
    @MockitoBean FarmTransactionAllocationRepository allocations;
    @MockitoBean AnimalValuationRepository valuations;
    @MockitoBean AuthSupport auth;

    private MockHttpSession session(String email, String role) {
        MockHttpSession session = new MockHttpSession();
        when(auth.requireEmail(session)).thenReturn(email);
        when(auth.currentUserRole(session)).thenReturn(role);
        return session;
    }

    private Livestock animal(String id, String owner) {
        Livestock animal = new Livestock();
        animal.setId(id);
        animal.setCreatedByEmail(owner);
        return animal;
    }

    private FarmTransaction transaction(String id, String owner, String type, String date, String amount) {
        FarmTransaction item = new FarmTransaction();
        item.setId(id);
        item.setOwnerEmail(owner);
        item.setLivestockId("a1");
        item.setType(type);
        item.setTransactionDate(date);
        item.setAmount(new BigDecimal(amount));
        item.setCurrency("ZAR");
        item.setCategory(type.equals("INCOME") ? "Livestock sale" : "Feed");
        item.setCreatedAt(new Date());
        return item;
    }

    @Test
    void summarySeparatesActualTransactionsFromEstimatedValuation() throws Exception {
        MockHttpSession session = session("farm@example.com", "USER");
        when(livestock.findById("a1")).thenReturn(Optional.of(animal("a1", "farm@example.com")));
        FarmTransaction sale = transaction("sale", "farm@example.com", "INCOME", "2026-12-01", "100.00");
        FarmTransaction feed = transaction("feed", "farm@example.com", "EXPENSE", "2026-12-02", "20.00");
        when(transactions.findByLivestockIdOrderByTransactionDateDescCreatedAtDesc("a1"))
                .thenReturn(List.of(sale, feed));
        FarmTransaction allocated = new FarmTransaction();
        allocated.setId("group-cost");
        allocated.setOwnerEmail("farm@example.com");
        allocated.setType("EXPENSE");
        allocated.setTransactionDate("2026-12-03");
        allocated.setAmount(new BigDecimal("90.00"));
        allocated.setCurrency("ZAR");
        allocated.setCategory("Veterinary");
        when(allocations.findByLivestockIdOrderByCreatedAtDesc("a1")).thenReturn(List.of(allocation("group-cost", "a1", "farm@example.com", "30.00")));
        when(transactions.findById("group-cost")).thenReturn(Optional.of(allocated));

        AnimalValuation valuation = valuation("v1", "a1", "farm@example.com", "500.00", "ZAR", "2026-12-04");
        when(valuations.findByLivestockIdOrderByValuationDateDescCreatedAtDesc("a1")).thenReturn(List.of(valuation));

        mvc.perform(get("/api/livestock/a1/financial-summary").session(session)
                        .param("from", "2026-12-01").param("to", "2026-12-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actual_transactions.length()", is(3)))
                .andExpect(jsonPath("$.actual_totals_by_currency.ZAR.income", is(100.00)))
                .andExpect(jsonPath("$.actual_totals_by_currency.ZAR.expenses", is(50.00)))
                .andExpect(jsonPath("$.actual_totals_by_currency.ZAR.realized_net", is(50.00)))
                .andExpect(jsonPath("$.estimated_valuations.length()", is(1)))
                .andExpect(jsonPath("$.latest_valuation.estimated_value", is(500.00)))
                .andExpect(jsonPath("$.profitability_by_currency.ZAR.estimated_value_less_costs", is(450.00)));
    }

    @Test
    void dateRangeExcludesOlderTransactionsAndValuations() throws Exception {
        MockHttpSession session = session("farm@example.com", "USER");
        when(livestock.findById("a1")).thenReturn(Optional.of(animal("a1", "farm@example.com")));
        when(transactions.findByLivestockIdOrderByTransactionDateDescCreatedAtDesc("a1"))
                .thenReturn(List.of(transaction("old", "farm@example.com", "EXPENSE", "2026-11-30", "80.00")));
        when(allocations.findByLivestockIdOrderByCreatedAtDesc("a1")).thenReturn(List.of());
        when(valuations.findByLivestockIdOrderByValuationDateDescCreatedAtDesc("a1"))
                .thenReturn(List.of(valuation("old-v", "a1", "farm@example.com", "700.00", "ZAR", "2026-11-15")));

        mvc.perform(get("/api/livestock/a1/financial-summary").session(session)
                        .param("from", "2026-12-01").param("to", "2026-12-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actual_transactions.length()", is(0)))
                .andExpect(jsonPath("$.estimated_valuations.length()", is(0)))
                .andExpect(jsonPath("$.latest_valuation").value(nullValue()));
    }

    @Test
    void createsValuationWithZarDefaultAndExactDecimal() throws Exception {
        MockHttpSession session = session("farm@example.com", "USER");
        when(livestock.findById("a1")).thenReturn(Optional.of(animal("a1", "farm@example.com")));
        when(valuations.save(any(AnimalValuation.class))).thenAnswer(invocation -> {
            AnimalValuation value = invocation.getArgument(0);
            value.setId("v-new");
            return value;
        });

        mvc.perform(post("/api/livestock/a1/valuations").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"estimated_value\":\"12500.50\",\"valuation_date\":\"2026-12-01\",\"source\":\"Local market estimate\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currency", is("ZAR")))
                .andExpect(jsonPath("$.estimated_value", is(12500.50)))
                .andExpect(jsonPath("$.owner_email", is("farm@example.com")));
    }

    @Test
    void ownerCanUpdateAnExistingValuation() throws Exception {
        MockHttpSession session = session("farm@example.com", "USER");
        when(livestock.findById("a1")).thenReturn(Optional.of(animal("a1", "farm@example.com")));
        AnimalValuation existing = valuation("v1", "a1", "farm@example.com", "500.00", "ZAR", "2026-11-01");
        when(valuations.findByIdAndLivestockId("v1", "a1")).thenReturn(Optional.of(existing));
        when(valuations.save(any(AnimalValuation.class))).thenAnswer(invocation -> invocation.getArgument(0));

        mvc.perform(put("/api/livestock/a1/valuations/v1").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"estimated_value\":650.25,\"currency\":\"ZAR\","
                                + "\"valuation_date\":\"2026-12-05\",\"source\":\"Updated appraisal\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estimated_value", is(650.25)))
                .andExpect(jsonPath("$.source", is("Updated appraisal")));
    }

    @Test
    void rejectsValuationWithMoreThanTwoDecimalPlaces() throws Exception {
        MockHttpSession session = session("farm@example.com", "USER");
        when(livestock.findById("a1")).thenReturn(Optional.of(animal("a1", "farm@example.com")));
        mvc.perform(post("/api/livestock/a1/valuations").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"estimated_value\":1.234,\"currency\":\"ZAR\","
                                + "\"valuation_date\":\"2026-12-01\",\"source\":\"Estimate\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void blocksOtherFarmAndBuyerFinancialAccess() throws Exception {
        MockHttpSession owner = session("other@example.com", "USER");
        when(livestock.findById("a1")).thenReturn(Optional.of(animal("a1", "farm@example.com")));
        mvc.perform(get("/api/livestock/a1/financial-summary").session(owner))
                .andExpect(status().isForbidden());

        MockHttpSession buyer = session("buyer@example.com", "BUYER");
        mvc.perform(get("/api/livestock/a1/financial-summary").session(buyer))
                .andExpect(status().isForbidden());
    }

    private FarmTransactionAllocation allocation(String transactionId, String animalId, String owner, String amount) {
        FarmTransactionAllocation item = new FarmTransactionAllocation();
        item.setId("alloc-" + transactionId);
        item.setTransactionId(transactionId);
        item.setLivestockId(animalId);
        item.setOwnerEmail(owner);
        item.setAllocatedAmount(new BigDecimal(amount));
        return item;
    }

    private AnimalValuation valuation(String id, String animalId, String owner,
            String amount, String currency, String date) {
        AnimalValuation value = new AnimalValuation();
        value.setId(id);
        value.setLivestockId(animalId);
        value.setOwnerEmail(owner);
        value.setEstimatedValue(new BigDecimal(amount));
        value.setCurrency(currency);
        value.setValuationDate(date);
        value.setSource("Market estimate");
        return value;
    }
}
