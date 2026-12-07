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

import java.util.Date;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(WeightRecordController.class)
class WeightRecordControllerTests {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private WeightRecordRepository weightRecordRepository;

    @MockitoBean
    private LivestockRepository livestockRepository;

    @MockitoBean
    private AuthSupport auth;

    @MockitoBean
    private MongoTemplate mongoTemplate;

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
    void listReturnsWeightHistoryInChronologicalOrder() throws Exception {
        MockHttpSession session = sessionAs("owner@example.com");
        when(livestockRepository.findById("a1")).thenReturn(Optional.of(ownedAnimal("owner@example.com")));
        WeightRecord later = new WeightRecord();
        later.setId("w2");
        later.setWeight(500d);
        later.setUnit("kg");
        later.setWeightKg(500d);
        later.setMeasuredAt("2026-08-10");
        WeightRecord earlier = new WeightRecord();
        earlier.setId("w1");
        earlier.setWeight(450d);
        earlier.setUnit("kg");
        earlier.setWeightKg(450d);
        earlier.setMeasuredAt("2026-02-10");
        when(weightRecordRepository.findByLivestockIdAndDeletedFalseOrderByMeasuredAtAsc("a1"))
                .thenReturn(List.of(later, earlier));

        mockMvc.perform(get("/api/livestock/a1/weights").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id", is("w1")))
                .andExpect(jsonPath("$[1].id", is("w2")));
    }

    @Test
    void createConvertsPoundsToKilogramsAndUpdatesCurrentAnimalWeight() throws Exception {
        MockHttpSession session = sessionAs("owner@example.com");
        Livestock animal = ownedAnimal("owner@example.com");
        when(livestockRepository.findById("a1")).thenReturn(Optional.of(animal));
        when(weightRecordRepository.save(any(WeightRecord.class))).thenAnswer(invocation -> invocation.getArgument(0));
        WeightRecord latest = new WeightRecord();
        latest.setWeightKg(113.3980925d);
        when(weightRecordRepository.findByLivestockIdAndDeletedFalseOrderByMeasuredAtAsc("a1"))
                .thenReturn(List.of(latest));

        String body = "{\"weight\":250,\"unit\":\"lb\",\"measured_at\":\"2026-10-01\",\"source\":\"Scale\",\"notes\":\"After feeding\"}";
        mockMvc.perform(post("/api/livestock/a1/weights").session(session)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("success")))
                .andExpect(jsonPath("$.record.unit", is("lb")))
                .andExpect(jsonPath("$.record.measured_at", is("2026-10-01")));

        ArgumentCaptor<WeightRecord> captor = ArgumentCaptor.forClass(WeightRecord.class);
        verify(weightRecordRepository).save(captor.capture());
        org.assertj.core.api.Assertions.assertThat(captor.getValue().getWeightKg())
                .isCloseTo(113.3980925d, org.assertj.core.data.Offset.offset(0.000001d));
        verify(livestockRepository).save(animal);
        org.assertj.core.api.Assertions.assertThat(animal.getWeight())
                .isCloseTo(113.3980925d, org.assertj.core.data.Offset.offset(0.000001d));
    }

    @Test
    void createRejectsNegativeWeight() throws Exception {
        MockHttpSession session = sessionAs("owner@example.com");
        when(livestockRepository.findById("a1")).thenReturn(Optional.of(ownedAnimal("owner@example.com")));
        String body = "{\"weight\":-10,\"unit\":\"kg\",\"measured_at\":\"2026-10-01\"}";

        mockMvc.perform(post("/api/livestock/a1/weights").session(session)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error", is("Weight must be greater than 0 and no more than 2,500 kg (or the equivalent in lb)")));
    }

    @Test
    void createRejectsFutureMeasurementDate() throws Exception {
        MockHttpSession session = sessionAs("owner@example.com");
        when(livestockRepository.findById("a1")).thenReturn(Optional.of(ownedAnimal("owner@example.com")));
        String future = java.time.LocalDate.now().plusDays(1).toString();
        String body = "{\"weight\":500,\"unit\":\"kg\",\"measured_at\":\"" + future + "\"}";

        mockMvc.perform(post("/api/livestock/a1/weights").session(session)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error", is("Measurement date cannot be in the future")));
    }

    @Test
    void updatePreservesAuditHistory() throws Exception {
        MockHttpSession session = sessionAs("owner@example.com");
        Livestock animal = ownedAnimal("owner@example.com");
        when(livestockRepository.findById("a1")).thenReturn(Optional.of(animal));
        WeightRecord existing = new WeightRecord();
        existing.setId("w1");
        existing.setLivestockId("a1");
        existing.setWeight(400d);
        existing.setUnit("kg");
        existing.setWeightKg(400d);
        existing.setMeasuredAt("2026-05-01");
        when(weightRecordRepository.findByIdAndLivestockId("w1", "a1")).thenReturn(Optional.of(existing));
        when(weightRecordRepository.save(any(WeightRecord.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(weightRecordRepository.findByLivestockIdAndDeletedFalseOrderByMeasuredAtAsc("a1"))
                .thenReturn(List.of(existing));

        String body = "{\"weight\":420,\"unit\":\"kg\",\"measured_at\":\"2026-05-02\",\"notes\":\"Corrected reading\"}";
        mockMvc.perform(put("/api/livestock/a1/weights/w1").session(session)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("success")));

        org.assertj.core.api.Assertions.assertThat(existing.getChangeHistory()).hasSize(1);
        org.assertj.core.api.Assertions.assertThat(existing.getChangeHistory().get(0).get("previous_weight"))
                .isEqualTo(400d);
        org.assertj.core.api.Assertions.assertThat(existing.getUpdatedByEmail()).isEqualTo("owner@example.com");
    }

    @Test
    void deleteSoftDeletesMeasurementAndKeepsAuditHistory() throws Exception {
        MockHttpSession session = sessionAs("owner@example.com");
        Livestock animal = ownedAnimal("owner@example.com");
        when(livestockRepository.findById("a1")).thenReturn(Optional.of(animal));
        WeightRecord existing = new WeightRecord();
        existing.setId("w1");
        existing.setLivestockId("a1");
        existing.setWeight(400d);
        existing.setUnit("kg");
        existing.setWeightKg(400d);
        existing.setMeasuredAt("2026-05-01");
        when(weightRecordRepository.findByIdAndLivestockId("w1", "a1")).thenReturn(Optional.of(existing));
        when(weightRecordRepository.save(any(WeightRecord.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(weightRecordRepository.findByLivestockIdAndDeletedFalseOrderByMeasuredAtAsc("a1"))
                .thenReturn(List.of());

        mockMvc.perform(delete("/api/livestock/a1/weights/w1").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("success")));

        ArgumentCaptor<WeightRecord> captor = ArgumentCaptor.forClass(WeightRecord.class);
        verify(weightRecordRepository).save(captor.capture());
        org.assertj.core.api.Assertions.assertThat(captor.getValue().getDeleted()).isTrue();
        org.assertj.core.api.Assertions.assertThat(captor.getValue().getDeletedAt()).isNotNull();
        org.assertj.core.api.Assertions.assertThat(captor.getValue().getChangeHistory()).hasSize(1);
        org.assertj.core.api.Assertions.assertThat(animal.getWeight()).isNull();
    }

    @Test
    void otherUsersCannotAccessWeightHistory() throws Exception {
        MockHttpSession session = sessionAs("intruder@example.com");
        when(livestockRepository.findById("a1")).thenReturn(Optional.of(ownedAnimal("owner@example.com")));

        mockMvc.perform(get("/api/livestock/a1/weights").session(session))
                .andExpect(status().isForbidden());
    }
}
