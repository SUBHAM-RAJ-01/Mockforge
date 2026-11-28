package com.mockforge.runtime.storage;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class MemoryDataStoreTest {

    private MemoryDataStore dataStore;
    private static final String RESOURCE_ID = "res_users";

    @BeforeEach
    void setUp() {
        dataStore = new MemoryDataStore();
        dataStore.create(RESOURCE_ID, Map.of("name", "Alice", "age", 30));
        dataStore.create(RESOURCE_ID, Map.of("name", "Bob", "age", 20));
        Map<String, Object> charlie = new HashMap<>();
        charlie.put("name", "Charlie");
        charlie.put("age", null);
        dataStore.create(RESOURCE_ID, charlie);
    }

    @Test
    void filtersAndSortsWithNullsAndMixedNumbers() {
        QueryOptions options = QueryOptions.builder()
                .page(1)
                .limit(10)
                .filters(List.of(QueryOptions.Filter.builder()
                        .field("age")
                        .operator(QueryOptions.FilterOperator.GTE)
                        .value(20.0)
                        .build()))
                .sorts(List.of(QueryOptions.Sort.builder()
                        .field("age")
                        .direction(QueryOptions.SortDirection.ASC)
                        .build()))
                .build();

        List<Map<String, Object>> results = dataStore.findAll(RESOURCE_ID, options);
        assertEquals(2, results.size());
        assertEquals("Bob", results.get(0).get("name"));
        assertEquals("Alice", results.get(1).get("name"));
        assertEquals(2L, dataStore.count(RESOURCE_ID, options.getFilters()));
    }

    @Test
    void sortsWithNullValuesWithoutThrowing() {
        QueryOptions options = QueryOptions.builder()
                .page(1)
                .limit(10)
                .sorts(List.of(QueryOptions.Sort.builder()
                        .field("age")
                        .direction(QueryOptions.SortDirection.ASC)
                        .build()))
                .build();

        List<Map<String, Object>> results = dataStore.findAll(RESOURCE_ID, options);
        assertEquals(3, results.size());
        assertEquals("Charlie", results.get(2).get("name"));
    }

    @Test
    void supportsCrudLifecycle() {
        Map<String, Object> created = dataStore.create(RESOURCE_ID, Map.of("name", "Dana", "age", 25));
        String id = (String) created.get("id");
        assertNotNull(id);
        assertTrue(dataStore.exists(RESOURCE_ID, id));

        Map<String, Object> updated = dataStore.update(RESOURCE_ID, id, Map.of("age", 26)).orElseThrow();
        assertEquals(26, updated.get("age"));
        assertEquals("Dana", updated.get("name"));

        assertTrue(dataStore.delete(RESOURCE_ID, id));
        assertFalse(dataStore.exists(RESOURCE_ID, id));
    }
}
