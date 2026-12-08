package com.livestock.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.livestock.BreedingRecord;
import com.livestock.HealthRecord;
import com.livestock.HealthRecordAudit;
import com.livestock.MedicationStock;
import com.livestock.Livestock;
import com.livestock.Notification;
import com.livestock.PurchaseRequest;
import com.livestock.User;
import com.livestock.WeightRecord;
import com.livestock.persistence.entity.AnimalPhotoEntity;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.lang.reflect.Method;
import java.util.List;
import org.junit.jupiter.api.Test;

class JpaEntityMappingTests {
    private static final List<Class<?>> ENTITIES = List.of(
            User.class, Livestock.class, HealthRecord.class, WeightRecord.class,
            PurchaseRequest.class, Notification.class, BreedingRecord.class, AnimalPhotoEntity.class,
            HealthRecordAudit.class, MedicationStock.class);

    @Test
    void everyPostgresTableHasAnExplicitJpaEntityMapping() {
        for (Class<?> entity : ENTITIES) {
            assertNotNull(entity.getAnnotation(Entity.class), entity.getSimpleName());
            assertNotNull(entity.getAnnotation(Table.class), entity.getSimpleName());
            assertTrue(!entity.getAnnotation(Table.class).name().isBlank(), entity.getSimpleName());
        }
    }

    @Test
    void entityTableNamesMatchTheFlywaySchema() {
        assertEquals("users", User.class.getAnnotation(Table.class).name());
        assertEquals("livestock", Livestock.class.getAnnotation(Table.class).name());
        assertEquals("health_records", HealthRecord.class.getAnnotation(Table.class).name());
        assertEquals("weight_records", WeightRecord.class.getAnnotation(Table.class).name());
        assertEquals("purchase_requests", PurchaseRequest.class.getAnnotation(Table.class).name());
        assertEquals("notifications", Notification.class.getAnnotation(Table.class).name());
        assertEquals("breeding_records", BreedingRecord.class.getAnnotation(Table.class).name());
        assertEquals("animal_photos", AnimalPhotoEntity.class.getAnnotation(Table.class).name());
        assertEquals("health_record_audit", HealthRecordAudit.class.getAnnotation(Table.class).name());
        assertEquals("medication_stock", MedicationStock.class.getAnnotation(Table.class).name());
    }

    @Test
    void newEntitiesGenerateStringIdsButPreserveImportedIds() throws Exception {
        for (Class<?> entityType : ENTITIES) {
            Object generated = entityType.getDeclaredConstructor().newInstance();
            Method callback = entityType.getDeclaredMethod("assignIdWhenMissing");
            callback.setAccessible(true);
            callback.invoke(generated);
            Method getId = entityType.getMethod("getId");
            String generatedId = (String) getId.invoke(generated);
            assertNotNull(generatedId);
            assertTrue(!generatedId.isBlank());

            Object imported = entityType.getDeclaredConstructor().newInstance();
            entityType.getMethod("setId", String.class).invoke(imported, "64b64c0f1a2b3c4d5e6f7890");
            callback.invoke(imported);
            assertEquals("64b64c0f1a2b3c4d5e6f7890", getId.invoke(imported));
        }
    }

    @Test
    void idCallbackIsMarkedAsJpaPrePersist() throws Exception {
        for (Class<?> entityType : ENTITIES) {
            Method callback = entityType.getDeclaredMethod("assignIdWhenMissing");
            assertNotNull(callback.getAnnotation(PrePersist.class), entityType.getSimpleName());
        }
    }

    @Test
    void auditTimestampsUsePostgresTimezoneAwareJdbcTypes() {
        for (Class<?> entityType : ENTITIES) {
            for (var field : entityType.getDeclaredFields()) {
                if (field.getType() == java.util.Date.class) {
                    Convert converter = field.getAnnotation(Convert.class);
                    assertNotNull(converter, entityType.getSimpleName() + "." + field.getName());
                    assertEquals(com.livestock.persistence.converter.UtcDateTimeConverter.class, converter.converter());
                }
            }
        }
    }
}
