package com.mockforge.runtime.query;

import com.mockforge.runtime.storage.QueryOptions;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Parser for query string parameters into QueryOptions.
 * 
 * Supported formats:
 * - Pagination: ?page=1&limit=20
 * - Filtering: ?filter=name:eq:John&filter=age:gte:18
 * - Sorting: ?sort=name:asc&sort=createdAt:desc
 */
@Component
@Slf4j
public class QueryParser {

    private static final int DEFAULT_PAGE = 1;
    private static final int DEFAULT_LIMIT = 20;
    private static final int MAX_LIMIT = 100;

    /**
     * Parse query parameters into QueryOptions.
     */
    public QueryOptions parse(java.util.Map<String, List<String>> params) {
        QueryOptions.QueryOptionsBuilder builder = QueryOptions.builder();

        // Parse pagination
        int page = parseInteger(getFirst(params, "page"), DEFAULT_PAGE);
        int limit = parseInteger(getFirst(params, "limit"), DEFAULT_LIMIT);

        if (page < 1) {
            page = DEFAULT_PAGE;
        }
        if (limit < 1) {
            limit = DEFAULT_LIMIT;
        }

        // Enforce maximum limit
        if (limit > MAX_LIMIT) {
            log.warn("Limit {} exceeds maximum {}, capping to max", limit, MAX_LIMIT);
            limit = MAX_LIMIT;
        }
        
        builder.page(page).limit(limit);

        // Parse filters
        List<String> filterParams = params.get("filter");
        if (filterParams != null && !filterParams.isEmpty()) {
            List<QueryOptions.Filter> filters = new ArrayList<>();
            for (String filterParam : filterParams) {
                parseFilter(filterParam).ifPresent(filters::add);
            }
            if (!filters.isEmpty()) {
                builder.filters(filters);
            }
        }

        // Parse sorts
        List<String> sortParams = params.get("sort");
        if (sortParams != null && !sortParams.isEmpty()) {
            List<QueryOptions.Sort> sorts = new ArrayList<>();
            for (String sortParam : sortParams) {
                parseSort(sortParam).ifPresent(sorts::add);
            }
            if (!sorts.isEmpty()) {
                builder.sorts(sorts);
            }
        }

        return builder.build();
    }

    /**
     * Parse a filter parameter.
     * Format: field:operator:value
     * Example: age:gte:18
     */
    private java.util.Optional<QueryOptions.Filter> parseFilter(String filterParam) {
        String[] parts = filterParam.split(":", 3);
        if (parts.length != 3) {
            log.warn("Invalid filter format: {}", filterParam);
            return java.util.Optional.empty();
        }

        String field = parts[0];
        String operatorStr = parts[1];
        String valueStr = parts[2];

        QueryOptions.FilterOperator operator;
        try {
            operator = QueryOptions.FilterOperator.valueOf(operatorStr.toUpperCase());
        } catch (IllegalArgumentException e) {
            log.warn("Invalid filter operator: {}", operatorStr);
            return java.util.Optional.empty();
        }

        // Parse value - attempt to convert to appropriate type
        Object value = parseValue(valueStr);

        return java.util.Optional.of(QueryOptions.Filter.builder()
                .field(field)
                .operator(operator)
                .value(value)
                .build());
    }

    /**
     * Parse a sort parameter.
     * Format: field:direction
     * Example: name:asc
     */
    private java.util.Optional<QueryOptions.Sort> parseSort(String sortParam) {
        String[] parts = sortParam.split(":", 2);
        if (parts.length < 1) {
            log.warn("Invalid sort format: {}", sortParam);
            return java.util.Optional.empty();
        }

        String field = parts[0];
        QueryOptions.SortDirection direction = QueryOptions.SortDirection.ASC;

        if (parts.length == 2) {
            try {
                direction = QueryOptions.SortDirection.valueOf(parts[1].toUpperCase());
            } catch (IllegalArgumentException e) {
                log.warn("Invalid sort direction: {}, defaulting to ASC", parts[1]);
            }
        }

        return java.util.Optional.of(QueryOptions.Sort.builder()
                .field(field)
                .direction(direction)
                .build());
    }

    /**
     * Parse a string value into its appropriate type.
     */
    private Object parseValue(String valueStr) {
        // Try boolean
        if ("true".equalsIgnoreCase(valueStr)) {
            return true;
        }
        if ("false".equalsIgnoreCase(valueStr)) {
            return false;
        }

        // Try integer
        try {
            return Integer.parseInt(valueStr);
        } catch (NumberFormatException ignored) {
        }

        // Try double
        try {
            return Double.parseDouble(valueStr);
        } catch (NumberFormatException ignored) {
        }

        // Default to string
        return valueStr;
    }

    /**
     * Parse integer with default value.
     */
    private int parseInteger(String value, int defaultValue) {
        if (value == null || value.isEmpty()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            log.warn("Invalid integer value: {}, using default: {}", value, defaultValue);
            return defaultValue;
        }
    }

    /**
     * Get first value from multi-value map.
     */
    private String getFirst(java.util.Map<String, List<String>> params, String key) {
        List<String> values = params.get(key);
        return (values != null && !values.isEmpty()) ? values.get(0) : null;
    }
}
