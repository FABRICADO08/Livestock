package com.livestock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.Date;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(BreedingReminderController.class)
class BreedingReminderControllerTests {
    @Autowired private MockMvc mockMvc;
    @MockitoBean private BreedingRecordRepository records;
    @MockitoBean private LivestockRepository livestock;
    @MockitoBean private AuthSupport auth;
    @MockitoBean private NotificationSupport notifications;

    @Test
    void returnsUpcomingBirthAndNotifiesAnimalOwner() throws Exception {
        MockHttpSession session = new MockHttpSession();
        when(auth.requireEmail(session)).thenReturn("farmer@example.com");
        when(auth.currentUserRole(session)).thenReturn("USER");
        Livestock dam = new Livestock();
        dam.setId("dam-1"); dam.setSpecies("Cattle"); dam.setIdTag("C-101");
        dam.setGender("Female"); dam.setCreatedByEmail("farmer@example.com");
        BreedingRecord confirmation = new BreedingRecord();
        confirmation.setLivestockId("dam-1");
        confirmation.setEventType(BreedingRecord.PREGNANCY_CONFIRMATION);
        confirmation.setEventDate(LocalDate.now().minusDays(20).toString());
        confirmation.setExpectedBirthDate(LocalDate.now().plusDays(10).toString());
        confirmation.setSireId("sire-1");
        when(livestock.findAll()).thenReturn(List.of(dam));
        when(records.findAll()).thenReturn(List.of(confirmation));

        mockMvc.perform(get("/api/livestock/breeding-due").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].livestock_id").value("dam-1"))
                .andExpect(jsonPath("$[0].expected_birth_date").value(confirmation.getExpectedBirthDate()))
                .andExpect(jsonPath("$[0].days_until_due").value(10));
        verify(notifications).notifyBreedingDue("farmer@example.com", "Cattle · C-101",
                confirmation.getExpectedBirthDate(), "animals?livestockId=dam-1&expected=" + confirmation.getExpectedBirthDate());
    }

    @Test
    void doesNotReturnPregnancyThatAlreadyEnded() throws Exception {
        MockHttpSession session = new MockHttpSession();
        when(auth.requireEmail(session)).thenReturn("farmer@example.com");
        when(auth.currentUserRole(session)).thenReturn("USER");
        Livestock dam = new Livestock();
        dam.setId("dam-1"); dam.setSpecies("Cattle"); dam.setCreatedByEmail("farmer@example.com");
        BreedingRecord confirmation = new BreedingRecord();
        confirmation.setLivestockId("dam-1"); confirmation.setEventType(BreedingRecord.PREGNANCY_CONFIRMATION);
        confirmation.setEventDate(LocalDate.now().minusDays(20).toString());
        confirmation.setExpectedBirthDate(LocalDate.now().plusDays(10).toString());
        BreedingRecord outcome = new BreedingRecord();
        outcome.setLivestockId("dam-1"); outcome.setEventType(BreedingRecord.PREGNANCY_OUTCOME);
        outcome.setEventDate(LocalDate.now().minusDays(2).toString()); outcome.setOutcome("ABORTED");
        when(livestock.findAll()).thenReturn(List.of(dam));
        when(records.findAll()).thenReturn(List.of(confirmation, outcome));

        mockMvc.perform(get("/api/livestock/breeding-due").session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0]").doesNotExist());
    }

    @Test
    void buyerCannotAccessBreedingReminders() throws Exception {
        MockHttpSession session = new MockHttpSession();
        when(auth.requireEmail(session)).thenReturn("buyer@example.com");
        when(auth.currentUserRole(session)).thenReturn("BUYER");
        mockMvc.perform(get("/api/livestock/breeding-due").session(session))
                .andExpect(status().isForbidden());
    }

    @Test
    void hidesOldExpectedBirthAfterANewMatingCycleStarts() throws Exception {
        MockHttpSession session = new MockHttpSession();
        when(auth.requireEmail(session)).thenReturn("farmer@example.com");
        when(auth.currentUserRole(session)).thenReturn("USER");
        Livestock dam = new Livestock();
        dam.setId("dam-1"); dam.setSpecies("Cattle"); dam.setCreatedByEmail("farmer@example.com");
        BreedingRecord confirmation = new BreedingRecord();
        confirmation.setLivestockId("dam-1");
        confirmation.setEventType(BreedingRecord.PREGNANCY_CONFIRMATION);
        confirmation.setEventDate(LocalDate.now().minusDays(30).toString());
        confirmation.setExpectedBirthDate(LocalDate.now().plusDays(20).toString());
        BreedingRecord newMating = new BreedingRecord();
        newMating.setLivestockId("dam-1");
        newMating.setEventType(BreedingRecord.MATING);
        newMating.setEventDate(LocalDate.now().minusDays(2).toString());
        when(livestock.findAll()).thenReturn(List.of(dam));
        when(records.findAll()).thenReturn(List.of(confirmation, newMating));

        mockMvc.perform(get("/api/livestock/breeding-due").session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0]").doesNotExist());
    }
}