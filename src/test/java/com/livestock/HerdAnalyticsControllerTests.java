package com.livestock;

import static org.hamcrest.Matchers.is;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.HttpSession;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(HerdAnalyticsController.class)
class HerdAnalyticsControllerTests {
    @Autowired MockMvc mvc;
    @MockitoBean LivestockRepository livestock;
    @MockitoBean HealthRecordRepository health;
    @MockitoBean BreedingRecordRepository breeding;
    @MockitoBean WeightRecordRepository weights;
    @MockitoBean AuthSupport auth;

    private MockHttpSession session(String email, String role) {
        MockHttpSession session = new MockHttpSession();
        when(auth.requireEmail(session)).thenReturn(email);
        when(auth.currentUserRole(session)).thenReturn(role);
        return session;
    }

    private Livestock animal(String id, String owner, String species, String sex) {
        Livestock animal = new Livestock();
        animal.setId(id);
        animal.setCreatedByEmail(owner);
        animal.setCreatedBy(owner);
        animal.setSpecies(species);
        animal.setGender(sex);
        animal.setStatus("ACTIVE");
        animal.setCreatedAt(Date.from(Instant.parse("2026-11-10T10:00:00Z")));
        animal.setUpdatedAt(Date.from(Instant.parse("2026-11-10T10:00:00Z")));
        return animal;
    }

    @Test
    void userAnalyticsAreRestrictedToTheirOwnFarmAndMeasurements() throws Exception {
        MockHttpSession session = session("owner@example.com", "USER");
        Livestock own = animal("a1", "owner@example.com", "Cattle", "Female");
        own.setWeight(999.0); // Current weight must not be used as a growth measurement.
        Livestock other = animal("a2", "other@example.com", "Sheep", "Male");
        when(livestock.findAll()).thenReturn(List.of(own, other));

        WeightRecord measurement = new WeightRecord();
        measurement.setLivestockId("a1");
        measurement.setMeasuredAt("2026-11-15");
        measurement.setWeightKg(300.0);
        WeightRecord outsideRange = new WeightRecord();
        outsideRange.setLivestockId("a1");
        outsideRange.setMeasuredAt("2026-10-15");
        outsideRange.setWeightKg(280.0);
        when(weights.findByLivestockIdAndDeletedFalseOrderByMeasuredAtAsc("a1"))
                .thenReturn(List.of(outsideRange, measurement));
        HealthRecord otherHealth = new HealthRecord();
        otherHealth.setId("other-health");
        otherHealth.setLivestockId("a2");
        otherHealth.setType("Vaccination");
        otherHealth.setNextDueDate("2026-11-20");
        when(health.findAll()).thenReturn(List.of(otherHealth));
        BreedingRecord otherPregnancy = new BreedingRecord();
        otherPregnancy.setLivestockId("a2");
        otherPregnancy.setEventType(BreedingRecord.PREGNANCY_CONFIRMATION);
        otherPregnancy.setEventDate("2026-11-15");
        otherPregnancy.setExpectedBirthDate("2026-12-20");
        when(breeding.findAll()).thenReturn(List.of(otherPregnancy));

        mvc.perform(get("/api/livestock/analytics")
                        .param("from", "2026-11-01").param("to", "2026-12-31")
                        .session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.herd.total", is(1)))
                .andExpect(jsonPath("$.herd.by_species.CATTLE", is(1)))
                .andExpect(jsonPath("$.herd.by_sex.FEMALE", is(1)))
                .andExpect(jsonPath("$.health.overdue_count", is(0)))
                .andExpect(jsonPath("$.breeding.confirmed_pregnancies", is(0)))
                .andExpect(jsonPath("$.growth.measurement_count", is(1)))
                .andExpect(jsonPath("$.growth.trend[0].average_weight_kg", is(300.0)));

        mvc.perform(get("/api/livestock/analytics")
                        .param("farm_owner", "other@example.com")
                        .session(session))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCanFilterByFarmAndAnalyticsIncludeHealthPregnancyAndExpectedBirths() throws Exception {
        MockHttpSession session = session("admin@example.com", "ADMIN");
        Livestock animal = animal("a1", "farm@example.com", "Cattle", "Female");
        when(livestock.findAll()).thenReturn(List.of(animal));

        HealthRecord due = new HealthRecord();
        due.setId("h1");
        due.setLivestockId("a1");
        due.setType("Vaccination");
        due.setRecordDate("2026-10-01");
        due.setNextDueDate("2026-12-01");
        HealthRecord upcoming = new HealthRecord();
        upcoming.setId("h2");
        upcoming.setLivestockId("a1");
        upcoming.setType("Treatment");
        upcoming.setRecordDate("2026-12-01");
        upcoming.setNextDueDate("2026-12-15");
        when(health.findAll()).thenReturn(List.of(due, upcoming));

        BreedingRecord confirmation = new BreedingRecord();
        confirmation.setLivestockId("a1");
        confirmation.setEventType(BreedingRecord.PREGNANCY_CONFIRMATION);
        confirmation.setEventDate("2026-11-15");
        confirmation.setExpectedBirthDate("2026-12-20");
        when(breeding.findAll()).thenReturn(List.of(confirmation));
        when(weights.findByLivestockIdAndDeletedFalseOrderByMeasuredAtAsc("a1")).thenReturn(List.of());

        mvc.perform(get("/api/livestock/analytics")
                        .param("from", "2026-11-01").param("to", "2026-12-31")
                        .param("farm_owner", "farm@example.com")
                        .session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.herd.total", is(1)))
                .andExpect(jsonPath("$.herd.by_status.ACTIVE", is(1)))
                .andExpect(jsonPath("$.herd.recent_changes_count", is(1)))
                .andExpect(jsonPath("$.health.overdue_count", is(1)))
                .andExpect(jsonPath("$.health.upcoming_count", is(1)))
                .andExpect(jsonPath("$.breeding.confirmed_pregnancies", is(1)))
                .andExpect(jsonPath("$.breeding.expected_births[0].livestock_id", is("a1")))
                .andExpect(jsonPath("$.growth.measurement_count", is(0)));
    }

    @Test
    void buyersCannotAccessAnalytics() throws Exception {
        MockHttpSession session = session("buyer@example.com", "BUYER");
        mvc.perform(get("/api/livestock/analytics").session(session))
                .andExpect(status().isForbidden());
    }

    @Test
    void rejectsInvalidOrReversedDateRanges() throws Exception {
        MockHttpSession session = session("owner@example.com", "USER");
        mvc.perform(get("/api/livestock/analytics").param("from", "bad-date").session(session))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/livestock/analytics")
                        .param("from", "2026-12-31").param("to", "2026-12-01")
                        .session(session))
                .andExpect(status().isBadRequest());
    }
}
