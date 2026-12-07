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
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.gridfs.GridFsTemplate;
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
    private NotificationSupport notifications;

    @MockitoBean
    private MongoTemplate mongoTemplate;

    @MockitoBean
    private GridFsTemplate gridFsTemplate;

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
                .andExpect(status().isOk())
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
        when(livestockRepository.findById("abc123")).thenReturn(Optional.of(existing));

        mockMvc.perform(get("/api/livestock/abc123").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id", is("abc123")))
                .andExpect(jsonPath("$.species", is("Cattle")))
                .andExpect(jsonPath("$.breed", is("Angus")));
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
                .andExpect(status().isOk())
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
        existing.setStatus("SOLD");
        when(livestockRepository.findById("abc123")).thenReturn(Optional.of(existing));

        mockMvc.perform(get("/api/livestock/abc123").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("SOLD")));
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
    void createPersistsExpandedProfileAndInitialOwnershipHistory() throws Exception {
        MockHttpSession session = sessionAs("user@example.com");
        when(livestockRepository.save(any(Livestock.class))).thenAnswer(invocation -> {
            Livestock saved = invocation.getArgument(0);
            saved.setId("profile123");
            return saved;
        });

        String body = "{"
                + "\"species\":\"Cattle\","
                + "\"gender\":\"Female\","
                + "\"date_of_birth\":\"2022-02-01\","
                + "\"rfid_tag\":\"rfid-001\","
                + "\"colour\":\"Red and white\","
                + "\"markings\":\"White forehead\","
                + "\"dam_id\":null,"
                + "\"sire_id\":null"
                + "}";

        mockMvc.perform(post("/api/livestock/")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id", is("profile123")));

        ArgumentCaptor<Livestock> captor = ArgumentCaptor.forClass(Livestock.class);
        verify(livestockRepository).save(captor.capture());
        Livestock saved = captor.getValue();
        org.assertj.core.api.Assertions.assertThat(saved.getRfidTag()).isEqualTo("rfid-001");
        org.assertj.core.api.Assertions.assertThat(saved.getColour()).isEqualTo("Red and white");
        org.assertj.core.api.Assertions.assertThat(saved.getMarkings()).isEqualTo("White forehead");
        org.assertj.core.api.Assertions.assertThat(saved.getOwnershipHistory()).hasSize(1);
        org.assertj.core.api.Assertions.assertThat(saved.getOwnershipHistory().get(0).get("owner_email"))
                .isEqualTo("user@example.com");
    }

    @Test
    void createRejectsDuplicateRfidTagIgnoringCase() throws Exception {
        MockHttpSession session = sessionAs("user@example.com");
        Livestock existing = new Livestock();
        existing.setId("existing123");
        existing.setRfidTag("RFID-001");
        when(livestockRepository.findAll()).thenReturn(java.util.List.of(existing));

        String body = "{\"species\":\"Cattle\",\"date_of_birth\":\"2022-02-01\","
                + "\"rfid_tag\":\"rfid-001\"}";

        mockMvc.perform(post("/api/livestock/")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error", is("An animal with RFID tag 'rfid-001' already exists.")));
    }

    @Test
    void createRejectsInvalidProfileFieldLength() throws Exception {
        MockHttpSession session = sessionAs("user@example.com");
        String body = "{\"species\":\"Cattle\",\"date_of_birth\":\"2022-02-01\","
                + "\"colour\":\"" + "x".repeat(81) + "\"}";

        mockMvc.perform(post("/api/livestock/")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error", is("Colour must be 80 characters or fewer.")));
    }


    @Test
    void ownerCanArchiveAndRestoreAnimal() throws Exception {
        MockHttpSession session = sessionAs("user@example.com");
        Livestock existing = new Livestock();
        existing.setId("abc123");
        existing.setCreatedByEmail("user@example.com");
        when(livestockRepository.findById("abc123")).thenReturn(Optional.of(existing));
        when(livestockRepository.save(any(Livestock.class))).thenAnswer(invocation -> invocation.getArgument(0));

        mockMvc.perform(put("/api/livestock/abc123/archive").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message", is("Animal archived successfully")));
        org.assertj.core.api.Assertions.assertThat(existing.isArchived()).isTrue();
        org.assertj.core.api.Assertions.assertThat(existing.getArchivedAt()).isNotNull();

        mockMvc.perform(put("/api/livestock/abc123/restore").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message", is("Animal restored successfully")));
        org.assertj.core.api.Assertions.assertThat(existing.isArchived()).isFalse();
        org.assertj.core.api.Assertions.assertThat(existing.getRestoredAt()).isNotNull();
    }

    @Test
    void anotherUserCannotArchiveAnimal() throws Exception {
        MockHttpSession session = sessionAs("other@example.com");
        Livestock existing = new Livestock();
        existing.setId("abc123");
        existing.setCreatedByEmail("owner@example.com");
        when(livestockRepository.findById("abc123")).thenReturn(Optional.of(existing));

        mockMvc.perform(put("/api/livestock/abc123/archive").session(session))
                .andExpect(status().isForbidden());
    }


    @Test
    void getByIdReturnsLinkedOffspringIds() throws Exception {
        MockHttpSession session = sessionAs("user@example.com");
        Livestock animal = new Livestock();
        animal.setId("abc123");
        Livestock offspring = new Livestock();
        offspring.setId("child123");
        offspring.setDamId("abc123");
        when(livestockRepository.findById("abc123")).thenReturn(Optional.of(animal));
        when(livestockRepository.findAll()).thenReturn(java.util.List.of(animal, offspring));

        mockMvc.perform(get("/api/livestock/abc123").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.offspring_ids[0]", is("child123")));
    }

    @Test
    void createRejectsParentOfDifferentSpecies() throws Exception {
        MockHttpSession session = sessionAs("user@example.com");
        String damId = "507f1f77bcf86cd799439011";
        Livestock dam = new Livestock();
        dam.setId(damId);
        dam.setSpecies("Sheep");
        dam.setGender("Female");
        when(livestockRepository.findById(damId)).thenReturn(Optional.of(dam));

        String body = "{"
                + "\"species\":\"Cattle\","
                + "\"gender\":\"Female\","
                + "\"date_of_birth\":\"2022-02-01\","
                + "\"dam_id\":\"" + damId + "\""
                + "}";

        mockMvc.perform(post("/api/livestock/")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error", is("Dam and offspring must be the same species.")));
    }


    @Test
    void buyerCannotFetchUnlistedAnimalDirectly() throws Exception {
        MockHttpSession session = new MockHttpSession();
        when(auth.requireEmail(session)).thenReturn("buyer@example.com");
        when(auth.currentUserRole(session)).thenReturn("BUYER");
        Livestock animal = new Livestock();
        animal.setId("private123");
        animal.setForSale(false);
        when(livestockRepository.findById("private123")).thenReturn(Optional.of(animal));

        mockMvc.perform(get("/api/livestock/private123").session(session))
                .andExpect(status().isNotFound());
    }

    @Test
    void buyerCanFetchActiveMarketplaceAnimal() throws Exception {
        MockHttpSession session = new MockHttpSession();
        when(auth.requireEmail(session)).thenReturn("buyer@example.com");
        when(auth.currentUserRole(session)).thenReturn("BUYER");
        Livestock animal = new Livestock();
        animal.setId("market123");
        animal.setForSale(true);
        animal.setDamId("private-parent");
        when(livestockRepository.findById("market123")).thenReturn(Optional.of(animal));

        mockMvc.perform(get("/api/livestock/market123").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id", is("market123")))
                .andExpect(jsonPath("$.dam_id").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.ownership_history").isEmpty());
    }


    @Test
    void marketplaceListingDoesNotExposePrivateFamilyOrOwnershipHistory() throws Exception {
        MockHttpSession session = new MockHttpSession();
        when(auth.requireEmail(session)).thenReturn("buyer@example.com");
        when(auth.currentUserRole(session)).thenReturn("BUYER");
        Livestock animal = new Livestock();
        animal.setId("market123");
        animal.setForSale(true);
        animal.setDamId("private-parent");
        animal.setSireId("private-sire");
        when(mongoTemplate.find(any(org.springframework.data.mongodb.core.query.Query.class), org.mockito.ArgumentMatchers.eq(Livestock.class)))
                .thenReturn(java.util.List.of(animal));
        when(purchaseRepository.findByLivestockIdAndStatus("market123", PurchaseRequest.STATUS_PENDING))
                .thenReturn(java.util.List.of());

        mockMvc.perform(get("/api/livestock/marketplace").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].dam_id").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$[0].sire_id").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$[0].ownership_history").isEmpty());
    }

}
