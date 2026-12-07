package com.livestock;

import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(BreedingRecordController.class)
class BreedingRecordControllerTests {
    @Autowired private MockMvc mockMvc;
    @MockitoBean private BreedingRecordRepository records;
    @MockitoBean private LivestockRepository livestock;
    @MockitoBean private AuthSupport auth;

    private MockHttpSession session(String email, String role) {
        MockHttpSession session = new MockHttpSession();
        when(auth.requireEmail(session)).thenReturn(email);
        when(auth.currentUserRole(session)).thenReturn(role);
        return session;
    }

    private Livestock animal(String id, String email, String gender) {
        Livestock animal = new Livestock();
        animal.setId(id);
        animal.setSpecies("Cattle");
        animal.setGender(gender);
        animal.setCreatedByEmail(email);
        return animal;
    }

    @Test
    void createsHeatObservationForOwnedDam() throws Exception {
        MockHttpSession session = session("farmer@example.com", "USER");
        when(livestock.findById("dam-1")).thenReturn(Optional.of(animal("dam-1", "farmer@example.com", "Female")));
        when(records.findByLivestockId("dam-1")).thenReturn(List.of());
        when(records.save(any(BreedingRecord.class))).thenAnswer(invocation -> invocation.getArgument(0));

        mockMvc.perform(post("/api/livestock/dam-1/breeding-records").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"event_type\":\"heat\",\"event_date\":\"" + LocalDate.now().minusDays(2) + "\",\"notes\":\"Observed standing heat\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.record.event_type", is("HEAT")))
                .andExpect(jsonPath("$.record.livestock_id", is("dam-1")));
    }

    @Test
    void rejectsPregnancyConfirmationWithoutMating() throws Exception {
        MockHttpSession session = session("farmer@example.com", "USER");
        when(livestock.findById("dam-1")).thenReturn(Optional.of(animal("dam-1", "farmer@example.com", "Female")));
        when(records.findByLivestockId("dam-1")).thenReturn(List.of());

        mockMvc.perform(post("/api/livestock/dam-1/breeding-records").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"event_type\":\"PREGNANCY_CONFIRMATION\",\"event_date\":\"" + LocalDate.now().minusDays(1)
                                + "\",\"expected_birth_date\":\"" + LocalDate.now().plusDays(270) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error", is("Record a mating event before confirming or completing a pregnancy")));
    }

    @Test
    void deniesAccessToAnotherFarmersDam() throws Exception {
        MockHttpSession session = session("intruder@example.com", "USER");
        when(livestock.findById("dam-1")).thenReturn(Optional.of(animal("dam-1", "owner@example.com", "Female")));

        mockMvc.perform(get("/api/livestock/dam-1/breeding-records").session(session))
                .andExpect(status().isForbidden());
    }

    @Test
    void rejectsBuyerAccess() throws Exception {
        MockHttpSession session = session("buyer@example.com", "BUYER");
        mockMvc.perform(get("/api/livestock/dam-1/breeding-records").session(session))
                .andExpect(status().isForbidden());
    }

    @Test
    void birthLinksOffspringToDamAndSire() throws Exception {
        MockHttpSession session = session("farmer@example.com", "USER");
        Livestock dam = animal("dam-1", "farmer@example.com", "Female");
        Livestock sire = animal("sire-1", "farmer@example.com", "Male");
        Livestock calf = animal("calf-1", "farmer@example.com", "Female");
        calf.setDateOfBirth(LocalDate.now().minusDays(1).toString());
        BreedingRecord mating = new BreedingRecord();
        mating.setEventType(BreedingRecord.MATING);
        mating.setEventDate(LocalDate.now().minusDays(30).toString());
        BreedingRecord confirmation = new BreedingRecord();
        confirmation.setEventType(BreedingRecord.PREGNANCY_CONFIRMATION);
        confirmation.setEventDate(LocalDate.now().minusDays(20).toString());
        when(livestock.findById("dam-1")).thenReturn(Optional.of(dam));
        when(livestock.findById("sire-1")).thenReturn(Optional.of(sire));
        when(livestock.findById("calf-1")).thenReturn(Optional.of(calf));
        when(records.findByLivestockId("dam-1")).thenReturn(List.of(mating, confirmation));
        when(records.save(any(BreedingRecord.class))).thenAnswer(invocation -> invocation.getArgument(0));

        mockMvc.perform(post("/api/livestock/dam-1/breeding-records").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"event_type\":\"BIRTH\",\"event_date\":\"" + calf.getDateOfBirth()
                                + "\",\"sire_id\":\"sire-1\",\"offspring_ids\":[\"calf-1\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.record.offspring_ids[0]", is("calf-1")));

        org.assertj.core.api.Assertions.assertThat(calf.getDamId()).isEqualTo("dam-1");
        org.assertj.core.api.Assertions.assertThat(calf.getSireId()).isEqualTo("sire-1");
        verify(livestock).save(calf);
    }

    @Test
    void rejectsFutureEventDate() throws Exception {
        MockHttpSession session = session("farmer@example.com", "USER");
        when(livestock.findById("dam-1")).thenReturn(Optional.of(animal("dam-1", "farmer@example.com", "Female")));

        mockMvc.perform(post("/api/livestock/dam-1/breeding-records").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"event_type\":\"HEAT\",\"event_date\":\"" + LocalDate.now().plusDays(1) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error", is("Event date cannot be in the future")));
    }

    @Test
    void matingRequiresSireDetails() throws Exception {
        MockHttpSession session = session("farmer@example.com", "USER");
        when(livestock.findById("dam-1")).thenReturn(Optional.of(animal("dam-1", "farmer@example.com", "Female")));
        when(records.findByLivestockId("dam-1")).thenReturn(List.of());

        mockMvc.perform(post("/api/livestock/dam-1/breeding-records").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"event_type\":\"MATING\",\"event_date\":\"" + LocalDate.now().minusDays(1) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error", is("Select a sire animal when recording a mating event")));
    }

    @Test
    void rejectsMatingBeforeSireWasBorn() throws Exception {
        MockHttpSession session = session("farmer@example.com", "USER");
        when(livestock.findById("dam-1")).thenReturn(Optional.of(animal("dam-1", "farmer@example.com", "Female")));
        Livestock sire = animal("sire-1", "farmer@example.com", "Male");
        sire.setDateOfBirth(LocalDate.now().minusDays(1).toString());
        when(livestock.findById("sire-1")).thenReturn(Optional.of(sire));
        when(records.findByLivestockId("dam-1")).thenReturn(List.of());

        mockMvc.perform(post("/api/livestock/dam-1/breeding-records").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"event_type\":\"MATING\",\"event_date\":\"" + LocalDate.now().minusDays(2) + "\",\"sire_id\":\"sire-1\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error", is("The selected sire must be born before the recorded event")));
    }

    @Test
    void requiresNewPregnancyConfirmationAfterANewMatingCycle() throws Exception {
        MockHttpSession session = session("farmer@example.com", "USER");
        when(livestock.findById("dam-1")).thenReturn(Optional.of(animal("dam-1", "farmer@example.com", "Female")));
        when(livestock.findById("sire-2")).thenReturn(Optional.of(animal("sire-2", "farmer@example.com", "Male")));
        BreedingRecord oldMating = new BreedingRecord();
        oldMating.setEventType(BreedingRecord.MATING);
        oldMating.setEventDate(LocalDate.now().minusDays(30).toString());
        oldMating.setSireId("sire-1");
        BreedingRecord confirmation = new BreedingRecord();
        confirmation.setEventType(BreedingRecord.PREGNANCY_CONFIRMATION);
        confirmation.setEventDate(LocalDate.now().minusDays(20).toString());
        confirmation.setSireId("sire-1");
        BreedingRecord newMating = new BreedingRecord();
        newMating.setEventType(BreedingRecord.MATING);
        newMating.setEventDate(LocalDate.now().minusDays(5).toString());
        newMating.setSireId("sire-2");
        when(records.findByLivestockId("dam-1")).thenReturn(List.of(oldMating, confirmation, newMating));

        mockMvc.perform(post("/api/livestock/dam-1/breeding-records").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"event_type\":\"BIRTH\",\"event_date\":\"" + LocalDate.now().minusDays(1)
                                + "\",\"sire_id\":\"sire-2\",\"offspring_ids\":[\"calf-1\"]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error", is("Record pregnancy confirmation after the latest mating event before recording its outcome or birth")));
    }

    @Test
    void pregnancyConfirmationRequiresExpectedBirthDate() throws Exception {
        MockHttpSession session = session("farmer@example.com", "USER");
        when(livestock.findById("dam-1")).thenReturn(Optional.of(animal("dam-1", "farmer@example.com", "Female")));
        when(livestock.findById("sire-1")).thenReturn(Optional.of(animal("sire-1", "farmer@example.com", "Male")));
        BreedingRecord mating = new BreedingRecord();
        mating.setEventType(BreedingRecord.MATING);
        mating.setEventDate(LocalDate.now().minusDays(20).toString());
        mating.setSireId("sire-1");
        when(records.findByLivestockId("dam-1")).thenReturn(List.of(mating));

        mockMvc.perform(post("/api/livestock/dam-1/breeding-records").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"event_type\":\"PREGNANCY_CONFIRMATION\",\"event_date\":\"" + LocalDate.now().minusDays(5) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error", is("Expected birth date is required for pregnancy confirmation")));
    }
}
