package com.livestock;

import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

@WebMvcTest(MedicationStockController.class)
class MedicationStockControllerTests {
    @Autowired private MockMvc mockMvc;
    @MockitoBean private MedicationStockRepository stockRepository;
    @MockitoBean private HealthRecordRepository healthRecordRepository;
    @MockitoBean private InventoryMovementRepository movementRepository;
    @MockitoBean private InventoryMovementSupport movementSupport;
    @MockitoBean private LivestockRepository livestockRepository;
    @MockitoBean private AuthSupport auth;

    private MockHttpSession session(String email, String role) {
        MockHttpSession session = new MockHttpSession();
        when(auth.requireEmail(session)).thenReturn(email);
        when(auth.currentUserRole(session)).thenReturn(role);
        return session;
    }

    @Test
    void createsStockForAuthenticatedOwner() throws Exception {
        MockHttpSession session = session("farmer@example.com", "USER");
        when(movementSupport.recordMedicationMovement(any(MedicationStock.class), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(BigDecimal.TEN);
        when(stockRepository.save(any(MedicationStock.class))).thenAnswer(call -> {
            MedicationStock stock = call.getArgument(0);
            stock.setId("m1");
            stock.setCreatedAt(new Date());
            stock.setUpdatedAt(new Date());
            return stock;
        });
        mockMvc.perform(post("/api/medications").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"product_name\":\"Oxytetracycline\",\"batch_number\":\"B-01\",\"quantity\":10,\"unit\":\"ml\",\"expiry_date\":\"2027-03-01\",\"supplier\":\"VetCo\",\"low_stock_threshold\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.medication.id", is("m1")))
                .andExpect(jsonPath("$.medication.owner_email", is("farmer@example.com")));
    }

    @Test
    void rejectsNegativeStockQuantity() throws Exception {
        MockHttpSession session = session("farmer@example.com", "USER");
        mockMvc.perform(post("/api/medications").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"product_name\":\"Medicine\",\"batch_number\":\"B-02\",\"quantity\":-1,\"unit\":\"ml\",\"expiry_date\":\"2027-03-01\",\"low_stock_threshold\":0}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void buyersCannotAccessMedicationStock() throws Exception {
        MockHttpSession session = session("buyer@example.com", "BUYER");
        mockMvc.perform(get("/api/medications").session(session))
                .andExpect(status().isForbidden());
    }

    @Test
    void refusesToDeleteStockReferencedByTreatmentHistory() throws Exception {
        MockHttpSession session = session("farmer@example.com", "USER");
        MedicationStock stock = new MedicationStock();
        stock.setId("m1");
        stock.setOwnerEmail("farmer@example.com");
        when(stockRepository.findById("m1")).thenReturn(Optional.of(stock));
        when(healthRecordRepository.countByMedicationId("m1")).thenReturn(1L);
        mockMvc.perform(delete("/api/medications/m1").session(session))
                .andExpect(status().isConflict());
    }

    @Test
    void medicationStockMovementUpdatesTheLedgerDerivedBalance() throws Exception {
        MockHttpSession session = session("farmer@example.com", "USER");
        MedicationStock stock = new MedicationStock();
        stock.setId("m1");
        stock.setOwnerEmail("farmer@example.com");
        stock.setProductName("Medicine");
        stock.setBatchNumber("B-04");
        stock.setQuantity(5);
        stock.setUnit("ml");
        stock.setExpiryDate("2027-03-01");
        when(stockRepository.findById("m1")).thenReturn(Optional.of(stock));
        when(movementSupport.recordMedicationMovement(any(MedicationStock.class), any(), any(), any(),
                any(), any(), any(), any(), any())).thenReturn(BigDecimal.valueOf(7.5));
        when(stockRepository.save(any(MedicationStock.class))).thenAnswer(call -> call.getArgument(0));
        InventoryMovement movement = new InventoryMovement();
        movement.setId("move-1");
        movement.setMovementType("RECEIPT");
        movement.setQuantityDelta(new BigDecimal("2.500"));
        movement.setMovementDate("2026-12-01");
        when(movementRepository.findByMedicationStockIdOrderByMovementDateDescCreatedAtDesc("m1"))
                .thenReturn(List.of(movement));

        mockMvc.perform(post("/api/medications/m1/movements").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"movement_type\":\"RECEIPT\",\"quantity\":2.5,\"movement_date\":\"2026-12-01\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.current_quantity", is(7.5)))
                .andExpect(jsonPath("$.unit", is("ml")));
    }

    @Test
    void flagsExpiredAndLowStockItems() throws Exception {
        MockHttpSession session = session("farmer@example.com", "USER");
        MedicationStock stock = new MedicationStock();
        stock.setId("m1");
        stock.setProductName("Expired medicine");
        stock.setBatchNumber("B-03");
        stock.setQuantity(1);
        stock.setUnit("ml");
        stock.setExpiryDate("2020-01-01");
        stock.setLowStockThreshold(2);
        stock.setOwnerEmail("farmer@example.com");
        when(stockRepository.findByOwnerEmailIgnoreCaseAndActiveTrue("farmer@example.com")).thenReturn(List.of(stock));
        when(movementSupport.medicationBalance(stock)).thenReturn(BigDecimal.ONE);
        mockMvc.perform(get("/api/medications").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].is_expired", is(true)))
                .andExpect(jsonPath("$[0].is_low_stock", is(true)))
                .andExpect(jsonPath("$[0].status", is("EXPIRED")));
    }
}
