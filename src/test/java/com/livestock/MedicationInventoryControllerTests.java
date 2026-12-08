package com.livestock;

import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(MedicationInventoryController.class)
class MedicationInventoryControllerTests {
    @Autowired MockMvc mvc;
    @MockitoBean MedicationProductRepository repository;
    @MockitoBean MedicationTreatmentRepository treatments;
    @MockitoBean AuthSupport auth;

    private MockHttpSession userSession() {
        MockHttpSession session = new MockHttpSession();
        when(auth.requireEmail(session)).thenReturn("owner@example.com");
        when(auth.currentUserRole(session)).thenReturn("USER");
        return session;
    }

    @Test
    void listReturnsOnlyProductsOwnedByCurrentUser() throws Exception {
        MockHttpSession session = userSession();
        MedicationProduct product = new MedicationProduct();
        product.setId("med-1");
        product.setOwnerEmail("owner@example.com");
        product.setProductName("Dewormer");
        product.setQuantity(new BigDecimal("2.000"));
        product.setUnit("ml");
        product.setLowStockThreshold(new BigDecimal("3.000"));
        when(repository.findByOwnerEmailIgnoreCaseOrderByProductNameAsc("owner@example.com"))
                .thenReturn(List.of(product));

        mvc.perform(get("/api/medications/").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].product_name", is("Dewormer")))
                .andExpect(jsonPath("$[0].low_stock", is(true)));
    }

    @Test
    void listFlagsExpiredAndExpiringSoonProducts() throws Exception {
        MockHttpSession session = userSession();
        MedicationProduct expired = new MedicationProduct();
        expired.setId("med-expired");
        expired.setOwnerEmail("owner@example.com");
        expired.setProductName("A expired");
        expired.setQuantity(new BigDecimal("1.000"));
        expired.setUnit("ml");
        expired.setExpiryDate(java.time.LocalDate.now().minusDays(1).toString());
        MedicationProduct expiring = new MedicationProduct();
        expiring.setId("med-soon");
        expiring.setOwnerEmail("owner@example.com");
        expiring.setProductName("B soon");
        expiring.setQuantity(new BigDecimal("5.000"));
        expiring.setUnit("ml");
        expiring.setExpiryDate(java.time.LocalDate.now().plusDays(10).toString());
        when(repository.findByOwnerEmailIgnoreCaseOrderByProductNameAsc("owner@example.com"))
                .thenReturn(List.of(expired, expiring));

        mvc.perform(get("/api/medications/").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].expired", is(true)))
                .andExpect(jsonPath("$[1].expiring_soon", is(true)));
    }

    @Test
    void buyerCannotReadMedicationInventory() throws Exception {
        MockHttpSession session = new MockHttpSession();
        when(auth.requireEmail(session)).thenReturn("buyer@example.com");
        when(auth.currentUserRole(session)).thenReturn("BUYER");

        mvc.perform(get("/api/medications/").session(session))
                .andExpect(status().isForbidden());
    }

    @Test
    void createRejectsNegativeStock() throws Exception {
        MockHttpSession session = userSession();
        mvc.perform(post("/api/medications/").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"product_name\":\"Dewormer\",\"quantity\":-1,\"unit\":\"ml\",\"low_stock_threshold\":0}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void createRejectsStockPrecisionBeyondThreeDecimalPlaces() throws Exception {
        MockHttpSession session = userSession();
        mvc.perform(post("/api/medications/").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"product_name\":\"Dewormer\",\"quantity\":1.2345,\"unit\":\"ml\",\"low_stock_threshold\":0}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void createAssignsInventoryToSignedInOwner() throws Exception {
        MockHttpSession session = userSession();
        when(repository.save(any(MedicationProduct.class))).thenAnswer(invocation -> {
            MedicationProduct product = invocation.getArgument(0);
            product.setId("med-1");
            return product;
        });

        mvc.perform(post("/api/medications/").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"product_name\":\"Dewormer\",\"quantity\":12.5,\"unit\":\"ml\",\"low_stock_threshold\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.owner_email", is("owner@example.com")))
                .andExpect(jsonPath("$.product_name", is("Dewormer")));

        verify(repository).save(any(MedicationProduct.class));
    }
}
