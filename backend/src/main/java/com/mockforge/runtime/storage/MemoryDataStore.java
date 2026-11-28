package com.mockforge.runtime.storage;

import com.mockforge.common.IdGenerator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * In-memory implementation of DataStore.
 * Data is lost when the application restarts.
 */
@Component
@Slf4j
public class MemoryDataStore implements DataStore {

    private final Map<String, Map<String, Map<String, Object>>> storage = new ConcurrentHashMap<>();
    private final Map<String, Map<String, Long>> versions = new ConcurrentHashMap<>();
    private static final DateTimeFormatter ISO_FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    @Override
    public Map<String, Object> create(String resourceId, Map<String, Object> data) {
        Map<String, Map<String, Object>> resourceData = storage.computeIfAbsent(resourceId, k -> new ConcurrentHashMap<>());
        
        String id = IdGenerator.generateRecordId();
        Map<String, Object> record = new HashMap<>(data);
        record.put("id", id);
        record.put("createdAt", LocalDateTime.now().format(ISO_FORMATTER));
        record.put("updatedAt", LocalDateTime.now().format(ISO_FORMATTER));
        
        resourceData.put(id, record);
        versions.computeIfAbsent(resourceId, k -> new ConcurrentHashMap<>())
                .put(id, 1L);
        log.debug("Created record: resourceId={}, id={}", resourceId, id);
        return new HashMap<>(record);
    }

    @Override
    public Optional<Map<String, Object>> findById(String resourceId, String recordId) {
        Map<String, Map<String, Object>> resourceData = storage.get(resourceId);
        if (resourceData == null) {
            return Optional.empty();
        }
        
        Map<String, Object> record = resourceData.get(recordId);
        return Optional.ofNullable(record).map(HashMap::new);
    }

    @Override
    public List<Map<String, Object>> findAll(String resourceId, QueryOptions options) {
        Map<String, Map<String, Object>> resourceData = storage.get(resourceId);
        if (resourceData == null) {
            return Collections.emptyList();
        }

        List<Map<String, Object>> records = new ArrayList<>(resourceData.values());
        return RecordQueryHelper.applyQuery(records, options).stream()
                .map(HashMap::new)
                .collect(Collectors.toList());
    }

    @Override
    public Optional<Map<String, Object>> update(String resourceId, String recordId, Map<String, Object> data) {
        Map<String, Map<String, Object>> resourceData = storage.get(resourceId);
        if (resourceData == null) {
            return Optional.empty();
        }

        Map<String, Object> existing = resourceData.get(recordId);
        if (existing == null) {
            return Optional.empty();
        }

        Map<String, Object> updated = new HashMap<>(existing);
        updated.putAll(data);
        updated.put("id", recordId); // Ensure ID is not changed
        updated.put("updatedAt", LocalDateTime.now().format(ISO_FORMATTER));

        resourceData.put(recordId, updated);
        versions.computeIfAbsent(resourceId, k -> new ConcurrentHashMap<>())
                .merge(recordId, 1L, Long::sum);
        log.debug("Updated record: resourceId={}, id={}", resourceId, recordId);
        return Optional.of(new HashMap<>(updated));
    }

    @Override
    public boolean delete(String resourceId, String recordId) {
        Map<String, Map<String, Object>> resourceData = storage.get(resourceId);
        if (resourceData == null) {
            return false;
        }

        boolean removed = resourceData.remove(recordId) != null;
        if (removed) {
            log.debug("Deleted record: resourceId={}, id={}", resourceId, recordId);
        }
        return removed;
    }

    @Override
    public int deleteAll(String resourceId) {
        Map<String, Map<String, Object>> resourceData = storage.remove(resourceId);
        int count = resourceData != null ? resourceData.size() : 0;
        if (count > 0) {
            log.debug("Deleted all records: resourceId={}, count={}", resourceId, count);
        }
        return count;
    }

    @Override
    public long count(String resourceId) {
        Map<String, Map<String, Object>> resourceData = storage.get(resourceId);
        return resourceData != null ? resourceData.size() : 0;
    }

    @Override
    public boolean exists(String resourceId, String recordId) {
        Map<String, Map<String, Object>> resourceData = storage.get(resourceId);
        return resourceData != null && resourceData.containsKey(recordId);
    }

    @Override
    public Optional<Long> getVersion(String resourceId, String recordId) {
        Map<String, Long> resourceVersions = versions.get(resourceId);
        return resourceVersions != null ? Optional.ofNullable(resourceVersions.get(recordId)) : Optional.empty();
    }
}
