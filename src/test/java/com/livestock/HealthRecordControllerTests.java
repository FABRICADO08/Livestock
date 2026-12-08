package com.livestock;

import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(HealthRecordController.class)
@Import(NoopTransactionManagerConfig.class)
class HealthRecordControllerTests {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private HealthRecordRepository healthRecordRepository;

    @MockitoBean
    private HealthRecordAuditRepository auditRepository;

    @MockitoBean
    private MedicationStockRepository medicationStockRepository;

    @MockitoBean
    private InventoryMovementSupport inventoryMovements;

    @MockitoBean
    private LivestockRepository livestockRepository;

    @MockitoBean
    private AuthSupport auth;

    @MockitoBean
    private NotificationSupport notifications;

    private MockHttpSession sessionAs(String email) {
        MockHttpSession session = new MockHttpSession();
        when(auth.requireEmail(session)).thenReturn(email);
        when(auth.currentUserRole(session)).thenReturn("USER");
        return session;
    }

    private Livestock ownedAnimal(String email) {
        Livestock animal = new Livestock();
        animal.setId("a1");
        animal.setSpecies("Cattle");
        animal.setCreatedByEmail(email);
        return animal;
    }

    @Test
    void listReturnsRecordsForAnimal() throws Exception {
        MockHttpSession session = sessionAs("user@example.com");
        when(livestockRepository.findById("a1")).thenReturn(Optional.of(ownedAnimal("user@example.com")));

        HealthRecord record = new HealthRecord();
        record.setId("h1");
        record.setLivestockId("a1");
        record.setType("Vaccination");
        record.setRecordDate("2026-09-01");
        record.setNextDueDate("2027-09-01");
        when(healthRecordRepository.findByLivestockId("a1")).thenReturn(List.of(record));

        mockMvc.perform(get("/api/livestock/a1/health-records").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id", is("h1")))
                .andExpect(jsonPath("$[0].type", is("Vaccination")))
                .andExpect(jsonPath("$[0].next_due_date", is("2027-09-01")));
    }

    @Test
    void listRejectsOtherUsersAnimal() throws Exception {
        MockHttpSession session = sessionAs("intruder@example.com");
        when(livestockRepository.findById("a1")).thenReturn(Optional.of(ownedAnimal("owner@example.com")));
        mockMvc.perform(get("/api/livestock/a1/health-records").session(session))
                .andExpect(status().isForbidden());
    }

    @Test
    void listSortsTimelineNewestFirst() throws Exception {
        MockHttpSession session = sessionAs("user@example.com");
        when(livestockRepository.findById("a1")).thenReturn(Optional.of(ownedAnimal("user@example.com")));
        HealthRecord older = new HealthRecord();
        older.setId("older");
        older.setLivestockId("a1");
        older.setType("Treatment");
        older.setRecordDate("2026-08-01");
        HealthRecord newer = new HealthRecord();
        newer.setId("newer");
        newer.setLivestockId("a1");
        newer.setType("Vet Visit");
        newer.setRecordDate("2026-10-01");
        when(healthRecordRepository.findByLivestockId("a1")).thenReturn(List.of(older, newer));

        mockMvc.perform(get("/api/livestock/a1/health-records").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id", is("newer")))
                .andExpect(jsonPath("$[1].id", is("older")));
    }

    @Test
    void updateRejectsOtherUsersAnimal() throws Exception {
        MockHttpSession session = sessionAs("intruder@example.com");
        when(livestockRepository.findById("a1")).thenReturn(Optional.of(ownedAnimal("owner@example.com")));
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
                        "/api/livestock/a1/health-records/h1")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"Diagnosis\",\"record_date\":\"2026-10-02\"}"))
                .andExpect(status().isForbidden());
    }


    @Test
    void treatmentConsumesStockAndCalculatesWithdrawalReleaseDates() throws Exception {
        MockHttpSession session = sessionAs("user@example.com");
        when(livestockRepository.findById("a1")).thenReturn(Optional.of(ownedAnimal("user@example.com")));
        MedicationStock stock = new MedicationStock();
        stock.setId("m1");
        stock.setOwnerEmail("user@example.com");
        stock.setProductName("Oxytetracycline");
        stock.setBatchNumber("B-01");
        stock.setQuantity(10);
        stock.setUnit("ml");
        stock.setExpiryDate("2027-05-01");
        when(medicationStockRepository.findById("m1")).thenReturn(Optional.of(stock));
        when(medicationStockRepository.save(any(MedicationStock.class))).thenAnswer(call -> call.getArgument(0));
        when(inventoryMovements.medicationBalance(stock)).thenReturn(java.math.BigDecimal.TEN);
        when(inventoryMovements.recordMedicationMovement(stock, "USAGE", java.math.BigDecimal.valueOf(2.5),
                "2026-12-01", null, "Health record treatment",
                "Medication consumed for Treatment", null, "a1"))
                .thenReturn(java.math.BigDecimal.valueOf(7.5));
        when(healthRecordRepository.save(any(HealthRecord.class))).thenAnswer(call -> {
            HealthRecord record = call.getArgument(0);
            record.setId("h-treatment");
            return record;
        });

        mockMvc.perform(post("/api/livestock/a1/health-records").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type":"Treatment","record_date":"2026-12-01","medication_id":"m1",
                                 "quantity_used":2.5,"meat_withdrawal_days":7,"milk_withdrawal_days":3}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.record.medication_name", is("Oxytetracycline")))
                .andExpect(jsonPath("$.record.meat_release_date", is("2026-12-08")))
                .andExpect(jsonPath("$.record.milk_release_date", is("2026-12-04")));
        org.assertj.core.api.Assertions.assertThat(stock.getQuantity()).isEqualTo(7.5);
    }

    @Test
    void treatmentCannotUseExpiredMedicationStock() throws Exception {
        MockHttpSession session = sessionAs("user@example.com");
        when(livestockRepository.findById("a1")).thenReturn(Optional.of(ownedAnimal("user@example.com")));
        MedicationStock stock = new MedicationStock();
        stock.setId("m1");
        stock.setOwnerEmail("user@example.com");
        stock.setProductName("Expired medicine");
        stock.setBatchNumber("B-OLD");
        stock.setQuantity(10);
        stock.setUnit("ml");
        stock.setExpiryDate("2020-01-01");
        when(medicationStockRepository.findById("m1")).thenReturn(Optional.of(stock));

        mockMvc.perform(post("/api/livestock/a1/health-records").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type":"Treatment","record_date":"2026-12-01","medication_id":"m1",
                                 "quantity_used":1,"meat_withdrawal_days":0,"milk_withdrawal_days":0}
                                """))
                .andExpect(status().isConflict());
        org.assertj.core.api.Assertions.assertThat(stock.getQuantity()).isEqualTo(10);
    }

    @Test
    void createSavesRecordAndMarksVaccinated() throws Exception {
        MockHttpSession session = sessionAs("user@example.com");
        Livestock animal = ownedAnimal("user@example.com");
        when(livestockRepository.findById("a1")).thenReturn(Optional.of(animal));
        when(healthRecordRepository.save(any(HealthRecord.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        String body = "{"
                + "\"type\":\"Vaccination\","
                + "\"record_date\":\"2026-09-30\","
                + "\"next_due_date\":\"2027-09-30\","
                + "\"vet\":\"Dr. Smith\","
                + "\"notes\":\"Annual vaccine\""
                + "}";

        mockMvc.perform(post("/api/livestock/a1/health-records")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("success")))
                .andExpect(jsonPath("$.record.type", is("Vaccination")));

        ArgumentCaptor<HealthRecord> captor = ArgumentCaptor.forClass(HealthRecord.class);
        verify(healthRecordRepository).save(captor.capture());
        org.assertj.core.api.Assertions.assertThat(captor.getValue().getLivestockId()).isEqualTo("a1");
        org.assertj.core.api.Assertions.assertThat(captor.getValue().getCreatedByEmail())
                .isEqualTo("user@example.com");

        // A vaccination updates the animal's vaccination status
        verify(livestockRepository).save(animal);
        org.assertj.core.api.Assertions.assertThat(animal.getVaccinationStatus()).isEqualTo("Vaccinated");
    }

    @Test
    void createRejectsInvalidType() throws Exception {
        MockHttpSession session = sessionAs("user@example.com");
        when(livestockRepository.findById("a1")).thenReturn(Optional.of(ownedAnimal("user@example.com")));

        String body = "{\"type\":\"Surgery\",\"record_date\":\"2026-09-30\"}";

        mockMvc.perform(post("/api/livestock/a1/health-records")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error", is("Type must be Vaccination, Deworming, Treatment, Diagnosis, Vet Visit or Checkup")));
    }

    @Test
    void createRejectsMissingDate() throws Exception {
        MockHttpSession session = sessionAs("user@example.com");
        when(livestockRepository.findById("a1")).thenReturn(Optional.of(ownedAnimal("user@example.com")));

        String body = "{\"type\":\"Checkup\"}";

        mockMvc.perform(post("/api/livestock/a1/health-records")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());
    }

    @Test
    void createRejectsOtherUsersAnimal() throws Exception {
        MockHttpSession session = sessionAs("intruder@example.com");
        when(livestockRepository.findById("a1")).thenReturn(Optional.of(ownedAnimal("owner@example.com")));

        String body = "{\"type\":\"Checkup\",\"record_date\":\"2026-09-30\"}";

        postHealthRecordAndExpectForbidden(session, body);
    }

    @Test
    void buyerCannotAddHealthRecord() throws Exception {
        MockHttpSession session = new MockHttpSession();
        when(auth.requireEmail(session)).thenReturn("buyer@example.com");
        when(auth.currentUserRole(session)).thenReturn("BUYER");
        when(livestockRepository.findById("a1")).thenReturn(Optional.of(ownedAnimal("owner@example.com")));

        String body = "{\"type\":\"Checkup\",\"record_date\":\"2026-09-30\"}";

        postHealthRecordAndExpectForbidden(session, body);
    }

    private void postHealthRecordAndExpectForbidden(MockHttpSession session, String body) throws Exception {
        mockMvc.perform(post("/api/livestock/a1/health-records")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());
    }


    @Test
    void updateSavesChangesAndAuditSnapshot() throws Exception {
        MockHttpSession session = sessionAs("user@example.com");
        when(livestockRepository.findById("a1")).thenReturn(Optional.of(ownedAnimal("user@example.com")));
        HealthRecord existing = new HealthRecord();
        existing.setId("h1");
        existing.setLivestockId("a1");
        existing.setType("Checkup");
        existing.setRecordDate("2026-09-01");
        when(healthRecordRepository.findById("h1")).thenReturn(Optional.of(existing));
        when(healthRecordRepository.save(any(HealthRecord.class))).thenAnswer(invocation -> invocation.getArgument(0));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
                        "/api/livestock/a1/health-records/h1")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"Diagnosis\",\"record_date\":\"2026-10-02\",\"vet\":\"Dr Vet\",\"notes\":\"Follow-up\",\"next_due_date\":\"2026-11-02\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.record.type", is("Diagnosis")));
        verify(auditRepository, times(2)).save(any(HealthRecordAudit.class));
        org.assertj.core.api.Assertions.assertThat(existing.getRecordDate()).isEqualTo("2026-10-02");
    }

    @Test
    void buyerCannotReadAuditHistory() throws Exception {
        MockHttpSession session = new MockHttpSession();
        when(auth.requireEmail(session)).thenReturn("buyer@example.com");
        when(auth.currentUserRole(session)).thenReturn("BUYER");
        mockMvc.perform(get("/api/livestock/a1/health-records/h1/history").session(session))
                .andExpect(status().isForbidden());
    }


    @Test
    void historyReturnsSnapshotsForOwnedAnimal() throws Exception {
        MockHttpSession session = sessionAs("user@example.com");
        when(livestockRepository.findById("a1")).thenReturn(Optional.of(ownedAnimal("user@example.com")));
        HealthRecordAudit entry = new HealthRecordAudit();
        entry.setId("audit-1");
        entry.setRecordId("h1");
        entry.setLivestockId("a1");
        entry.setAction("UPDATED");
        entry.setChangedByEmail("user@example.com");
        entry.setChangedAt(new java.util.Date());
        entry.setType("Diagnosis");
        entry.setRecordDate("2026-10-02");
        when(auditRepository.findByRecordIdOrderByChangedAtDesc("h1")).thenReturn(List.of(entry));

        mockMvc.perform(get("/api/livestock/a1/health-records/h1/history").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].action", is("UPDATED")))
                .andExpect(jsonPath("$[0].type", is("Diagnosis")));
    }

    @Test
    void reminderCandidateLogic() {
        HealthRecord due = new HealthRecord();
        due.setType(HealthRecord.TYPE_VACCINATION);
        due.setNextDueDate(java.time.LocalDate.now().toString());
        org.assertj.core.api.Assertions.assertThat(HealthRecordController.isReminderCandidate(due)).isTrue();
        org.assertj.core.api.Assertions.assertThat(HealthRecordController.daysUntilDue(due)).isZero();

        HealthRecord overdue = new HealthRecord();
        overdue.setType(HealthRecord.TYPE_VACCINATION);
        overdue.setNextDueDate(java.time.LocalDate.now().minusDays(5).toString());
        org.assertj.core.api.Assertions.assertThat(HealthRecordController.isReminderCandidate(overdue)).isTrue();
        org.assertj.core.api.Assertions.assertThat(HealthRecordController.daysUntilDue(overdue)).isEqualTo(-5);

        HealthRecord future = new HealthRecord();
        future.setType(HealthRecord.TYPE_VACCINATION);
        future.setNextDueDate(java.time.LocalDate.now().plusDays(90).toString());
        org.assertj.core.api.Assertions.assertThat(HealthRecordController.isReminderCandidate(future)).isFalse();

        HealthRecord none = new HealthRecord();
        none.setType(HealthRecord.TYPE_VACCINATION);
        org.assertj.core.api.Assertions.assertThat(HealthRecordController.isReminderCandidate(none)).isFalse();
        org.assertj.core.api.Assertions.assertThat(HealthRecordController.daysUntilDue(none)).isNull();

        HealthRecord treatment = new HealthRecord();
        treatment.setType(HealthRecord.TYPE_TREATMENT);
        treatment.setNextDueDate(java.time.LocalDate.now().toString());
        org.assertj.core.api.Assertions.assertThat(HealthRecordController.isReminderCandidate(treatment)).isTrue();
    }
}
