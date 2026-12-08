package com.livestock;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(PurchaseController.class)
class PurchaseWithdrawalTests {
    @Autowired private MockMvc mockMvc;
    @MockitoBean private PurchaseRequestRepository purchaseRepository;
    @MockitoBean private LivestockRepository livestockRepository;
    @MockitoBean private HealthRecordRepository healthRecordRepository;
    @MockitoBean private UserRepository userRepository;
    @MockitoBean private AuthSupport auth;
    @MockitoBean private EmailSupport email;
    @MockitoBean private NotificationSupport notifications;
    @MockitoBean private RateLimitSupport rateLimits;

    private HealthRecord activeMeatWithdrawal() {
        HealthRecord record = new HealthRecord();
        record.setId("health-1");
        record.setLivestockId("animal-1");
        record.setMedicationId("med-1");
        record.setMeatWithdrawalDays(7);
        record.setMeatReleaseDate(LocalDate.now().plusDays(4).toString());
        return record;
    }

    private Livestock animal() {
        Livestock animal = new Livestock();
        animal.setId("animal-1");
        animal.setStatus("ACTIVE");
        animal.setForSale(true);
        animal.setCreatedByEmail("seller@example.com");
        return animal;
    }

    @Test
    void buyerCannotRequestAnimalDuringMeatWithdrawal() throws Exception {
        MockHttpSession session = new MockHttpSession();
        when(auth.requireEmail(session)).thenReturn("buyer@example.com");
        when(auth.currentUserRole(session)).thenReturn("BUYER");
        when(livestockRepository.findById("animal-1")).thenReturn(Optional.of(animal()));
        when(healthRecordRepository.findByLivestockId("animal-1")).thenReturn(List.of(activeMeatWithdrawal()));

        mockMvc.perform(post("/api/purchases").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\\"livestock_id\\":\\"animal-1\\",\\"price\\":12000}"))
                .andExpect(status().isConflict());
        verify(purchaseRepository, never()).save(any(PurchaseRequest.class));
    }

    @Test
    void sellerCannotApproveSaleDuringMeatWithdrawal() throws Exception {
        MockHttpSession session = new MockHttpSession();
        when(auth.requireEmail(session)).thenReturn("seller@example.com");
        when(auth.currentUserRole(session)).thenReturn("USER");
        PurchaseRequest request = new PurchaseRequest();
        request.setId("request-1");
        request.setLivestockId("animal-1");
        request.setSellerEmail("seller@example.com");
        request.setStatus(PurchaseRequest.STATUS_PENDING);
        when(purchaseRepository.findById("request-1")).thenReturn(Optional.of(request));
        when(livestockRepository.findById("animal-1")).thenReturn(Optional.of(animal()));
        when(healthRecordRepository.findByLivestockId("animal-1")).thenReturn(List.of(activeMeatWithdrawal()));

        mockMvc.perform(put("/api/purchases/request-1/approve").session(session))
                .andExpect(status().isConflict());
        verify(livestockRepository, never()).save(any(Livestock.class));
    }
}
