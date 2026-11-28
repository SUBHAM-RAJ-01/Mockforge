package com.mockforge.runtime.validation;

import com.mockforge.resource.domain.FieldType;
import com.mockforge.runtime.model.RuntimeSnapshot;
import com.mockforge.runtime.storage.DataStore;
import com.mockforge.runtime.storage.QueryOptions;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Validates mock record payloads against a compiled resource schema and applies defaults.
 */
@Component
public class RecordValidator {

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    public record ValidationResult(
            boolean valid,
            boolean conflict,
            List<String> errors,
            Map<String, Object> sanitizedData
    ) {
        public static ValidationResult ok(Map<String, Object> data) {
            return new ValidationResult(true, false, List.of(), data);
        }

        public static ValidationResult badRequest(List<String> errors) {
            return new ValidationResult(false, false, errors, Map.of());
        }

        public static ValidationResult conflictError(List<String> errors) {
            return new ValidationResult(false, true, errors, Map.of());
        }
    }

    /**
     * Validate and prepare data for CREATE (POST) or FULL UPDATE (PUT).
     */
    public ValidationResult validateForWrite(
            RuntimeSnapshot.ResourceRuntime resource,
            Map<String, Object> input,
            DataStore dataStore,
            String excludeRecordId) {

        Map<String, Object> prepared = input != null ? new HashMap<>(input) : new HashMap<>();
        List<String> errors = new ArrayList<>();

        // Apply defaults for missing fields
        for (RuntimeSnapshot.FieldRuntime field : resource.getFields()) {
            if (!prepared.containsKey(field.getName()) && field.getDefaultValue() != null) {
                prepared.put(field.getName(), field.getDefaultValue());
            }
        }

        // Validate required and type constraints
        for (RuntimeSnapshot.FieldRuntime field : resource.getFields()) {
            Object value = prepared.get(field.getName());
            if (isMissing(value)) {
                if (Boolean.TRUE.equals(field.getRequired())) {
                    errors.add("Field '" + field.getName() + "' is required");
                }
                continue;
            }
            validateFieldType(field, value, errors);
        }

        if (!errors.isEmpty()) {
            return ValidationResult.badRequest(errors);
        }

        // Check unique constraints
        List<String> conflictErrors = checkUniqueConstraints(resource, prepared, dataStore, excludeRecordId);
        if (!conflictErrors.isEmpty()) {
            return ValidationResult.conflictError(conflictErrors);
        }

        return ValidationResult.ok(prepared);
    }

    /**
     * Validate data for PARTIAL UPDATE (PATCH). Only fields present in the payload are validated.
     */
    public ValidationResult validateForPatch(
            RuntimeSnapshot.ResourceRuntime resource,
            Map<String, Object> input,
            DataStore dataStore,
            String excludeRecordId) {

        Map<String, Object> prepared = input != null ? new HashMap<>(input) : new HashMap<>();
        List<String> errors = new ArrayList<>();

        for (RuntimeSnapshot.FieldRuntime field : resource.getFields()) {
            if (!prepared.containsKey(field.getName())) {
                continue;
            }
            Object value = prepared.get(field.getName());
            if (isMissing(value)) {
                if (Boolean.TRUE.equals(field.getRequired())) {
                    errors.add("Field '" + field.getName() + "' cannot be null or blank");
                }
                continue;
            }
            validateFieldType(field, value, errors);
        }

        if (!errors.isEmpty()) {
            return ValidationResult.badRequest(errors);
        }

        List<String> conflictErrors = checkUniqueConstraints(resource, prepared, dataStore, excludeRecordId);
        if (!conflictErrors.isEmpty()) {
            return ValidationResult.conflictError(conflictErrors);
        }

        return ValidationResult.ok(prepared);
    }

    private List<String> checkUniqueConstraints(
            RuntimeSnapshot.ResourceRuntime resource,
            Map<String, Object> data,
            DataStore dataStore,
            String excludeRecordId) {

        List<String> conflicts = new ArrayList<>();
        for (RuntimeSnapshot.FieldRuntime field : resource.getFields()) {
            if (!Boolean.TRUE.equals(field.getUnique())) {
                continue;
            }
            Object value = data.get(field.getName());
            if (value == null) {
                continue;
            }

            QueryOptions options = QueryOptions.builder()
                    .page(1)
                    .limit(2)
                    .filters(List.of(QueryOptions.Filter.builder()
                            .field(field.getName())
                            .operator(QueryOptions.FilterOperator.EQ)
                            .value(value)
                            .build()))
                    .build();

            List<Map<String, Object>> matches = dataStore.findAll(resource.getId(), options);
            boolean duplicateExists = matches.stream()
                    .anyMatch(existing -> excludeRecordId == null || !excludeRecordId.equals(existing.get("id")));
            if (duplicateExists) {
                conflicts.add("Field '" + field.getName() + "' must be unique; value '" + value + "' already exists");
            }
        }
        return conflicts;
    }

    private boolean isMissing(Object value) {
        return value == null || (value instanceof String s && s.isBlank());
    }

    private void validateFieldType(RuntimeSnapshot.FieldRuntime field, Object value, List<String> errors) {
        FieldType type;
        try {
            type = FieldType.valueOf(field.getType());
        } catch (IllegalArgumentException e) {
            return;
        }

        boolean valid = switch (type) {
            case STRING -> value instanceof String;
            case INTEGER -> isIntegerValue(value);
            case NUMBER -> value instanceof Number;
            case BOOLEAN -> value instanceof Boolean;
            case DATE -> value instanceof String s && isValidDate(s);
            case DATETIME -> value instanceof String s && isValidDateTime(s);
            case EMAIL -> value instanceof String s && EMAIL_PATTERN.matcher(s).matches();
            case URL -> value instanceof String s && isValidUrl(s);
            case UUID -> value instanceof String s && isValidUuid(s);
            case JSON -> value instanceof Map || value instanceof List;
            case ARRAY -> value instanceof List;
        };

        if (!valid) {
            errors.add("Field '" + field.getName() + "' must be a valid " + type.name());
        }
    }

    private boolean isIntegerValue(Object value) {
        if (value instanceof Integer || value instanceof Long) {
            return true;
        }
        if (value instanceof Number n) {
            double d = n.doubleValue();
            return Double.isFinite(d) && d == Math.rint(d);
        }
        return false;
    }

    private boolean isValidDate(String s) {
        try {
            LocalDate.parse(s);
            return true;
        } catch (DateTimeParseException e) {
            return false;
        }
    }

    private boolean isValidDateTime(String s) {
        try {
            OffsetDateTime.parse(s);
            return true;
        } catch (DateTimeParseException ignored) {
        }
        try {
            LocalDateTime.parse(s);
            return true;
        } catch (DateTimeParseException ignored) {
        }
        try {
            Instant.parse(s);
            return true;
        } catch (DateTimeParseException ignored) {
            return false;
        }
    }

    private boolean isValidUrl(String s) {
        try {
            URI uri = URI.create(s);
            return uri.getScheme() != null && uri.getHost() != null;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private boolean isValidUuid(String s) {
        try {
            UUID.fromString(s);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
