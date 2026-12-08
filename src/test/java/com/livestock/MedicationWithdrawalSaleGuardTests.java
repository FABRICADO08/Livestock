package com.livestock;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.web.server.ResponseStatusException;

class MedicationWithdrawalSaleGuardTests {
    @Test
    void buyerCannotRequestAnimalDuringActiveWithdrawalPeriod() {
        PurchaseRequestRepository purchases = mock(PurchaseRequestRepository.class);
        LivestockRepository livestock = mock(LivestockRepository.class);
        UserRepository users = mock(UserRepository.class);
        AuthSupport auth = mock(AuthSupport.class);
        EmailSupport email = mock(EmailSupport.class);
        NotificationSupport notifications = mock(NotificationSupport.class);
        RateLimitSupport rateLimits = mock(RateLimitSupport.class);
        MedicationTreatmentRepository treatments = mock(MedicationTreatmentRepository.class);
        PurchaseController controller = new PurchaseController(
                purchases, livestock, users, auth, email, notifications, rateLimits, treatments);

        MockHttpSession session = new MockHttpSession();
        when(auth.requireEmail(session)).thenReturn("buyer@example.com");
        when(auth.currentUserRole(session)).thenReturn("BUYER");
        Livestock animal = new Livestock();
        animal.setId("animal-1");
        animal.setSpecies("Cattle");
        animal.setCreatedByEmail("seller@example.com");
        when(livestock.findById("animal-1")).thenReturn(Optional.of(animal));

        MedicationTreatment treatment = new MedicationTreatment();
        treatment.setMeatReleaseDate(LocalDate.now().plusDays(5).toString());
        treatment.setMilkReleaseDate(LocalDate.now().toString());
        when(treatments.findByLivestockId("animal-1")).thenReturn(List.of(treatment));

        PurchaseController.CreateRequest request = new PurchaseController.CreateRequest();
        request.livestockId = "animal-1";

        assertThatThrownBy(() -> controller.create(request, session))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("withdrawal period");
    }
}
