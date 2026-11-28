package com.mockforge.runtime.query;

import com.mockforge.runtime.storage.QueryOptions;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Parser for query string parameters into QueryOptions.
 *
 * Supported formats:
 * - Pagination: ?page=1&limit=20
 * - Filtering: ?filter=name:eq:John&filter=age:gte:18 OR ?age_gte=18&name_contains=John&status=active
 * - Sorting: ?sort=name:asc&sort=createdAt:desc OR ?sortBy=name&order=asc
 * - Expand: ?expand=orders,profile
 */
@Component
@Slf4j
public class QueryParser {

    private static final int DEFAULT_PAGE = 1;
    private static final int DEFAULT_LIMIT = 20;
    private static final int MAX_LIMIT = 100;

    private static final Set<String> RESERVED_PARAMS = Set.of(
            "page", "limit", "filter", "sort", "sortBy", "order", "expand", "include"
    );

    private static final Map<String, QueryOptions.FilterOperator> SUFFIX_OPERATORS = Map.of(
            "_eq", QueryOptions.FilterOperator.EQ,
            "_ne", QueryOptions.FilterOperator.NE,
            "_gt", QueryOptions.FilterOperator.GT,
            "_gte", QueryOptions.FilterOperator.GTE,
            "_lt", QueryOptions.FilterOperator.LT,
            "_lte", QueryOptions.FilterOperator.LTE,
            "_contains", QueryOptions.FilterOperator.CONTAINS
    );

    /**
     * Parse query parameters into QueryOptions.
     */
    public QueryOptions parse(Map<String, List<String>> params) {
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
        if (limit > MAX_LIMIT) {
            log.warn("Limit {} exceeds maximum {}, capping to max", limit, MAX_LIMIT);
            limit = MAX_LIMIT;
        }

        builder.page(page).limit(limit);

        // Parse filters (both ?filter=field:op:val and ?field_op=val / ?field=val)
        List<QueryOptions.Filter> filters = new ArrayList<>();
        List<String> filterParams = params.get("filter");
        if (filterParams != null) {
            for (String filterParam : filterParams) {
                parseFilter(filterParam).ifPresent(filters::add);
            }
        }
        for (Map.Entry<String, List<String>> entry : params.entrySet()) {
            String key = entry.getKey();
            if (RESERVED_PARAMS.contains(key) || entry.getValue() == null || entry.getValue().isEmpty()) {
                continue;
            }
            for (String rawVal : entry.getValue()) {
                parseShorthandFilter(key, rawVal).ifPresent(filters::add);
            }
        }
        if (!filters.isEmpty()) {
            builder.filters(filters);
        }

        // Parse sorts (?sort=field:dir and ?sortBy=field1,field2&order=asc,desc)
        List<QueryOptions.Sort> sorts = new ArrayList<>();
        List<String> sortParams = params.get("sort");
        if (sortParams != null) {
            for (String sortParam : sortParams) {
                parseSort(sortParam).ifPresent(sorts::add);
            }
        }
        String sortBy = getFirst(params, "sortBy");
        if (sortBy != null && !sortBy.isBlank()) {
            String order = getFirst(params, "order");
            String[] fields = sortBy.split(",");
            String[] orders = order != null ? order.split(",") : new String[0];
            for (int i = 0; i < fields.length; i++) {
                String field = fields[i].trim();
                if (field.isEmpty()) {
                    continue;
                }
                String dirStr = i < orders.length ? orders[i].trim() : (orders.length > 0 ? orders[0].trim() : "asc");
                sorts.add(QueryOptions.Sort.builder()
                        .field(field)
                        .direction(parseSortDirection(dirStr))
                        .build());
            }
        }
        if (!sorts.isEmpty()) {
            builder.sorts(sorts);
        }

        // Parse expand/include
        List<String> expand = new ArrayList<>();
        addCommaSeparated(params.get("expand"), expand);
        addCommaSeparated(params.get("include"), expand);
        if (!expand.isEmpty()) {
            builder.expand(expand);
        }

        return builder.build();
    }

    private void addCommaSeparated(List<String> values, List<String> target) {
        if (values == null) {
            return;
        }
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                Arrays.stream(v.split(","))
                        .map(String::trim)
                        .filter(s -> !s.isEmpty())
                        .forEach(target::add);
            }
        }
    }

    private Optional<QueryOptions.Filter> parseShorthandFilter(String key, String rawVal) {
        for (Map.Entry<String, QueryOptions.FilterOperator> suffixEntry : SUFFIX_OPERATORS.entrySet()) {
            String suffix = suffixEntry.getKey();
            if (key.endsWith(suffix) && key.length() > suffix.length()) {
                String field = key.substring(0, key.length() - suffix.length());
                return Optional.of(QueryOptions.Filter.builder()
                        .field(field)
                        .operator(suffixEntry.getValue())
                        .value(parseValue(rawVal))
                        .build());
            }
        }
        return Optional.of(QueryOptions.Filter.builder()
                .field(key)
                .operator(QueryOptions.FilterOperator.EQ)
                .value(parseValue(rawVal))
                .build());
    }

    private Optional<QueryOptions.Filter> parseFilter(String filterParam) {
        String[] parts = filterParam.split(":", 3);
        if (parts.length != 3) {
            log.warn("Invalid filter format: {}", filterParam);
            return Optional.empty();
        }

        String field = parts[0];
        String operatorStr = parts[1];
        String valueStr = parts[2];

        QueryOptions.FilterOperator operator;
        try {
            operator = QueryOptions.FilterOperator.valueOf(operatorStr.toUpperCase());
        } catch (IllegalArgumentException e) {
            log.warn("Invalid filter operator: {}", operatorStr);
            return Optional.empty();
        }

        return Optional.of(QueryOptions.Filter.builder()
                .field(field)
                .operator(operator)
                .value(parseValue(valueStr))
                .build());
    }

    private Optional<QueryOptions.Sort> parseSort(String sortParam) {
        String[] parts = sortParam.split(":", 2);
        if (parts.length < 1 || parts[0].isBlank()) {
            log.warn("Invalid sort format: {}", sortParam);
            return Optional.empty();
        }

        String field = parts[0];
        QueryOptions.SortDirection direction = parts.length == 2
                ? parseSortDirection(parts[1])
                : QueryOptions.SortDirection.ASC;

        return Optional.of(QueryOptions.Sort.builder()
                .field(field)
                .direction(direction)
                .build());
    }

    private QueryOptions.SortDirection parseSortDirection(String dirStr) {
        try {
            return QueryOptions.SortDirection.valueOf(dirStr.toUpperCase());
        } catch (IllegalArgumentException e) {
            log.warn("Invalid sort direction: {}, defaulting to ASC", dirStr);
            return QueryOptions.SortDirection.ASC;
        }
    }

    private Object parseValue(String valueStr) {
        if ("true".equalsIgnoreCase(valueStr)) {
            return true;
        }
        if ("false".equalsIgnoreCase(valueStr)) {
            return false;
        }

        try {
            return Integer.parseInt(valueStr);
        } catch (NumberFormatException ignored) {
        }

        try {
            return Double.parseDouble(valueStr);
        } catch (NumberFormatException ignored) {
        }

        return valueStr;
    }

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

    private String getFirst(Map<String, List<String>> params, String key) {
        List<String> values = params.get(key);
        return (values != null && !values.isEmpty()) ? values.get(0) : null;
    }
}
