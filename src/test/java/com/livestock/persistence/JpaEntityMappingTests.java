package com.livestock.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.livestock.persistence.entity.AnimalPhotoEntity;
import com.livestock.persistence.entity.BreedingRecordEntity;
import com.livestock.persistence.entity.HealthRecordEntity;
import com.livestock.persistence.entity.LivestockEntity;
import com.livestock.persistence.entity.NotificationEntity;
import com.livestock.persistence.entity.PurchaseRequestEntity;
import com.livestock.persistence.entity.UserEntity;
import com.livestock.persistence.entity.WeightRecordEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.lang.reflect.Method;
import java.util.List;
import org.junit.jupiter.api.Test;

class JpaEntityMappingTests {
    private static final List<Class<?>> ENTITIES = List.of(
            UserEntity.class, LivestockEntity.class, HealthRecordEntity.class,
            WeightRecordEntity.class, PurchaseRequestEntity.class,
            NotificationEntity.class, BreedingRecordEntity.class, AnimalPhotoEntity.class);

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
        assertEquals("users", UserEntity.class.getAnnotation(Table.class).name());
        assertEquals("livestock", LivestockEntity.class.getAnnotation(Table.class).name());
        assertEquals("health_records", HealthRecordEntity.class.getAnnotation(Table.class).name());
        assertEquals("weight_records", WeightRecordEntity.class.getAnnotation(Table.class).name());
        assertEquals("purchase_requests", PurchaseRequestEntity.class.getAnnotation(Table.class).name());
        assertEquals("notifications", NotificationEntity.class.getAnnotation(Table.class).name());
        assertEquals("breeding_records", BreedingRecordEntity.class.getAnnotation(Table.class).name());
        assertEquals("animal_photos", AnimalPhotoEntity.class.getAnnotation(Table.class).name());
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
    void auditTimestampsUsePostgresTimezoneAwareJdbcTypes() throws Exception {
        for (Class<?> entityType : ENTITIES) {
            for (var field : entityType.getDeclaredFields()) {
                if (field.getType() == java.util.Date.class) {
                    JdbcTypeCode jdbcType = field.getAnnotation(JdbcTypeCode.class);
                    assertNotNull(jdbcType, entityType.getSimpleName() + "." + field.getName());
                    assertEquals(SqlTypes.TIMESTAMP_WITH_TIMEZONE, jdbcType.value());
                }
            }
        }
    }
}
