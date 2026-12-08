package com.livestock;

import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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

@WebMvcTest(FarmTransactionController.class)
class FarmTransactionControllerTests {
    @Autowired MockMvc mvc;
    @MockitoBean FarmTransactionRepository transactions;
    @MockitoBean LivestockRepository livestock;
    @MockitoBean UserRepository users;
    @MockitoBean FarmTransactionAllocationRepository allocations;
    @MockitoBean AuthSupport auth;

    private MockHttpSession session(String email, String role) {
        MockHttpSession session = new MockHttpSession();
        when(auth.requireEmail(session)).thenReturn(email);
        when(auth.currentUserRole(session)).thenReturn(role);
        return session;
    }

    private FarmTransaction transaction(String id, String owner, String type, String date,
            String amount, String currency, String category) {
        FarmTransaction item = new FarmTransaction();
        item.setId(id);
        item.setOwnerEmail(owner);
        item.setType(type);
        item.setTransactionDate(date);
        item.setAmount(new BigDecimal(amount));
        item.setCurrency(currency);
        item.setCategory(category);
        item.setCreatedAt(new Date());
        item.setUpdatedAt(new Date());
        return item;
    }

    @Test
    void createUsesZarByDefaultAndStoresExactDecimalAmount() throws Exception {
        MockHttpSession session = session("farm@example.com", "USER");
        when(transactions.save(any(FarmTransaction.class))).thenAnswer(invocation -> {
            FarmTransaction item = invocation.getArgument(0);
            item.setId("tx-1");
            return item;
        });

        mvc.perform(post("/api/finance/transactions").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"INCOME\",\"transaction_date\":\"2026-12-01\","
                                + "\"amount\":\"1234.50\",\"category\":\"Livestock sales\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.owner_email", is("farm@example.com")))
                .andExpect(jsonPath("$.currency", is("ZAR")))
                .andExpect(jsonPath("$.amount", is(1234.50)));

        verify(transactions).save(any(FarmTransaction.class));
    }

    @Test
    void rejectsNegativeAndOverPrecisionAmounts() throws Exception {
        MockHttpSession session = session("farm@example.com", "USER");
        mvc.perform(post("/api/finance/transactions").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"EXPENSE\",\"transaction_date\":\"2026-12-01\","
                                + "\"amount\":-10,\"category\":\"Feed\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/finance/transactions").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"EXPENSE\",\"transaction_date\":\"2026-12-01\","
                                + "\"amount\":1.234,\"category\":\"Feed\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsInvalidCurrencyTypeAndDate() throws Exception {
        MockHttpSession session = session("farm@example.com", "USER");
        mvc.perform(post("/api/finance/transactions").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"TRANSFER\",\"transaction_date\":\"2026-12-01\","
                                + "\"amount\":10,\"currency\":\"ZAR\",\"category\":\"Other\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/finance/transactions").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"EXPENSE\",\"transaction_date\":\"not-a-date\","
                                + "\"amount\":10,\"currency\":\"US\",\"category\":\"Other\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/finance/transactions").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"EXPENSE\",\"transaction_date\":\"2026-12-01\","
                                + "\"amount\":10,\"currency\":\"US\",\"category\":\"Other\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void listFiltersAndCalculatesTotalsSeparatelyPerCurrency() throws Exception {
        MockHttpSession session = session("farm@example.com", "USER");
        when(transactions.findByOwnerEmailIgnoreCaseOrderByTransactionDateDescCreatedAtDesc("farm@example.com"))
                .thenReturn(List.of(
                        transaction("1", "farm@example.com", "INCOME", "2026-12-01", "100.00", "ZAR", "Sales"),
                        transaction("2", "farm@example.com", "EXPENSE", "2026-12-02", "30.00", "ZAR", "Feed"),
                        transaction("3", "farm@example.com", "INCOME", "2026-12-03", "50.00", "USD", "Sales"),
                        transaction("4", "farm@example.com", "EXPENSE", "2026-10-03", "12.00", "ZAR", "Feed")));

        mvc.perform(get("/api/finance/transactions").session(session)
                        .param("from", "2026-11-01").param("to", "2026-12-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transaction_count", is(3)))
                .andExpect(jsonPath("$.totals_by_currency.ZAR.income", is(100.00)))
                .andExpect(jsonPath("$.totals_by_currency.ZAR.expenses", is(30.00)))
                .andExpect(jsonPath("$.totals_by_currency.ZAR.net", is(70.00)))
                .andExpect(jsonPath("$.totals_by_currency.USD.net", is(50.00)));

        mvc.perform(get("/api/finance/transactions").session(session).param("category", "Feed"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transaction_count", is(2)));
    }

    @Test
    void userCannotReadOrModifyAnotherFarmsTransactions() throws Exception {
        MockHttpSession session = session("farm-a@example.com", "USER");
        FarmTransaction foreign = transaction("tx-2", "farm-b@example.com", "EXPENSE",
                "2026-12-01", "10.00", "ZAR", "Feed");
        when(transactions.findById("tx-2")).thenReturn(Optional.of(foreign));

        mvc.perform(get("/api/finance/transactions").session(session).param("farm_owner", "farm-b@example.com"))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/finance/transactions/tx-2").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"EXPENSE\",\"transaction_date\":\"2026-12-01\","
                                + "\"amount\":10,\"category\":\"Feed\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/finance/transactions/tx-2").session(session))
                .andExpect(status().isForbidden());
    }

    @Test
    void ownerCanEditAndDeleteTheirOwnTransaction() throws Exception {
        MockHttpSession session = session("farm@example.com", "USER");
        FarmTransaction own = transaction("tx-own", "farm@example.com", "EXPENSE",
                "2026-12-01", "10.00", "ZAR", "Feed");
        when(transactions.findById("tx-own")).thenReturn(Optional.of(own));
        when(transactions.save(any(FarmTransaction.class))).thenAnswer(invocation -> invocation.getArgument(0));

        mvc.perform(put("/api/finance/transactions/tx-own").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"EXPENSE\",\"transaction_date\":\"2026-12-02\","
                                + "\"amount\":25.75,\"currency\":\"ZAR\",\"category\":\"Veterinary\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount", is(25.75)))
                .andExpect(jsonPath("$.category", is("Veterinary")));

        mvc.perform(delete("/api/finance/transactions/tx-own").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)));
        verify(transactions).delete(own);
    }

    @Test
    void userCannotCreateTransactionForAnotherFarm() throws Exception {
        MockHttpSession session = session("farm-a@example.com", "USER");
        mvc.perform(post("/api/finance/transactions").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"EXPENSE\",\"transaction_date\":\"2026-12-01\","
                                + "\"amount\":10,\"category\":\"Feed\","
                                + "\"farm_owner\":\"farm-b@example.com\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void transactionEditsCannotDoubleCountOrInvalidateExistingAllocations() throws Exception {
        MockHttpSession session = session("farm@example.com", "USER");
        FarmTransaction own = transaction("tx-allocated", "farm@example.com", "EXPENSE",
                "2026-12-01", "100.00", "ZAR", "Feed");
        FarmTransactionAllocation allocation = new FarmTransactionAllocation();
        allocation.setId("allocation-1");
        allocation.setTransactionId("tx-allocated");
        allocation.setLivestockId("animal-1");
        allocation.setOwnerEmail("farm@example.com");
        allocation.setAllocatedAmount(new BigDecimal("60.00"));
        when(transactions.findById("tx-allocated")).thenReturn(Optional.of(own));
        when(allocations.findByTransactionIdOrderByCreatedAtAsc("tx-allocated")).thenReturn(List.of(allocation));

        mvc.perform(put("/api/finance/transactions/tx-allocated").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"EXPENSE\",\"transaction_date\":\"2026-12-01\","
                                + "\"amount\":50,\"category\":\"Feed\"}"))
                .andExpect(status().isBadRequest());

        mvc.perform(put("/api/finance/transactions/tx-allocated").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"EXPENSE\",\"transaction_date\":\"2026-12-01\","
                                + "\"amount\":100,\"category\":\"Feed\",\"livestock_id\":\"animal-1\"}"))
                package com.livestock;

import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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

@WebMvcTest(FarmTransactionController.class)
class FarmTransactionControllerTests {
    @Autowired MockMvc mvc;
    @MockitoBean FarmTransactionRepository transactions;
    @MockitoBean LivestockRepository livestock;
    @MockitoBean UserRepository users;
    @MockitoBean FarmTransactionAllocationRepository allocations;
    @MockitoBean AuthSupport auth;

    private MockHttpSession session(String email, String role) {
        MockHttpSession session = new MockHttpSession();
        when(auth.requireEmail(session)).thenReturn(email);
        when(auth.currentUserRole(session)).thenReturn(role);
        return session;
    }

    private FarmTransaction transaction(String id, String owner, String type, String date,
            String amount, String currency, String category) {
        FarmTransaction item = new FarmTransaction();
        item.setId(id);
        item.setOwnerEmail(owner);
        item.setType(type);
        item.setTransactionDate(date);
        item.setAmount(new BigDecimal(amount));
        item.setCurrency(currency);
        item.setCategory(category);
        item.setCreatedAt(new Date());
        item.setUpdatedAt(new Date());
        return item;
    }

    @Test
    void createUsesZarByDefaultAndStoresExactDecimalAmount() throws Exception {
        MockHttpSession session = session("farm@example.com", "USER");
        when(transactions.save(any(FarmTransaction.class))).thenAnswer(invocation -> {
            FarmTransaction item = invocation.getArgument(0);
            item.setId("tx-1");
            return item;
        });

        mvc.perform(post("/api/finance/transactions").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"INCOME\",\"transaction_date\":\"2026-12-01\","
                                + "\"amount\":\"1234.50\",\"category\":\"Livestock sales\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.owner_email", is("farm@example.com")))
                .andExpect(jsonPath("$.currency", is("ZAR")))
                .andExpect(jsonPath("$.amount", is(1234.50)));

        verify(transactions).save(any(FarmTransaction.class));
    }

    @Test
    void rejectsNegativeAndOverPrecisionAmounts() throws Exception {
        MockHttpSession session = session("farm@example.com", "USER");
        mvc.perform(post("/api/finance/transactions").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"EXPENSE\",\"transaction_date\":\"2026-12-01\","
                                + "\"amount\":-10,\"category\":\"Feed\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/finance/transactions").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"EXPENSE\",\"transaction_date\":\"2026-12-01\","
                                + "\"amount\":1.234,\"category\":\"Feed\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsInvalidCurrencyTypeAndDate() throws Exception {
        MockHttpSession session = session("farm@example.com", "USER");
        mvc.perform(post("/api/finance/transactions").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"TRANSFER\",\"transaction_date\":\"2026-12-01\","
                                + "\"amount\":10,\"currency\":\"ZAR\",\"category\":\"Other\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/finance/transactions").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"EXPENSE\",\"transaction_date\":\"not-a-date\","
                                + "\"amount\":10,\"currency\":\"US\",\"category\":\"Other\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/finance/transactions").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"EXPENSE\",\"transaction_date\":\"2026-12-01\","
                                + "\"amount\":10,\"currency\":\"US\",\"category\":\"Other\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void listFiltersAndCalculatesTotalsSeparatelyPerCurrency() throws Exception {
        MockHttpSession session = session("farm@example.com", "USER");
        when(transactions.findByOwnerEmailIgnoreCaseOrderByTransactionDateDescCreatedAtDesc("farm@example.com"))
                .thenReturn(List.of(
                        transaction("1", "farm@example.com", "INCOME", "2026-12-01", "100.00", "ZAR", "Sales"),
                        transaction("2", "farm@example.com", "EXPENSE", "2026-12-02", "30.00", "ZAR", "Feed"),
                        transaction("3", "farm@example.com", "INCOME", "2026-12-03", "50.00", "USD", "Sales"),
                        transaction("4", "farm@example.com", "EXPENSE", "2026-10-03", "12.00", "ZAR", "Feed")));

        mvc.perform(get("/api/finance/transactions").session(session)
                        .param("from", "2026-11-01").param("to", "2026-12-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transaction_count", is(3)))
                .andExpect(jsonPath("$.totals_by_currency.ZAR.income", is(100.00)))
                .andExpect(jsonPath("$.totals_by_currency.ZAR.expenses", is(30.00)))
                .andExpect(jsonPath("$.totals_by_currency.ZAR.net", is(70.00)))
                .andExpect(jsonPath("$.totals_by_currency.USD.net", is(50.00)));

        mvc.perform(get("/api/finance/transactions").session(session).param("category", "Feed"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transaction_count", is(2)));
    }

    @Test
    void userCannotReadOrModifyAnotherFarmsTransactions() throws Exception {
        MockHttpSession session = session("farm-a@example.com", "USER");
        FarmTransaction foreign = transaction("tx-2", "farm-b@example.com", "EXPENSE",
                "2026-12-01", "10.00", "ZAR", "Feed");
        when(transactions.findById("tx-2")).thenReturn(Optional.of(foreign));

        mvc.perform(get("/api/finance/transactions").session(session).param("farm_owner", "farm-b@example.com"))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/finance/transactions/tx-2").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"EXPENSE\",\"transaction_date\":\"2026-12-01\","
                                + "\"amount\":10,\"category\":\"Feed\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/finance/transactions/tx-2").session(session))
                .andExpect(status().isForbidden());
    }

    @Test
    void ownerCanEditAndDeleteTheirOwnTransaction() throws Exception {
        MockHttpSession session = session("farm@example.com", "USER");
        FarmTransaction own = transaction("tx-own", "farm@example.com", "EXPENSE",
                "2026-12-01", "10.00", "ZAR", "Feed");
        when(transactions.findById("tx-own")).thenReturn(Optional.of(own));
        when(transactions.save(any(FarmTransaction.class))).thenAnswer(invocation -> invocation.getArgument(0));

        mvc.perform(put("/api/finance/transactions/tx-own").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"EXPENSE\",\"transaction_date\":\"2026-12-02\","
                                + "\"amount\":25.75,\"currency\":\"ZAR\",\"category\":\"Veterinary\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount", is(25.75)))
                .andExpect(jsonPath("$.category", is("Veterinary")));

        mvc.perform(delete("/api/finance/transactions/tx-own").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)));
        verify(transactions).delete(own);
    }

    @Test
    void userCannotCreateTransactionForAnotherFarm() throws Exception {
        MockHttpSession session = session("farm-a@example.com", "USER");
        mvc.perform(post("/api/finance/transactions").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"EXPENSE\",\"transaction_date\":\"2026-12-01\","
                                + "\"amount\":10,\"category\":\"Feed\","
                                + "\"farm_owner\":\"farm-b@example.com\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void transactionEditsCannotDoubleCountOrInvalidateExistingAllocations() throws Exception {
        MockHttpSession session = session("farm@example.com", "USER");
        FarmTransaction own = transaction("tx-allocated", "farm@example.com", "EXPENSE",
                "2026-12-01", "100.00", "ZAR", "Feed");
        FarmTransactionAllocation allocation = new FarmTransactionAllocation();
        allocation.setId("allocation-1");
        allocation.setTransactionId("tx-allocated");
        allocation.setLivestockId("animal-1");
        allocation.setOwnerEmail("farm@example.com");
        allocation.setAllocatedAmount(new BigDecimal("60.00"));
        when(transactions.findById("tx-allocated")).thenReturn(Optional.of(own));
        when(allocations.findByTransactionIdOrderByCreatedAtAsc("tx-allocated")).thenReturn(List.of(allocation));

        mvc.perform(put("/api/finance/transactions/tx-allocated").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"EXPENSE\",\"transaction_date\":\"2026-12-01\","
                                + "\"amount\":50,\"category\":\"Feed\"}"))
                .andExpect(status().isBadRequest());

        mvc.perform(put("/api/finance/transactions/tx-allocated").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"EXPENSE\",\"transaction_date\":\"2026-12-01\","
                                + "\"amount\":100,\"category\":\"Feed\",\"livestock_id\":\"animal-1\"}"))
                .andExpect(status().isConflict());

        mvc.perform(put("/api/finance/transactions/tx-allocated").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"EXPENSE\",\"transaction_date\":\"2026-12-01\","
                                + "\"amount\":100,\"category\":\"Feed\","
                                + "\"farm_owner\":\"other@example.com\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void buyerCannotAccessFinance() throws Exception {
        MockHttpSession session = session("buyer@example.com", "BUYER");
        mvc.perform(get("/api/finance/transactions").session(session))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCanFilterAcrossFarmAccounts() throws Exception {
        MockHttpSession session = session("admin@example.com", "ADMIN");
        when(transactions.findAll()).thenReturn(List.of(
                transaction("1", "farm-a@example.com", "INCOME", "2026-12-01", "100.00", "ZAR", "Sales"),
                transaction("2", "farm-b@example.com", "EXPENSE", "2026-12-02", "20.00", "ZAR", "Feed")));

        mvc.perform(get("/api/finance/transactions").session(session).param("farm_owner", "farm-b@example.com"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transaction_count", is(1)))
                .andExpect(jsonPath("$.transactions[0].owner_email", is("farm-b@example.com")));
    }

    @Test
    void animalReferenceMustBelongToSelectedFarm() throws Exception {
        MockHttpSession session = session("farm-a@example.com", "USER");
        Livestock animal = new Livestock();
        animal.setId("animal-b");
        animal.setCreatedByEmail("farm-b@example.com");
        when(livestock.findById("animal-b")).thenReturn(Optional.of(animal));

        mvc.perform(post("/api/finance/transactions").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"EXPENSE\",\"transaction_date\":\"2026-12-01\","
                                + "\"amount\":10,\"category\":\"Feed\",\"livestock_id\":\"animal-b\"}"))
                .andExpect(status().isForbidden());
    }
}
