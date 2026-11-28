package com.mockforge.runtime.validation;

import com.mockforge.runtime.model.RuntimeSnapshot;
import com.mockforge.runtime.storage.MemoryDataStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RecordValidatorTest {

    private RecordValidator validator;
    private MemoryDataStore dataStore;
    private RuntimeSnapshot.ResourceRuntime resource;

    @BeforeEach
    void setUp() {
        validator = new RecordValidator();
        dataStore = new MemoryDataStore();

        List<RuntimeSnapshot.FieldRuntime> fields = List.of(
                new RuntimeSnapshot.FieldRuntime("name", "STRING", true, false, null, 0),
                new RuntimeSnapshot.FieldRuntime("email", "EMAIL", true, true, null, 1),
                new RuntimeSnapshot.FieldRuntime("age", "INTEGER", false, false, 18, 2),
                new RuntimeSnapshot.FieldRuntime("website", "URL", false, false, null, 3),
                new RuntimeSnapshot.FieldRuntime("externalId", "UUID", false, false, null, 4),
                new RuntimeSnapshot.FieldRuntime("birthDate", "DATE", false, false, null, 5),
                new RuntimeSnapshot.FieldRuntime("tags", "ARRAY", false, false, null, 6)
        );

        Map<String, RuntimeSnapshot.FieldRuntime> byName = new java.util.HashMap<>();
        fields.forEach(f -> byName.put(f.getName(), f));

        resource = new RuntimeSnapshot.ResourceRuntime(
                "res_1", "User", "users", 1L, true, fields, byName
        );
    }

    @Test
    void appliesDefaultsAndValidatesValidPayload() {
        RecordValidator.ValidationResult result = validator.validateForWrite(
                resource,
                Map.of(
                        "name", "Alice",
                        "email", "alice@example.com",
                        "website", "https://example.com",
                        "externalId", "550e8400-e29b-41d4-a716-446655440000",
                        "birthDate", "2000-01-15",
                        "tags", List.of("admin", "beta")
                ),
                dataStore,
                null
        );

        assertTrue(result.valid());
        assertEquals(18, result.sanitizedData().get("age"));
    }

    @Test
    void rejectsMissingRequiredAndInvalidTypes() {
        RecordValidator.ValidationResult result = validator.validateForWrite(
                resource,
                Map.of(
                        "email", "not-an-email",
                        "age", "eighteen",
                        "website", "not-a-url"
                ),
                dataStore,
                null
        );

        assertFalse(result.valid());
        assertFalse(result.conflict());
        assertTrue(result.errors().size() >= 4);
    }

    @Test
    void detectsUniqueConstraintConflict() {
        dataStore.create(resource.getId(), Map.of("name", "Alice", "email", "alice@example.com"));

        RecordValidator.ValidationResult conflict = validator.validateForWrite(
                resource,
                Map.of("name", "Bob", "email", "alice@example.com"),
                dataStore,
                null
        );

        assertFalse(conflict.valid());
        assertTrue(conflict.conflict());
    }

    @Test
    void patchAllowsOmittedRequiredFields() {
        Map<String, Object> existing = dataStore.create(
                resource.getId(),
                Map.of("name", "Alice", "email", "alice@example.com")
        );

        RecordValidator.ValidationResult patchResult = validator.validateForPatch(
                resource,
                Map.of("name", "Alice Updated"),
                dataStore,
                (String) existing.get("id")
        );

        assertTrue(patchResult.valid());
    }
}
