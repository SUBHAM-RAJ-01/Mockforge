package com.mockforge.runtime.storage;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Shared filtering, sorting, and pagination helper for DataStore implementations.
 */
public final class RecordQueryHelper {

    private RecordQueryHelper() {
    }

    /**
     * Filter records according to the given filter list.
     */
    public static List<Map<String, Object>> applyFilters(
            List<Map<String, Object>> records,
            List<QueryOptions.Filter> filters) {
        if (filters == null || filters.isEmpty()) {
            return new ArrayList<>(records);
        }
        return records.stream()
                .filter(record -> filters.stream().allMatch(filter -> matchesFilter(record, filter)))
                .collect(Collectors.toList());
    }

    /**
     * Sort records according to the given sort list.
     */
    public static List<Map<String, Object>> applySorts(
            List<Map<String, Object>> records,
            List<QueryOptions.Sort> sorts) {
        if (sorts == null || sorts.isEmpty()) {
            return records;
        }
        return records.stream()
                .sorted((a, b) -> {
                    for (QueryOptions.Sort sort : sorts) {
                        Object aVal = a.get(sort.getField());
                        Object bVal = b.get(sort.getField());
                        int cmp = compareNullableValues(aVal, bVal);
                        if (cmp != 0) {
                            return sort.getDirection() == QueryOptions.SortDirection.ASC ? cmp : -cmp;
                        }
                    }
                    return 0;
                })
                .collect(Collectors.toList());
    }

    /**
     * Apply filtering, sorting, and pagination to a list of records.
     */
    public static List<Map<String, Object>> applyQuery(
            List<Map<String, Object>> records,
            QueryOptions options) {
        List<Map<String, Object>> filtered = applyFilters(records, options.getFilters());
        List<Map<String, Object>> sorted = applySorts(filtered, options.getSorts());

        int offset = Math.max(0, options.getOffset());
        int limit = Math.max(1, options.getLimit());
        int total = sorted.size();

        if (offset >= total) {
            return Collections.emptyList();
        }

        int end = Math.min(offset + limit, total);
        return sorted.subList(offset, end);
    }

    private static boolean matchesFilter(Map<String, Object> record, QueryOptions.Filter filter) {
        Object fieldValue = record.get(filter.getField());
        Object filterValue = filter.getValue();

        if (fieldValue == null) {
            return filter.getOperator() == QueryOptions.FilterOperator.NE && filterValue != null;
        }

        return switch (filter.getOperator()) {
            case EQ -> valuesEqual(fieldValue, filterValue);
            case NE -> !valuesEqual(fieldValue, filterValue);
            case GT -> compareValues(fieldValue, filterValue) > 0;
            case GTE -> compareValues(fieldValue, filterValue) >= 0;
            case LT -> compareValues(fieldValue, filterValue) < 0;
            case LTE -> compareValues(fieldValue, filterValue) <= 0;
            case CONTAINS -> filterValue != null && fieldValue.toString().contains(filterValue.toString());
        };
    }

    private static boolean valuesEqual(Object a, Object b) {
        if (a instanceof Number numA && b instanceof Number numB) {
            return toBigDecimal(numA).compareTo(toBigDecimal(numB)) == 0;
        }
        return a.equals(b);
    }

    private static int compareNullableValues(Object a, Object b) {
        if (a == null && b == null) {
            return 0;
        }
        if (a == null) {
            return 1; // nulls last
        }
        if (b == null) {
            return -1;
        }
        return compareValues(a, b);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static int compareValues(Object a, Object b) {
        if (a instanceof Number numA && b instanceof Number numB) {
            return toBigDecimal(numA).compareTo(toBigDecimal(numB));
        }
        if (a.getClass().equals(b.getClass()) && a instanceof Comparable compA) {
            return compA.compareTo(b);
        }
        return a.toString().compareTo(b.toString());
    }

    private static BigDecimal toBigDecimal(Number number) {
        if (number instanceof BigDecimal bd) {
            return bd;
        }
        return new BigDecimal(number.toString());
    }
}
