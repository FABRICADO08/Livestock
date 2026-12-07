package com.livestock.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.livestock.BreedingRecord;
import com.livestock.BreedingRecordRepository;
import com.livestock.HealthRecord;
import com.livestock.HealthRecordRepository;
import com.livestock.Livestock;
import com.livestock.LivestockRepository;
import com.livestock.Notification;
import com.livestock.NotificationRepository;
import com.livestock.PurchaseRequest;
import com.livestock.PurchaseRequestRepository;
import com.livestock.User;
import com.livestock.UserRepository;
import com.livestock.WeightRecord;
import com.livestock.WeightRecordRepository;
import com.livestock.persistence.entity.AnimalPhotoEntity;
import com.livestock.persistence.repository.AnimalPhotoJpaRepository;
import java.util.Date;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
class NeonPostgresPersistenceIntegrationTests {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine")
            .withDatabaseName("livestock")
            .withUsername("livestock")
            .withPassword("livestock-test-password");

    @DynamicPropertySource
    static void configurePostgres(DynamicPropertyRegistry registry) {
        registry.add("NEON_JDBC_URL", POSTGRES::getJdbcUrl);
        registry.add("NEON_DATABASE_USERNAME", POSTGRES::getUsername);
        registry.add("NEON_DATABASE_PASSWORD", POSTGRES::getPassword);
        registry.add("NEON_FLYWAY_ENABLED", () -> "true");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("management.endpoint.health.show-details", () -> "always");
    }

    @Autowired MockMvc mockMvc;
    @Autowired UserRepository users;
    @Autowired LivestockRepository livestock;
    @Autowired HealthRecordRepository healthRecords;
    @Autowired WeightRecordRepository weightRecords;
    @Autowired PurchaseRequestRepository purchases;
    @Autowired NotificationRepository notifications;
    @Autowired BreedingRecordRepository breedingRecords;
    @Autowired AnimalPhotoJpaRepository photos;

    @Test
    void flywayAndJpaRepositoriesPersistEveryAggregateAndJsonbPayload() throws Exception {
        User user = new User();
        user.setEmail("Farmer@example.com");
        user.setName("Farmer");
        users.saveAndFlush(user);

        Livestock animal = new Livestock();
        animal.setSpecies("Cattle");
        animal.setBreed("Angus");
        animal.setGender("Female");
        animal.setDateOfBirth("2023-04-01");
        animal.setCreatedByEmail(user.getEmail());
        animal.setIdTag("EAR-NEON-001");
        animal.setRfidTag("RFID-NEON-001");
        animal.setOwnershipHistory(List.of(Map.of("from_owner", "initial", "reason", "registered")));
        animal.setPhotoUrls(List.of("/api/livestock/photos/photo-neon-1"));
        livestock.saveAndFlush(animal);

        HealthRecord health = new HealthRecord();
        health.setLivestockId(animal.getId());
        health.setType(HealthRecord.TYPE_VACCINATION);
        health.setRecordDate("2026-12-01");
        health.setCreatedByEmail(user.getEmail());
        healthRecords.saveAndFlush(health);

        WeightRecord weight = new WeightRecord();
        weight.setLivestockId(animal.getId());
        weight.setWeight(420d);
        weight.setWeightKg(420d);
        weight.setMeasuredAt("2026-12-02");
        weight.setChangeHistory(List.of(Map.of("action", "created", "weight", 420d)));
        weightRecords.saveAndFlush(weight);

        PurchaseRequest purchase = new PurchaseRequest();
        purchase.setLivestockId(animal.getId());
        purchase.setBuyerEmail("buyer@example.com");
        purchase.setSellerEmail(user.getEmail());
        purchase.setStatus(PurchaseRequest.STATUS_PENDING);
        purchase.setCreatedAt(new Date());
        purchases.saveAndFlush(purchase);

        Notification notification = new Notification();
        notification.setRecipientEmail(user.getEmail());
        notification.setType(Notification.TYPE_VACCINATION_DUE);
        notification.setTitle("Vaccination due");
        notification.setLink("/livestock/" + animal.getId());
        notifications.saveAndFlush(notification);

        BreedingRecord breeding = new BreedingRecord();
        breeding.setLivestockId(animal.getId());
        breeding.setEventType(BreedingRecord.HEAT);
        breeding.setEventDate("2026-12-03");
        breeding.setOffspringIds(List.of("offspring-1"));
        breedingRecords.saveAndFlush(breeding);

        AnimalPhotoEntity photo = new AnimalPhotoEntity();
        photo.setLivestockId(animal.getId());
        photo.setContentType("image/jpeg");
        photo.setFileName("animal.jpg");
        photo.setImageData(new byte[] {1, 2, 3, 4});
        photo.setCreatedAt(new Date());
        photos.saveAndFlush(photo);

        assertThat(users.findByEmailIgnoreCase("farmer@EXAMPLE.com")).isPresent();
        Livestock persistedAnimal = livestock.findById(animal.getId()).orElseThrow();
        assertThat(persistedAnimal.getOwnershipHistory()).hasSize(1);
        assertThat(persistedAnimal.getPhotoUrls()).contains("/api/livestock/photos/photo-neon-1");
        assertThat(healthRecords.findByLivestockId(animal.getId())).hasSize(1);
        assertThat(weightRecords.findByLivestockIdAndDeletedFalseOrderByMeasuredAtAsc(animal.getId())).hasSize(1);
        assertThat(purchases.findByBuyerEmailIgnoreCase("BUYER@example.com")).hasSize(1);
        assertThat(notifications.existsByRecipientEmailIgnoreCaseAndTypeAndReadFalseAndLink(
                user.getEmail(), Notification.TYPE_VACCINATION_DUE, notification.getLink())).isTrue();
        assertThat(breedingRecords.findByLivestockId(animal.getId())).hasSize(1);
        assertThat(photos.findByIdAndLivestockId(photo.getId(), animal.getId())).isPresent();

        MockHttpSession session = new MockHttpSession();
        session.setAttribute("userEmail", user.getEmail());
        session.setAttribute("userRole", user.getRole());
        mockMvc.perform(get("/api/livestock/").param("status", "ALL").session(session))
                .andExpect(status().isOk());
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void livestockApiRejectsRequestsWithoutAnAuthenticatedSession() throws Exception {
        mockMvc.perform(get("/api/livestock/").param("status", "ALL"))
                .andExpect(status().isUnauthorized());
    }
}
