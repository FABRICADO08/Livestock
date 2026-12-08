package com.livestock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.hamcrest.Matchers.is;

@WebMvcTest(MedicationTreatmentController.class)
class MedicationTreatmentControllerTests {
    @Autowired MockMvc mvc;
    @MockitoBean MedicationProductRepository products;
    @MockitoBean MedicationTreatmentRepository treatments;
    @MockitoBean HealthRecordRepository healthRecords;
    @MockitoBean HealthRecordAuditRepository audits;
    @MockitoBean LivestockRepository livestock;
    @MockitoBean AuthSupport auth;

    private MockHttpSession userSession() {
        MockHttpSession session = new MockHttpSession();
        when(auth.requireEmail(session)).thenReturn("owner@example.com");
        when(auth.currentUserRole(session)).thenReturn("USER");
        return session;
    }

    private MedicationProduct product() {
        MedicationProduct product = new MedicationProduct();
        product.setId("med-1");
        product.setOwnerEmail("owner@example.com");
        product.setProductName("Broad-spectrum treatment");
        product.setQuantity(new BigDecimal("10.000"));
        product.setUnit("ml");
        product.setExpiryDate("2027-12-31");
        return product;
    }

    private Livestock animal() {
        Livestock animal = new Livestock();
        animal.setId("animal-1");
        animal.setCreatedByEmail("owner@example.com");
        return animal;
    }

    @Test
    void treatmentConsumesStockAndCalculatesMeatAndMilkReleaseDates() throws Exception {
        MockHttpSession session = userSession();
        when(products.findByIdForUpdate("med-1")).thenReturn(Optional.of(product()));
        when(livestock.findById("animal-1")).thenReturn(Optional.of(animal()));
        when(healthRecords.save(any(HealthRecord.class))).thenAnswer(invocation -> {
            HealthRecord record = invocation.getArgument(0);
            record.setId("health-1");
            return record;
        });

        mvc.perform(post("/api/medications/med-1/treatments").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"livestock_id\":\"animal-1\",\"record_date\":\"2026-12-01\","
                                + "\"quantity_used\":3,\"meat_withdrawal_days\":10,"
                                + "\"milk_withdrawal_days\":5,\"vet\":\"Dr Vet\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.health_record_id", is("health-1")))
                .andExpect(jsonPath("$.remaining_quantity", is(7.000)))
                .andExpect(jsonPath("$.meat_release_date", is("2026-12-11")))
                .andExpect(jsonPath("$.milk_release_date", is("2026-12-06")));

        verify(products).save(any(MedicationProduct.class));
        verify(treatments).save(any(MedicationTreatment.class));
    }

    @Test
    void treatmentRejectsInsufficientStock() throws Exception {
        MockHttpSession session = userSession();
        MedicationProduct product = product();
        product.setQuantity(new BigDecimal("1.000"));
        when(products.findByIdForUpdate("med-1")).thenReturn(Optional.of(product));
        when(livestock.findById("animal-1")).thenReturn(Optional.of(animal()));

        mvc.perform(post("/api/medications/med-1/treatments").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"livestock_id\":\"animal-1\",\"record_date\":\"2026-12-01\","
                                + "\"quantity_used\":3,\"meat_withdrawal_days\":0,\"milk_withdrawal_days\":0}"))
                .andExpect(status().isConflict());
    }

    @Test
    void animalWithdrawalStatusReturnsActiveMeatAndMilkReleaseDates() throws Exception {
        MockHttpSession session = userSession();
        when(livestock.findById("animal-1")).thenReturn(Optional.of(animal()));
        MedicationTreatment treatment = new MedicationTreatment();
        treatment.setHealthRecordId("health-1");
        treatment.setLivestockId("animal-1");
        treatment.setProductId("med-1");
        treatment.setMeatReleaseDate(java.time.LocalDate.now().plusDays(5).toString());
        treatment.setMilkReleaseDate(java.time.LocalDate.now().plusDays(2).toString());
        when(treatments.findByLivestockId("animal-1")).thenReturn(List.of(treatment));

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/livestock/animal-1/withdrawal-status").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.on_withdrawal", is(true)))
                .andExpect(jsonPath("$.warnings[0].health_record_id", is("health-1")));
    }

    @Test
    void treatmentRejectsExpiredMedication() throws Exception {
        MockHttpSession session = userSession();
        MedicationProduct expired = product();
        expired.setExpiryDate("2026-11-30");
        when(products.findByIdForUpdate("med-1")).thenReturn(Optional.of(expired));
        when(livestock.findById("animal-1")).thenReturn(Optional.of(animal()));

        mvc.perform(post("/api/medications/med-1/treatments").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"livestock_id\":\"animal-1\",\"record_date\":\"2026-12-01\","
                                + "\"quantity_used\":1,\"meat_withdrawal_days\":0,\"milk_withdrawal_days\":0}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void treatmentRejectsBuyer() throws Exception {
        MockHttpSession session = new MockHttpSession();
        when(auth.requireEmail(session)).thenReturn("buyer@example.com");
        when(auth.currentUserRole(session)).thenReturn("BUYER");

        mvc.perform(post("/api/medications/med-1/treatments").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void treatmentRejectsAnotherOwnersAnimal() throws Exception {
        MockHttpSession session = userSession();
        Livestock other = animal();
        other.setCreatedByEmail("other@example.com");
        when(products.findByIdForUpdate("med-1")).thenReturn(Optional.of(product()));
        when(livestock.findById("animal-1")).thenReturn(Optional.of(other));

        mvc.perform(post("/api/medications/med-1/treatments").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"livestock_id\":\"animal-1\",\"record_date\":\"2026-12-01\","
                                + "\"quantity_used\":1,\"meat_withdrawal_days\":0,\"milk_withdrawal_days\":0}"))
                .andExpect(status().isForbidden());
    }
}
