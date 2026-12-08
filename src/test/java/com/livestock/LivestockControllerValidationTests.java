package com.livestock;

import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Optional;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(LivestockController.class)
class LivestockControllerValidationTests {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private LivestockRepository livestockRepository;

    @MockitoBean
    private UserRepository userRepository;

    @MockitoBean
    private PurchaseRequestRepository purchaseRepository;

    @MockitoBean
    private HealthRecordRepository healthRecordRepository;

    @MockitoBean
    private MedicationTreatmentRepository medicationTreatmentRepository;

    @MockitoBean
    private NotificationSupport notifications;

    @MockitoBean
    private AnimalPhotoStorage photoStorage;

    @MockitoBean
    private AuthSupport auth;

    private MockHttpSession sessionAs(String email) {
        MockHttpSession session = new MockHttpSession();
        when(auth.requireEmail(session)).thenReturn(email);
        when(auth.currentUserRole(session)).thenReturn("USER");
        return session;
    }

    @Test
    void createAcceptsSnakeCaseDateOfBirth() throws Exception {
        MockHttpSession session = sessionAs("user@example.com");
        when(livestockRepository.save(any(Livestock.class))).thenAnswer(invocation -> {
            Livestock saved = invocation.getArgument(0);
            saved.setId("abc123");
            return saved;
        });

        String body = "{"
                + "\"species\":\"Cattle\","
                + "\"breed\":\"Angus\","
                + "\"weight\":250.5,"
                + "\"health_status\":\"Healthy\","
                + "\"gender\":\"Female\","
                + "\"classification\":\"Cow\","
                + "\"date_of_birth\":\"2020-01-15\""
                + "}";

        mockMvc.perform(post("/api/livestock/")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status", is("success")))
                .andExpect(jsonPath("$.message", is("Record saved successfully")))
                .andExpect(jsonPath("$.id", is("abc123")));

        ArgumentCaptor<Livestock> captor = ArgumentCaptor.forClass(Livestock.class);
        verify(livestockRepository).save(captor.capture());
        Livestock saved = captor.getValue();
        org.assertj.core.api.Assertions.assertThat(saved.getDateOfBirth()).isEqualTo("2020-01-15");
        org.assertj.core.api.Assertions.assertThat(saved.getHealthStatus()).isEqualTo("Healthy");
        org.assertj.core.api.Assertions.assertThat(saved.getAge()).isNotNull();
    }

    @Test
    void createRejectsFutureDateOfBirth() throws Exception {
        MockHttpSession session = sessionAs("user@example.com");

        String body = "{\"species\":\"Cattle\",\"date_of_birth\":\"2999-01-01\"}";

        mockMvc.perform(post("/api/livestock/")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error",
                        is("Date of birth is required in YYYY-MM-DD format and cannot be in the future")));
    }

    @Test
    void updateAcceptsSnakeCaseDateOfBirth() throws Exception {
        MockHttpSession session = sessionAs("user@example.com");

        Livestock existing = new Livestock();
        existing.setId("abc123");
        existing.setCreatedByEmail("user@example.com");
        when(livestockRepository.findById("abc123")).thenReturn(Optional.of(existing));
        when(livestockRepository.save(any(Livestock.class))).thenAnswer(invocation -> invocation.getArgument(0));

        String body = "{\"species\":\"Sheep\",\"breed\":\"Merino\",\"date_of_birth\":\"2019-06-01\"}";

        mockMvc.perform(put("/api/livestock/abc123")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("success")))
                .andExpect(jsonPath("$.message", is("Record updated successfully")));

        ArgumentCaptor<Livestock> captor = ArgumentCaptor.forClass(Livestock.class);
        verify(livestockRepository).save(captor.capture());
        Livestock saved = captor.getValue();
        org.assertj.core.api.Assertions.assertThat(saved.getDateOfBirth()).isEqualTo("2019-06-01");
        org.assertj.core.api.Assertions.assertThat(saved.getAge()).isNotNull();
    }

    @Test
    void updateCannotListAnimalDuringMedicationWithdrawal() throws Exception {
        MockHttpSession session = sessionAs("user@example.com");
        Livestock existing = new Livestock();
        existing.setId("abc123");
        existing.setCreatedByEmail("user@example.com");
        existing.setForSale(false);
        existing.setStatus("ACTIVE");
        when(livestockRepository.findById("abc123")).thenReturn(Optional.of(existing));
        MedicationTreatment treatment = new MedicationTreatment();
        treatment.setMeatReleaseDate(LocalDate.now().plusDays(4).toString());
        treatment.setMilkReleaseDate(LocalDate.now().toString());
        when(medicationTreatmentRepository.findByLivestockId("abc123")).thenReturn(List.of(treatment));

        mockMvc.perform(put("/api/livestock/abc123")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date_of_birth\":\"2020-01-01\",\"for_sale\":true}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.containsString("withdrawal period")));
    }

    @Test
    void createRejectsDuplicateIdTag() throws Exception {
        MockHttpSession session = sessionAs("user@example.com");

        Livestock existing = new Livestock();
        existing.setId("other1");
        existing.setIdTag("APP-321");
        when(livestockRepository.findAll()).thenReturn(java.util.List.of(existing));

        String body = "{\"species\":\"Cattle\",\"date_of_birth\":\"2025-05-06\",\"id_tag\":\"app-321\"}";

        mockMvc.perform(post("/api/livestock/")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error",
                        is("An animal with ID tag 'app-321' already exists. ID tags must be unique.")));
    }

    @Test
    void updateAllowsSameIdTagOnSameRecord() throws Exception {
        MockHttpSession session = sessionAs("user@example.com");

        Livestock existing = new Livestock();
        existing.setId("abc123");
        existing.setIdTag("APP-321");
        existing.setCreatedByEmail("user@example.com");
        when(livestockRepository.findById("abc123")).thenReturn(Optional.of(existing));
        when(livestockRepository.findAll()).thenReturn(java.util.List.of(existing));
        when(livestockRepository.save(any(Livestock.class))).thenAnswer(invocation -> invocation.getArgument(0));

        String body = "{\"species\":\"Cattle\",\"date_of_birth\":\"2025-05-06\",\"id_tag\":\"APP-321\"}";

        mockMvc.perform(put("/api/livestock/abc123")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("success")));
    }

    @Test
    void getByIdReturnsRecord() throws Exception {
        MockHttpSession session = sessionAs("user@example.com");

        Livestock existing = new Livestock();
        existing.setId("abc123");
        existing.setSpecies("Cattle");
        existing.setBreed("Angus");
        existing.setCreatedByEmail("user@example.com");
        when(livestockRepository.findById("abc123")).thenReturn(Optional.of(existing));

        mockMvc.perform(get("/api/livestock/abc123").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id", is("abc123")))
                .andExpect(jsonPath("$.species", is("Cattle")))
                .andExpect(jsonPath("$.breed", is("Angus")));
    }


    @Test
    void createPersistsExpandedHerdProfileAndInitialOwnershipHistory() throws Exception {
        MockHttpSession session = sessionAs("user@example.com");
        Livestock dam = new Livestock();
        dam.setId("dam-1");
        dam.setSpecies("Cattle");
        dam.setGender("Female");
        when(livestockRepository.findById("dam-1")).thenReturn(Optional.of(dam));
        when(livestockRepository.save(any(Livestock.class))).thenAnswer(invocation -> {
            Livestock saved = invocation.getArgument(0);
            saved.setId("calf-1");
            return saved;
        });

        String body = "{"
                + "\"species\":\"Cattle\","
                + "\"breed\":\"Bonsmara\","
                + "\"gender\":\"Male\","
                + "\"date_of_birth\":\"2025-01-10\","
                + "\"color_markings\":\"Red with white face\","
                + "\"dam_id\":\"dam-1\""
                + "}";

        mockMvc.perform(post("/api/livestock/").session(session)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status", is("success")));

        ArgumentCaptor<Livestock> captor = ArgumentCaptor.forClass(Livestock.class);
        verify(livestockRepository).save(captor.capture());
        Livestock saved = captor.getValue();
        org.assertj.core.api.Assertions.assertThat(saved.getColorMarkings()).isEqualTo("Red with white face");
        org.assertj.core.api.Assertions.assertThat(saved.getDamId()).isEqualTo("dam-1");
        org.assertj.core.api.Assertions.assertThat(saved.getOwnershipHistory()).hasSize(1);
        org.assertj.core.api.Assertions.assertThat(saved.getOwnershipHistory().get(0))
                .containsEntry("to_owner", "user@example.com");
    }

    @Test
    void createRejectsDamWithWrongGender() throws Exception {
        MockHttpSession session = sessionAs("user@example.com");
        Livestock bull = new Livestock();
        bull.setId("bull-1");
        bull.setSpecies("Cattle");
        bull.setGender("Male");
        when(livestockRepository.findById("bull-1")).thenReturn(Optional.of(bull));

        String body = "{\"species\":\"Cattle\",\"date_of_birth\":\"2025-01-10\",\"dam_id\":\"bull-1\"}";

        mockMvc.perform(post("/api/livestock/").session(session)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error", is("The selected dam must be female")));
    }

    @Test
    void getByIdReturnsExpandedRelationshipsAndOwnershipHistory() throws Exception {
        MockHttpSession session = sessionAs("user@example.com");
        Livestock existing = new Livestock();
        existing.setId("calf-1");
        existing.setSpecies("Cattle");
        existing.setCreatedByEmail("user@example.com");
        existing.setColorMarkings("Black");
        existing.setDamId("dam-1");
        existing.setSireId("sire-1");
        existing.setOwnershipHistory(java.util.List.of(java.util.Map.of(
                "from_owner", "previous@example.com",
                "to_owner", "user@example.com")));
        when(livestockRepository.findById("calf-1")).thenReturn(Optional.of(existing));
        when(livestockRepository.findAll()).thenReturn(java.util.List.of(existing));

        mockMvc.perform(get("/api/livestock/calf-1").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.color_markings", is("Black")))
                .andExpect(jsonPath("$.dam_id", is("dam-1")))
                .andExpect(jsonPath("$.sire_id", is("sire-1")))
                .andExpect(jsonPath("$.ownership_history[0].to_owner", is("user@example.com")));
    }


    @Test
    void getByIdAllowsAnotherFarmUsersAnimal() throws Exception {
        MockHttpSession session = sessionAs("user@example.com");
        Livestock privateAnimal = new Livestock();
        privateAnimal.setId("private-1");
        privateAnimal.setSpecies("Cattle");
        privateAnimal.setCreatedByEmail("another@example.com");
        privateAnimal.setForSale(false);
        when(livestockRepository.findById("private-1")).thenReturn(Optional.of(privateAnimal));

        mockMvc.perform(get("/api/livestock/private-1").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id", is("private-1")));
    }

    @Test
    void getByIdAllowsAnotherUsersActiveMarketplaceListing() throws Exception {
        MockHttpSession session = sessionAs("buyer@example.com");
        when(auth.currentUserRole(session)).thenReturn("BUYER");
        Livestock listing = new Livestock();
        listing.setId("listing-1");
        listing.setSpecies("Cattle");
        listing.setCreatedByEmail("seller@example.com");
        listing.setForSale(true);
        listing.setStatus("ACTIVE");
        when(livestockRepository.findById("listing-1")).thenReturn(Optional.of(listing));
        when(livestockRepository.findAll()).thenReturn(java.util.List.of(listing));

        mockMvc.perform(get("/api/livestock/listing-1").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id", is("listing-1")))
                .andExpect(jsonPath("$.created_by_email").doesNotExist())
                .andExpect(jsonPath("$.ownership_history").doesNotExist())
                .andExpect(jsonPath("$.notes").doesNotExist());
    }


    @Test
    void buyerCannotReadAnotherUsersPrivateAnimal() throws Exception {
        MockHttpSession session = sessionAs("buyer@example.com");
        when(auth.currentUserRole(session)).thenReturn("BUYER");
        Livestock privateAnimal = new Livestock();
        privateAnimal.setId("private-2");
        privateAnimal.setSpecies("Cattle");
        privateAnimal.setCreatedByEmail("seller@example.com");
        privateAnimal.setForSale(false);
        privateAnimal.setStatus("ARCHIVED");
        when(livestockRepository.findById("private-2")).thenReturn(Optional.of(privateAnimal));

        mockMvc.perform(get("/api/livestock/private-2").session(session))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error", is("Buyers can access active marketplace listings only")));
    }

    @Test
    void getByIdReturnsNotFoundForUnknownId() throws Exception {
        MockHttpSession session = sessionAs("user@example.com");
        when(livestockRepository.findById("missing")).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/livestock/missing").session(session))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error", is("Record not found")));
    }

    @Test
    void buyerCannotCreateLivestock() throws Exception {
        MockHttpSession session = new MockHttpSession();
        when(auth.requireEmail(session)).thenReturn("buyer@example.com");
        when(auth.currentUserRole(session)).thenReturn("BUYER");

        String body = "{\"species\":\"Cattle\",\"date_of_birth\":\"2025-05-06\"}";

        mockMvc.perform(post("/api/livestock/")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error", is("Buyers cannot manage livestock records")));
    }

    @Test
    void createByAdminRequiresSellerAssignment() throws Exception {
        MockHttpSession session = new MockHttpSession();
        when(auth.requireEmail(session)).thenReturn("admin@example.com");
        when(auth.currentUserRole(session)).thenReturn("ADMIN");

        String body = "{\"species\":\"Cattle\",\"date_of_birth\":\"2020-01-15\"}";

        mockMvc.perform(post("/api/livestock/")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error",
                        is("Admins must assign the animal to a seller (owner_email is required)")));
    }

    @Test
    void createByAdminAssignsAnimalToSeller() throws Exception {
        MockHttpSession session = new MockHttpSession();
        when(auth.requireEmail(session)).thenReturn("admin@example.com");
        when(auth.currentUserRole(session)).thenReturn("ADMIN");

        User seller = new User();
        seller.setId("u1");
        seller.setEmail("seller@example.com");
        seller.setName("Sam Seller");
        seller.setRole("USER");
        when(userRepository.findAll()).thenReturn(java.util.List.of(seller));
        when(auth.normalizeRole("USER")).thenReturn("USER");
        when(livestockRepository.save(any(Livestock.class))).thenAnswer(invocation -> {
            Livestock saved = invocation.getArgument(0);
            saved.setId("abc123");
            return saved;
        });

        String body = "{"
                + "\"species\":\"Cattle\","
                + "\"breed\":\"Angus\","
                + "\"date_of_birth\":\"2020-01-15\","
                + "\"owner_email\":\"seller@example.com\""
                + "}";

        mockMvc.perform(post("/api/livestock/")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status", is("success")));

        ArgumentCaptor<Livestock> captor = ArgumentCaptor.forClass(Livestock.class);
        verify(livestockRepository).save(captor.capture());
        Livestock saved = captor.getValue();
        org.assertj.core.api.Assertions.assertThat(saved.getCreatedByEmail()).isEqualTo("seller@example.com");
        org.assertj.core.api.Assertions.assertThat(saved.getCreatedBy()).isEqualTo("Sam Seller");
        org.assertj.core.api.Assertions.assertThat(saved.getStatus()).isEqualTo("ACTIVE");
    }

    @Test
    void getByIdIncludesStatusInResponse() throws Exception {
        MockHttpSession session = sessionAs("user@example.com");

        Livestock existing = new Livestock();
        existing.setId("abc123");
        existing.setSpecies("Cattle");
        existing.setCreatedByEmail("user@example.com");
        existing.setStatus("SOLD");
        when(livestockRepository.findById("abc123")).thenReturn(Optional.of(existing));

        mockMvc.perform(get("/api/livestock/abc123").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("SOLD")));
    }


    @Test
    void updateCanArchiveAnimalWithoutDeletingItsRecord() throws Exception {
        MockHttpSession session = sessionAs("user@example.com");
        Livestock existing = new Livestock();
        existing.setId("abc123");
        existing.setCreatedByEmail("user@example.com");
        existing.setStatus("ACTIVE");
        when(livestockRepository.findById("abc123")).thenReturn(Optional.of(existing));
        when(livestockRepository.save(any(Livestock.class))).thenAnswer(invocation -> invocation.getArgument(0));

        String body = "{\"species\":\"Cattle\",\"date_of_birth\":\"2020-01-15\",\"status\":\"ARCHIVED\"}";

        mockMvc.perform(put("/api/livestock/abc123").session(session)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("success")));

        ArgumentCaptor<Livestock> captor = ArgumentCaptor.forClass(Livestock.class);
        verify(livestockRepository).save(captor.capture());
        org.assertj.core.api.Assertions.assertThat(captor.getValue().getStatus()).isEqualTo("ARCHIVED");
    }

    @Test
    void updatePersistsStatusChange() throws Exception {
        MockHttpSession session = sessionAs("user@example.com");

        Livestock existing = new Livestock();
        existing.setId("abc123");
        existing.setCreatedByEmail("user@example.com");
        existing.setStatus("ACTIVE");
        when(livestockRepository.findById("abc123")).thenReturn(Optional.of(existing));
        when(livestockRepository.save(any(Livestock.class))).thenAnswer(invocation -> invocation.getArgument(0));

        String body = "{\"species\":\"Cattle\",\"date_of_birth\":\"2020-01-15\",\"status\":\"SOLD\"}";

        mockMvc.perform(put("/api/livestock/abc123")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("success")));

        ArgumentCaptor<Livestock> captor = ArgumentCaptor.forClass(Livestock.class);
        verify(livestockRepository).save(captor.capture());
        org.assertj.core.api.Assertions.assertThat(captor.getValue().getStatus()).isEqualTo("SOLD");
    }

    @Test
    void createPersistsRfidTagAndRejectsDuplicateCaseInsensitively() throws Exception {
        MockHttpSession session = sessionAs("user@example.com");
        Livestock existing = new Livestock();
        existing.setId("existing-1");
        existing.setRfidTag("RFID-001");
        when(livestockRepository.findAll()).thenReturn(java.util.List.of(existing));
        String duplicateBody = "{\"species\":\"Cattle\",\"date_of_birth\":\"2025-01-10\",\"id_tag\":\"EAR-NEW\",\"rfid_tag\":\"rfid-001\"}";
        mockMvc.perform(post("/api/livestock/").session(session)
                        .contentType(MediaType.APPLICATION_JSON).content(duplicateBody))
                .andExpect(status().isConflict());

        when(livestockRepository.findAll()).thenReturn(java.util.List.of());
        when(livestockRepository.save(any(Livestock.class))).thenAnswer(invocation -> {
            Livestock saved = invocation.getArgument(0);
            saved.setId("new-1");
            return saved;
        });
        String validBody = "{\"species\":\"Cattle\",\"date_of_birth\":\"2025-01-10\",\"id_tag\":\"EAR-NEW\",\"rfid_tag\":\"RFID-002\"}";
        mockMvc.perform(post("/api/livestock/").session(session)
                        .contentType(MediaType.APPLICATION_JSON).content(validBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code", is(201)));
        ArgumentCaptor<Livestock> captor = ArgumentCaptor.forClass(Livestock.class);
        verify(livestockRepository).save(captor.capture());
        org.assertj.core.api.Assertions.assertThat(captor.getValue().getRfidTag()).isEqualTo("RFID-002");
        org.assertj.core.api.Assertions.assertThat(captor.getValue().getRfidTagNormalized()).isEqualTo("RFID-002");
    }


    @Test
    void livestockListUsesRepositoryForStatusAllQuery() throws Exception {
        MockHttpSession session = sessionAs("owner@example.com");
        when(livestockRepository.findAll()).thenReturn(java.util.List.of());

        mockMvc.perform(get("/api/livestock/?status=ALL").session(session))
                .andExpect(status().isOk());

        verify(livestockRepository).findAll();
    }


    @Test
    void updatePreservesRfidWhenOlderClientOmitsTheField() throws Exception {
        MockHttpSession session = sessionAs("user@example.com");
        Livestock existing = new Livestock();
        existing.setId("animal-1");
        existing.setCreatedByEmail("user@example.com");
        existing.setRfidTag("RFID-KEEP");
        when(livestockRepository.findById("animal-1")).thenReturn(Optional.of(existing));
        when(livestockRepository.save(any(Livestock.class))).thenAnswer(invocation -> invocation.getArgument(0));

        String body = "{\"species\":\"Cattle\",\"date_of_birth\":\"2020-01-15\"}";
        mockMvc.perform(put("/api/livestock/animal-1").session(session)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());

        ArgumentCaptor<Livestock> captor = ArgumentCaptor.forClass(Livestock.class);
        verify(livestockRepository).save(captor.capture());
        org.assertj.core.api.Assertions.assertThat(captor.getValue().getRfidTag()).isEqualTo("RFID-KEEP");
    }
}
