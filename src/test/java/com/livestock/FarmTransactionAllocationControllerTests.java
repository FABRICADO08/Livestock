package com.livestock;

import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(FarmTransactionAllocationController.class)
class FarmTransactionAllocationControllerTests {
    @Autowired MockMvc mvc;
    @MockitoBean FarmTransactionRepository transactions;
    @MockitoBean FarmTransactionAllocationRepository allocations;
    @MockitoBean LivestockRepository livestock;
    @MockitoBean AuthSupport auth;

    private MockHttpSession session(String email, String role) {
        MockHttpSession session = new MockHttpSession();
        when(auth.requireEmail(session)).thenReturn(email);
        when(auth.currentUserRole(session)).thenReturn(role);
        return session;
    }

    private FarmTransaction transaction(String id, String owner, String animalId) {
        FarmTransaction transaction = new FarmTransaction();
        transaction.setId(id);
        transaction.setOwnerEmail(owner);
        transaction.setType("EXPENSE");
        transaction.setTransactionDate("2026-12-01");
        transaction.setAmount(new BigDecimal("100.00"));
        transaction.setCurrency("ZAR");
        transaction.setCategory("Feed");
        transaction.setLivestockId(animalId);
        return transaction;
    }

    private Livestock animal(String id, String owner) {
        Livestock animal = new Livestock();
        animal.setId(id);
        animal.setCreatedByEmail(owner);
        return animal;
    }

    @Test
    void allocatesPartOfATransactionAcrossMultipleAnimalsWithoutExceedingTotal() throws Exception {
        MockHttpSession session = session("farm@example.com", "USER");
        when(transactions.findById("tx-1")).thenReturn(Optional.of(transaction("tx-1", "farm@example.com", null)));
        when(livestock.findById("a1")).thenReturn(Optional.of(animal("a1", "farm@example.com")));
        when(livestock.findById("a2")).thenReturn(Optional.of(animal("a2", "farm@example.com")));
        when(allocations.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));

        mvc.perform(put("/api/finance/transactions/tx-1/allocations").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"allocations\":[{\"livestock_id\":\"a1\",\"amount\":30.00},"
                                + "{\"livestock_id\":\"a2\",\"amount\":20.00}]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.allocated_total", is(50.00)))
                .andExpect(jsonPath("$.unallocated_amount", is(50.00)))
                .andExpect(jsonPath("$.allocations.length()", is(2)));
        verify(allocations).deleteByTransactionId("tx-1");
    }

    @Test
    void rejectsAllocationsThatExceedTransactionAmount() throws Exception {
        MockHttpSession session = session("farm@example.com", "USER");
        when(transactions.findById("tx-1")).thenReturn(Optional.of(transaction("tx-1", "farm@example.com", null)));
        when(livestock.findById("a1")).thenReturn(Optional.of(animal("a1", "farm@example.com")));
        when(livestock.findById("a2")).thenReturn(Optional.of(animal("a2", "farm@example.com")));

        mvc.perform(put("/api/finance/transactions/tx-1/allocations").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"allocations\":[{\"livestock_id\":\"a1\",\"amount\":60},"
                                + "{\"livestock_id\":\"a2\",\"amount\":50}]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsDuplicateAnimalsAndCrossFarmReferences() throws Exception {
        MockHttpSession session = session("farm@example.com", "USER");
        when(transactions.findById("tx-1")).thenReturn(Optional.of(transaction("tx-1", "farm@example.com", null)));
        when(livestock.findById("a1")).thenReturn(Optional.of(animal("a1", "farm@example.com")));
        when(livestock.findById("other")).thenReturn(Optional.of(animal("other", "other@example.com")));

        mvc.perform(put("/api/finance/transactions/tx-1/allocations").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"allocations\":[{\"livestock_id\":\"a1\",\"amount\":10},"
                                + "{\"livestock_id\":\"a1\",\"amount\":10}]}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/finance/transactions/tx-1/allocations").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"allocations\":[{\"livestock_id\":\"other\",\"amount\":10}]}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void rejectsDirectAnimalTransactionsAndForeignFarmTransactions() throws Exception {
        MockHttpSession session = session("farm@example.com", "USER");
        when(transactions.findById("direct")).thenReturn(Optional.of(transaction("direct", "farm@example.com", "a1")));
        when(transactions.findById("foreign")).thenReturn(Optional.of(transaction("foreign", "other@example.com", null)));

        mvc.perform(put("/api/finance/transactions/direct/allocations").session(session)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"allocations\":[]}"))
                .andExpect(status().isConflict());
        mvc.perform(get("/api/finance/transactions/foreign/allocations").session(session))
                .andExpect(status().isForbidden());
    }

    @Test
    void buyersCannotAccessAllocations() throws Exception {
        MockHttpSession session = session("buyer@example.com", "BUYER");
        mvc.perform(get("/api/finance/transactions/tx-1/allocations").session(session))
                .andExpect(status().isForbidden());
    }
}
