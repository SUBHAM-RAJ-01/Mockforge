package com.mockforge.resource.service;

import com.mockforge.runtime.model.RuntimeSnapshot;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Schema-aware seeded mock data generator for resources.
 */
@Component
public class MockDataGenerator {

    private static final String[] FIRST_NAMES = {"Alice", "Bob", "Charlie", "Diana", "Elena", "Frank", "Grace", "Henry", "Ivy", "Jack"};
    private static final String[] LAST_NAMES = {"Smith", "Johnson", "Patel", "Kim", "Garcia", "Chen", "Miller", "Davis", "Lopez", "Wilson"};
    private static final String[] STATUSES = {"ACTIVE", "PENDING", "COMPLETED", "ARCHIVED"};
    private static final String[] NOUNS = {"Widget", "Gadget", "Notebook", "Sensor", "Adapter", "Monitor", "Keyboard", "License", "Module", "Service"};

    public List<Map<String, Object>> generate(RuntimeSnapshot.ResourceRuntime resource, int count, Long seed) {
        Random rng = seed != null ? new Random(seed) : new Random();
        List<Map<String, Object>> rows = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            Map<String, Object> row = new LinkedHashMap<>();
            for (RuntimeSnapshot.FieldRuntime field : resource.getFields()) {
                row.put(field.getName(), generateValue(field, i, rng));
            }
            rows.add(row);
        }
        return rows;
    }

    private Object generateValue(RuntimeSnapshot.FieldRuntime field, int index, Random rng) {
        String name = field.getName().toLowerCase(Locale.ROOT);
        String type = field.getType();

        return switch (type) {
            case "INTEGER" -> {
                if (name.contains("age")) yield 18 + rng.nextInt(55);
                if (name.contains("count") || name.contains("qty")) yield 1 + rng.nextInt(50);
                yield 1 + rng.nextInt(10000);
            }
            case "NUMBER" -> {
                double val = 5.0 + rng.nextDouble() * 495.0;
                yield Math.round(val * 100.0) / 100.0;
            }
            case "BOOLEAN" -> rng.nextBoolean();
            case "UUID" -> new UUID(rng.nextLong(), rng.nextLong()).toString();
            case "EMAIL" -> {
                String fn = FIRST_NAMES[rng.nextInt(FIRST_NAMES.length)].toLowerCase(Locale.ROOT);
                String ln = LAST_NAMES[rng.nextInt(LAST_NAMES.length)].toLowerCase(Locale.ROOT);
                yield fn + "." + ln + (index + 1) + "@example.com";
            }
            case "URL" -> "https://example.com/" + name + "/" + (index + 1);
            case "DATE" -> LocalDate.now().minusDays(rng.nextInt(365)).toString();
            case "DATETIME" -> Instant.now().minus(rng.nextInt(720), ChronoUnit.HOURS).toString();
            case "JSON" -> Map.of("key", "val_" + (index + 1), "active", rng.nextBoolean());
            case "ARRAY" -> List.of("tag-" + (1 + rng.nextInt(5)), "tag-" + (6 + rng.nextInt(5)));
            default -> {
                if (name.contains("name")) {
                    yield FIRST_NAMES[rng.nextInt(FIRST_NAMES.length)] + " " + LAST_NAMES[rng.nextInt(LAST_NAMES.length)];
                }
                if (name.contains("status") || name.contains("state")) {
                    yield STATUSES[rng.nextInt(STATUSES.length)];
                }
                if (name.contains("title") || name.contains("product")) {
                    yield NOUNS[rng.nextInt(NOUNS.length)] + " #" + (100 + index);
                }
                if (name.contains("phone")) {
                    yield "+1-555-" + String.format("%04d", rng.nextInt(10000));
                }
                yield field.getName() + "_" + (index + 1);
            }
        };
    }
}
