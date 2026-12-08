package com.livestock;

import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

@WebMvcTest(FarmInventoryItemController.class)
class FarmInventoryItemControllerTests {
    @Autowired MockMvc mvc;
    @MockitoBean FarmInventoryItemRepository items;
    @MockitoBean InventoryMovementRepository movements;
    @MockitoBean InventoryMovementSupport movementSupport;
    @MockitoBean MedicationStockRepository medications;
    @MockitoBean LivestockRepository livestock;
    @MockitoBean AuthSupport auth;

    private MockHttpSession session(String email, String role) {
        MockHttpSession session = new MockHttpSession();
        when(auth.requireEmail(session)).thenReturn(email);
        when(auth.currentUserRole(session)).thenReturn(role);
        return session;
    }

    private FarmInventoryItem item(String id, String owner) {
        FarmInventoryItem item = new FarmInventoryItem();
        item.setId(id);
        item.setOwnerEmail(owner);
        item.setItemType("FEED");
        item.setName("Lucerne");
        item.setUnit("kg");
        item.setReorderLevel(new BigDecimal("5.000"));
        item.setExpiryDate("2027-03-01");
        item.setActive(true);
        return item;
    }

    @Test
    void createsFeedItemAndRecordsOpeningBalance() throws Exception {
        MockHttpSession session = session("farm@example.com", "USER");
        when(items.save(any(FarmInventoryItem.class))).thenAnswer(call -> {
            FarmInventoryItem saved = call.getArgument(0);
            saved.setId("feed-1");
            return saved;
        });
        when(movementSupport.recordFarmItemMovement(any(FarmInventoryItem.class), any(), any(), any(),
                any(), any(), any(), any(), any())).thenReturn(new InventoryMovement());
        when(movementSupport.farmItemBalance("feed-1")).thenReturn(new BigDecimal("25.000"));

        mvc.perform(post("/api/inventory/items").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"item_type\":\"FEED\",\"name\":\"Lucerne\",\"unit\":\"kg\","
                                + "\"opening_quantity\":25,\"reorder_level\":5,\"supplier\":\"FarmCo\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id", is("feed-1")))
                .andExpect(jsonPath("$.current_quantity", is(25.000)))
                .andExpect(jsonPath("$.item_type", is("FEED")));
    }

    @Test
    void receiptMovementStoresCampReferenceAndReturnsDerivedBalance() throws Exception {
        MockHttpSession session = session("farm@example.com", "USER");
        FarmInventoryItem item = item("feed-1", "farm@example.com");
        when(items.findById("feed-1")).thenReturn(Optional.of(item));
        when(items.save(any(FarmInventoryItem.class))).thenAnswer(call -> call.getArgument(0));
        InventoryMovement movement = new InventoryMovement();
        movement.setId("movement-1");
        movement.setMovementType("RECEIPT");
        movement.setQuantityDelta(new BigDecimal("12.500"));
        movement.setMovementDate("2026-12-01");
        movement.setCampReference("North Camp");
        when(movementSupport.recordFarmItemMovement(any(FarmInventoryItem.class), any(), any(), any(),
                any(), any(), any(), any(), any())).thenReturn(movement);
        when(movementSupport.farmItemBalance("feed-1")).thenReturn(new BigDecimal("37.500"));

        mvc.perform(post("/api/inventory/items/feed-1/movements").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"movement_type\":\"RECEIPT\",\"quantity\":12.5,"
                                + "\"movement_date\":\"2026-12-01\",\"camp_reference\":\"North Camp\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.current_quantity", is(37.5)))
                .andExpect(jsonPath("$.movement.camp_reference", is("North Camp")));
    }

    @Test
    void blocksUsageThatWouldCreateNegativeStock() throws Exception {
        MockHttpSession session = session("farm@example.com", "USER");
        when(items.findById("feed-1")).thenReturn(Optional.of(item("feed-1", "farm@example.com")));
        when(movementSupport.recordFarmItemMovement(any(FarmInventoryItem.class), any(), any(), any(),
                any(), any(), any(), any(), any()))
                .thenThrow(new ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT, "Insufficient stock"));

        mvc.perform(post("/api/inventory/items/feed-1/movements").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"movement_type\":\"USAGE\",\"quantity\":10}"))
                .andExpect(status().isConflict());
    }

    @Test
    void blocksCrossFarmAnimalUsageAndBuyerAccess() throws Exception {
        MockHttpSession session = session("farm@example.com", "USER");
        when(items.findById("feed-1")).thenReturn(Optional.of(item("feed-1", "farm@example.com")));
        Livestock animal = new Livestock();
        animal.setId("animal-2");
        animal.setCreatedByEmail("other@example.com");
        when(livestock.findById("animal-2")).thenReturn(Optional.of(animal));

        mvc.perform(post("/api/inventory/items/feed-1/movements").session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"movement_type\":\"USAGE\",\"quantity\":1,\"livestock_id\":\"animal-2\"}"))
                .andExpect(status().isForbidden());

        MockHttpSession buyer = session("buyer@example.com", "BUYER");
        mvc.perform(get("/api/inventory/items").session(buyer))
                .andExpect(status().isForbidden());
    }

    @Test
    void listsLowStockAndExpiryStatus() throws Exception {
        MockHttpSession session = session("farm@example.com", "USER");
        when(items.findByOwnerEmailIgnoreCaseAndActiveTrue("farm@example.com"))
                .thenReturn(List.of(item("feed-1", "farm@example.com")));
        when(movementSupport.farmItemBalance("feed-1")).thenReturn(BigDecimal.ONE);
        when(medications.findByOwnerEmailIgnoreCaseAndActiveTrue("farm@example.com")).thenReturn(List.of());

        mvc.perform(get("/api/inventory/items").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].current_quantity", is(1.000)))
                .andExpect(jsonPath("$[0].is_low_stock", is(true)));
    }
}
