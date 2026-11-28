package com.mockforge.runtime.query;

import com.mockforge.runtime.storage.QueryOptions;
import org.junit.jupiter.api.Test;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import static org.junit.jupiter.api.Assertions.*;

class QueryParserTest {

    private final QueryParser parser = new QueryParser();

    @Test
    void parsesDefaultsWhenEmpty() {
        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        QueryOptions options = parser.parse(params);

        assertEquals(1, options.getPage());
        assertEquals(20, options.getLimit());
        assertNull(options.getFilters());
        assertNull(options.getSorts());
    }

    @Test
    void capsLimitAndGuardsNonPositivePagination() {
        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("page", "0");
        params.add("limit", "500");

        QueryOptions options = parser.parse(params);
        assertEquals(1, options.getPage());
        assertEquals(100, options.getLimit());

        MultiValueMap<String, String> negativeLimit = new LinkedMultiValueMap<>();
        negativeLimit.add("limit", "-5");
        assertEquals(20, parser.parse(negativeLimit).getLimit());
    }

    @Test
    void parsesFiltersAndSorts() {
        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("page", "2");
        params.add("limit", "10");
        params.add("filter", "age:gte:18");
        params.add("filter", "active:eq:true");
        params.add("filter", "name:contains:Ali");
        params.add("sort", "name:asc");
        params.add("sort", "age:desc");

        QueryOptions options = parser.parse(params);
        assertEquals(2, options.getPage());
        assertEquals(10, options.getLimit());
        assertEquals(10, options.getOffset());
        assertEquals(3, options.getFilters().size());

        assertEquals("age", options.getFilters().get(0).getField());
        assertEquals(QueryOptions.FilterOperator.GTE, options.getFilters().get(0).getOperator());
        assertEquals(18, options.getFilters().get(0).getValue());

        assertEquals(Boolean.TRUE, options.getFilters().get(1).getValue());
        assertEquals("Ali", options.getFilters().get(2).getValue());

        assertEquals(2, options.getSorts().size());
        assertEquals(QueryOptions.SortDirection.ASC, options.getSorts().get(0).getDirection());
        assertEquals(QueryOptions.SortDirection.DESC, options.getSorts().get(1).getDirection());
    }

    @Test
    void parsesShorthandOperatorsSortByOrderAndExpand() {
        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("age_gte", "18");
        params.add("role", "admin");
        params.add("sortBy", "name,age");
        params.add("order", "asc,desc");
        params.add("expand", "orders,profile");

        QueryOptions options = parser.parse(params);
        assertEquals(2, options.getFilters().size());
        assertTrue(options.getFilters().stream().anyMatch(f ->
                f.getField().equals("age") && f.getOperator() == QueryOptions.FilterOperator.GTE && f.getValue().equals(18)));
        assertTrue(options.getFilters().stream().anyMatch(f ->
                f.getField().equals("role") && f.getOperator() == QueryOptions.FilterOperator.EQ && f.getValue().equals("admin")));

        assertEquals(2, options.getSorts().size());
        assertEquals("name", options.getSorts().get(0).getField());
        assertEquals(QueryOptions.SortDirection.ASC, options.getSorts().get(0).getDirection());
        assertEquals("age", options.getSorts().get(1).getField());
        assertEquals(QueryOptions.SortDirection.DESC, options.getSorts().get(1).getDirection());

        assertEquals(java.util.List.of("orders", "profile"), options.getExpand());
    }
}
