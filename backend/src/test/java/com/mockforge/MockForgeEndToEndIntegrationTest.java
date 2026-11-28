package com.mockforge;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mockforge.runtime.SnapshotRegistry;
import com.mockforge.runtime.SnapshotStartupLoader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.file.Path;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class MockForgeEndToEndIntegrationTest {

    @TempDir(cleanup = CleanupMode.NEVER)
    static Path tempDir;

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        Path dbPath = tempDir.resolve("mockforge-test.db");
        registry.add("spring.datasource.url", () -> "jdbc:sqlite:" + dbPath.toAbsolutePath() + "?date_class=TEXT&journal_mode=WAL&busy_timeout=5000");
        registry.add("mockforge.home", () -> tempDir.toAbsolutePath().toString());
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private SnapshotRegistry snapshotRegistry;

    @Autowired
    private SnapshotStartupLoader snapshotStartupLoader;

    @Test
    void persistentProjectEndToEndCrudValidationAndQuery() throws Exception {
        // 1. Create project
        MvcResult projectRes = mockMvc.perform(post("/_mockforge/v1/projects")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Store API",
                                  "basePath": "/store",
                                  "storageMode": "PERSISTENT"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").exists())
                .andReturn();

        String projectId = objectMapper.readTree(projectRes.getResponse().getContentAsString())
                .get("id").asText();

        // 2. Define resource with 5+ field types
        mockMvc.perform(post("/_mockforge/v1/projects/" + projectId + "/resources")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Users",
                                  "fields": [
                                    {"name": "name", "type": "STRING", "required": true},
                                    {"name": "email", "type": "EMAIL", "required": true, "unique": true},
                                    {"name": "age", "type": "INTEGER", "defaultValue": 18},
                                    {"name": "active", "type": "BOOLEAN", "defaultValue": true},
                                    {"name": "joinedAt", "type": "DATE"}
                                  ]
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.slug").value("users"));

        // 3. Publish project
        mockMvc.perform(post("/_mockforge/v1/projects/" + projectId + "/publish"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.projectId").value(projectId));

        // 4. Validation failure on POST
        mockMvc.perform(post("/store/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "invalid-email"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details", hasSize(greaterThanOrEqualTo(2))));

        // 5. Create two records (default age=18 applied to Alice)
        MvcResult aliceRes = mockMvc.perform(post("/store/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Alice", "email": "alice@example.com", "joinedAt": "2026-01-10"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.age").value(18))
                .andExpect(jsonPath("$.active").value(true))
                .andReturn();

        String aliceId = objectMapper.readTree(aliceRes.getResponse().getContentAsString())
                .get("id").asText();

        mockMvc.perform(post("/store/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Bob", "email": "bob@example.com", "age": 30}
                                """))
                .andExpect(status().isCreated());

        // 6. Unique constraint conflict
        mockMvc.perform(post("/store/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Alice2", "email": "alice@example.com"}
                                """))
                .andExpect(status().isConflict());

        // 7. Query with filter, sort, and pagination
        mockMvc.perform(get("/store/users?page=1&limit=10&filter=age:gte:25&sort=name:asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].name").value("Bob"));

        // 8. GET single, PATCH, PUT, DELETE
        mockMvc.perform(get("/store/users/" + aliceId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Alice"));

        mockMvc.perform(patch("/store/users/" + aliceId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"age": 22}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Alice"))
                .andExpect(jsonPath("$.age").value(22));

        mockMvc.perform(put("/store/users/" + aliceId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Alice Updated", "email": "alice@example.com", "age": 23}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Alice Updated"))
                .andExpect(jsonPath("$.age").value(23));

        mockMvc.perform(delete("/store/users/" + aliceId))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/store/users/" + aliceId))
                .andExpect(status().isNotFound());
    }

    @Test
    void ephemeralMemoryModeWorksWithoutSqlite() throws Exception {
        MvcResult projectRes = mockMvc.perform(post("/_mockforge/v1/projects")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Ephemeral Demo",
                                  "basePath": "/mem",
                                  "storageMode": "EPHEMERAL"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode projectJson = objectMapper.readTree(projectRes.getResponse().getContentAsString());
        String projectId = projectJson.get("id").asText();

        mockMvc.perform(post("/_mockforge/v1/projects/" + projectId + "/resources")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Items",
                                  "fields": [
                                    {"name": "title", "type": "STRING", "required": true}
                                  ]
                                }
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/_mockforge/v1/projects/" + projectId + "/publish"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/mem/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title": "Widget"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Widget"));

        mockMvc.perform(get("/mem/items?page=1&limit=10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.data[0].title").value("Widget"));
    }

    @Test
    void relationshipsShorthandQueryAndExpandWorkEndToEnd() throws Exception {
        MvcResult projectRes = mockMvc.perform(post("/_mockforge/v1/projects")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Shop API",
                                  "basePath": "/shop",
                                  "storageMode": "PERSISTENT"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String projectId = objectMapper.readTree(projectRes.getResponse().getContentAsString()).get("id").asText();

        MvcResult usersRes = mockMvc.perform(post("/_mockforge/v1/projects/" + projectId + "/resources")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Users",
                                  "fields": [
                                    {"name": "name", "type": "STRING", "required": true},
                                    {"name": "age", "type": "INTEGER"}
                                  ]
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String usersResourceId = objectMapper.readTree(usersRes.getResponse().getContentAsString()).get("id").asText();

        MvcResult ordersRes = mockMvc.perform(post("/_mockforge/v1/projects/" + projectId + "/resources")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Orders",
                                  "fields": [
                                    {"name": "userId", "type": "STRING", "required": true},
                                    {"name": "total", "type": "NUMBER", "required": true}
                                  ]
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String ordersResourceId = objectMapper.readTree(ordersRes.getResponse().getContentAsString()).get("id").asText();

        // Create ONE_TO_MANY relationship Users -> Orders
        mockMvc.perform(post("/_mockforge/v1/projects/" + projectId + "/relationships")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "sourceResourceId": "%s",
                                  "targetResourceId": "%s",
                                  "relationType": "ONE_TO_MANY"
                                }
                                """.formatted(usersResourceId, ordersResourceId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sourceField").value("id"))
                .andExpect(jsonPath("$.targetField").value("userId"));

        mockMvc.perform(post("/_mockforge/v1/projects/" + projectId + "/publish"))
                .andExpect(status().isOk());

        // Create users
        MvcResult u1 = mockMvc.perform(post("/shop/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Zara", "age": 25}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String zaraId = objectMapper.readTree(u1.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(post("/shop/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Aaron", "age": 19}
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/shop/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Kid", "age": 12}
                                """))
                .andExpect(status().isCreated());

        // Create orders for Zara via management record endpoint
        mockMvc.perform(post("/_mockforge/v1/resources/" + ordersResourceId + "/records")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"userId": "%s", "total": 49.5}
                                """.formatted(zaraId)))
                .andExpect(status().isCreated());

        // Shorthand query: ?age_gte=18&sortBy=name&order=asc
        mockMvc.perform(get("/shop/users?age_gte=18&sortBy=name&order=asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.data[0].name").value("Aaron"))
                .andExpect(jsonPath("$.data[1].name").value("Zara"));

        // Nested relationship route: GET /shop/users/{id}/orders
        mockMvc.perform(get("/shop/users/" + zaraId + "/orders"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.data[0].total").value(49.5));

        // Expand query: GET /shop/users/{id}?expand=orders
        mockMvc.perform(get("/shop/users/" + zaraId + "?expand=orders"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orders", hasSize(1)))
                .andExpect(jsonPath("$.orders[0].userId").value(zaraId));

        // Verify startup rehydration restores RUNNING project snapshots after clearing registry
        snapshotRegistry.removeSnapshot(projectId);
        mockMvc.perform(get("/shop/users")).andExpect(status().isNotFound());

        snapshotStartupLoader.loadActiveSnapshots();
        mockMvc.perform(get("/shop/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3));

        // Verify CORS preflight / Origin header works
        mockMvc.perform(options("/_mockforge/v1/projects")
                        .header("Origin", "http://localhost:3000")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"));
    }

    @Test
    void customEndpointsAndStopProjectWorkEndToEnd() throws Exception {
        MvcResult projectRes = mockMvc.perform(post("/_mockforge/v1/projects")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Custom API",
                                  "basePath": "/custom",
                                  "storageMode": "PERSISTENT"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String projectId = objectMapper.readTree(projectRes.getResponse().getContentAsString()).get("id").asText();

        // Create POST /auth/login custom endpoint
        mockMvc.perform(post("/_mockforge/v1/projects/" + projectId + "/endpoints")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "method": "POST",
                                  "path": "/auth/login",
                                  "statusCode": 200,
                                  "headers": {"X-MockForge": "phase4"},
                                  "responseBody": "{\\"token\\": \\"{{uuid}}\\", \\"email\\": \\"{{body.email}}\\"}"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.method").value("POST"))
                .andExpect(jsonPath("$.path").value("/auth/login"));

        // Create parameterized GET /orders/{id}/status custom endpoint returning 202
        mockMvc.perform(post("/_mockforge/v1/projects/" + projectId + "/endpoints")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "method": "GET",
                                  "path": "/orders/{id}/status",
                                  "statusCode": 202,
                                  "responseBody": "{\\"orderId\\": \\"{{params.id}}\\", \\"state\\": \\"PROCESSING\\"}"
                                }
                                """))
                .andExpect(status().isCreated());

        // Publish project (even with 0 CRUD resources, custom endpoints are enough)
        mockMvc.perform(post("/_mockforge/v1/projects/" + projectId + "/publish"))
                .andExpect(status().isOk());

        // Hit POST /custom/auth/login
        mockMvc.perform(post("/custom/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"alice@example.com\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-MockForge", "phase4"))
                .andExpect(jsonPath("$.email").value("alice@example.com"))
                .andExpect(jsonPath("$.token").isNotEmpty());

        // Hit GET /custom/orders/ord_42/status
        mockMvc.perform(get("/custom/orders/ord_42/status"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.orderId").value("ord_42"))
                .andExpect(jsonPath("$.state").value("PROCESSING"));

        // Stop project and verify live route returns 404
        mockMvc.perform(post("/_mockforge/v1/projects/" + projectId + "/stop"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.projectId").value(projectId));

        mockMvc.perform(get("/custom/orders/ord_42/status"))
                .andExpect(status().isNotFound());
    }

    @Test
    void scenariosAndSimulationEngineWorkEndToEnd() throws Exception {
        MvcResult projectRes = mockMvc.perform(post("/_mockforge/v1/projects")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Chaos API",
                                  "basePath": "/chaos",
                                  "storageMode": "EPHEMERAL"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String projectId = objectMapper.readTree(projectRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(post("/_mockforge/v1/projects/" + projectId + "/resources")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Tasks",
                                  "fields": [
                                    {"name": "title", "type": "STRING", "required": true}
                                  ]
                                }
                                """))
                .andExpect(status().isCreated());

        // Scenario 1: server-error (100% 503)
        MvcResult errScRes = mockMvc.perform(post("/_mockforge/v1/projects/" + projectId + "/scenarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"server-error\", \"isDefault\": false}"))
                .andExpect(status().isCreated())
                .andReturn();
        String errScId = objectMapper.readTree(errScRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(post("/_mockforge/v1/scenarios/" + errScId + "/rules")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"failureRate\": 1.0, \"failureStatus\": 503, \"seed\": 42}"))
                .andExpect(status().isCreated());

        // Scenario 2: empty-state
        MvcResult emptyScRes = mockMvc.perform(post("/_mockforge/v1/projects/" + projectId + "/scenarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"empty-state\", \"isDefault\": false}"))
                .andExpect(status().isCreated())
                .andReturn();
        String emptyScId = objectMapper.readTree(emptyScRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(post("/_mockforge/v1/scenarios/" + emptyScId + "/rules")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"method\": \"GET\", \"emptyCollection\": true}"))
                .andExpect(status().isCreated());

        // Scenario 3: rate-limited (2 req/min)
        MvcResult rlScRes = mockMvc.perform(post("/_mockforge/v1/projects/" + projectId + "/scenarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"rate-limited\", \"isDefault\": false}"))
                .andExpect(status().isCreated())
                .andReturn();
        String rlScId = objectMapper.readTree(rlScRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(post("/_mockforge/v1/scenarios/" + rlScId + "/rules")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rateLimitPerMinute\": 2}"))
                .andExpect(status().isCreated());

        // Publish and create a task
        mockMvc.perform(post("/_mockforge/v1/projects/" + projectId + "/publish"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/chaos/tasks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\": \"Task 1\"}"))
                .andExpect(status().isCreated());

        // Normal GET returns 1 task
        mockMvc.perform(get("/chaos/tasks"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));

        // Header override: server-error -> 503
        mockMvc.perform(get("/chaos/tasks").header("X-MockForge-Scenario", "server-error"))
                .andExpect(status().isServiceUnavailable());

        // Header override: empty-state -> 0 tasks
        mockMvc.perform(get("/chaos/tasks").header("X-MockForge-Scenario", "empty-state"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.data", hasSize(0)));

        // Header override: rate-limited -> 3rd call returns 429
        mockMvc.perform(get("/chaos/tasks").header("X-MockForge-Scenario", "rate-limited"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/chaos/tasks").header("X-MockForge-Scenario", "rate-limited"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/chaos/tasks").header("X-MockForge-Scenario", "rate-limited"))
                .andExpect(status().isTooManyRequests());

        // Hot-switch active scenario to empty-state without re-publishing
        mockMvc.perform(post("/_mockforge/v1/scenarios/" + emptyScId + "/activate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.default").value(true));

        mockMvc.perform(get("/chaos/tasks"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void requestInspectorCapturesRedactsFiltersAndClearsLogs() throws Exception {
        MvcResult projectRes = mockMvc.perform(post("/_mockforge/v1/projects")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Inspector API",
                                  "basePath": "/insp",
                                  "storageMode": "EPHEMERAL"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String projectId = objectMapper.readTree(projectRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(post("/_mockforge/v1/projects/" + projectId + "/resources")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Notes",
                                  "fields": [
                                    {"name": "body", "type": "STRING", "required": true}
                                  ]
                                }
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/_mockforge/v1/projects/" + projectId + "/publish"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/insp/notes")
                        .header("Authorization", "Bearer super-secret-jwt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\": \"hello inspector\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/insp/notes?page=1"))
                .andExpect(status().isOk());

        // Verify both requests captured and Authorization redacted
        mockMvc.perform(get("/_mockforge/v1/projects/" + projectId + "/logs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[?(@.method=='POST')].headers.Authorization").value(hasItem("***REDACTED***")));

        // Verify method filter
        mockMvc.perform(get("/_mockforge/v1/projects/" + projectId + "/logs?method=GET"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].query").value("page=1"));

        // Clear logs
        mockMvc.perform(delete("/_mockforge/v1/projects/" + projectId + "/logs"))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/_mockforge/v1/projects/" + projectId + "/logs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void exportImportAndOpenApiWorkEndToEnd() throws Exception {
        MvcResult projectRes = mockMvc.perform(post("/_mockforge/v1/projects")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Catalog API",
                                  "basePath": "/catalog",
                                  "storageMode": "EPHEMERAL"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String projectId = objectMapper.readTree(projectRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(post("/_mockforge/v1/projects/" + projectId + "/resources")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Products",
                                  "fields": [
                                    {"name": "sku", "type": "STRING", "required": true},
                                    {"name": "price", "type": "NUMBER", "required": true}
                                  ]
                                }
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/_mockforge/v1/projects/" + projectId + "/endpoints")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "method": "GET",
                                  "path": "/health-custom",
                                  "statusCode": 200,
                                  "responseBody": "{\\"ok\\": true}"
                                }
                                """))
                .andExpect(status().isCreated());

        // Export OpenAPI 3.0.3 spec
        mockMvc.perform(get("/_mockforge/v1/projects/" + projectId + "/openapi.json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openapi").value("3.0.3"))
                .andExpect(jsonPath("$.info.title").value("Catalog API"))
                .andExpect(jsonPath("$.paths['/products'].get").exists())
                .andExpect(jsonPath("$.paths['/health-custom'].get").exists())
                .andExpect(jsonPath("$.components.schemas.Products.properties.sku.type").value("string"));

        // Export bundle
        MvcResult exportRes = mockMvc.perform(get("/_mockforge/v1/projects/" + projectId + "/export"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.formatVersion").value("1.0"))
                .andExpect(jsonPath("$.resources", hasSize(1)))
                .andExpect(jsonPath("$.customEndpoints", hasSize(1)))
                .andReturn();

        String bundleJson = exportRes.getResponse().getContentAsString();

        // Import bundle as a new project
        MvcResult importRes = mockMvc.perform(post("/_mockforge/v1/projects/import")
                        .param("name", "Cloned Catalog")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bundleJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Cloned Catalog"))
                .andReturn();

        String clonedId = objectMapper.readTree(importRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(get("/_mockforge/v1/projects/" + clonedId + "/resources"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].slug").value("products"));

        mockMvc.perform(get("/_mockforge/v1/projects/" + clonedId + "/endpoints"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].path").value("/health-custom"));
    }

    @Test
    void dataGeneratorBulkImportClearAndAuthGuardWorkEndToEnd() throws Exception {
        MvcResult projectRes = mockMvc.perform(post("/_mockforge/v1/projects")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Secured API",
                                  "basePath": "/secured",
                                  "storageMode": "EPHEMERAL"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String projectId = objectMapper.readTree(projectRes.getResponse().getContentAsString()).get("id").asText();

        MvcResult resResult = mockMvc.perform(post("/_mockforge/v1/projects/" + projectId + "/resources")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Members",
                                  "fields": [
                                    {"name": "name", "type": "STRING", "required": true},
                                    {"name": "email", "type": "EMAIL", "required": true}
                                  ]
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String resourceId = objectMapper.readTree(resResult.getResponse().getContentAsString()).get("id").asText();

        // 1. Seeded data generator (5 records)
        mockMvc.perform(post("/_mockforge/v1/resources/" + resourceId + "/records/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"count\": 5, \"seed\": 123}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.created").value(5));

        // 2. Bulk import (2 records)
        mockMvc.perform(post("/_mockforge/v1/resources/" + resourceId + "/records/bulk")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                [
                                  {"name": "Ada", "email": "ada@example.com"},
                                  {"name": "Linus", "email": "linus@example.com"}
                                ]
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.created").value(2));

        // 3. Clear all records (7 deleted)
        mockMvc.perform(delete("/_mockforge/v1/resources/" + resourceId + "/records"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deleted").value(7));

        // 4. Enable Bearer Auth Guard
        mockMvc.perform(put("/_mockforge/v1/projects/" + projectId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "authEnabled": true,
                                  "authToken": "secret123"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authEnabled").value(true));

        mockMvc.perform(post("/_mockforge/v1/projects/" + projectId + "/publish"))
                .andExpect(status().isOk());

        // Missing token -> 401
        mockMvc.perform(get("/secured/members"))
                .andExpect(status().isUnauthorized());

        // Wrong token -> 401
        mockMvc.perform(get("/secured/members").header("Authorization", "Bearer wrong"))
                .andExpect(status().isUnauthorized());

        // Valid token -> 200
        mockMvc.perform(get("/secured/members").header("Authorization", "Bearer secret123"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void optimisticLockingReturns409OnStaleVersion() throws Exception {
        MvcResult projectRes = mockMvc.perform(post("/_mockforge/v1/projects")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Locking API",
                                  "basePath": "/locking",
                                  "storageMode": "EPHEMERAL"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String projectId = objectMapper.readTree(projectRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(post("/_mockforge/v1/projects/" + projectId + "/resources")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Docs",
                                  "fields": [
                                    {"name": "title", "type": "STRING", "required": true}
                                  ]
                                }
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/_mockforge/v1/projects/" + projectId + "/publish"))
                .andExpect(status().isOk());

        MvcResult created = mockMvc.perform(post("/locking/docs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\": \"v1\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String docId = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asText();

        // GET returns ETag "1"
        mockMvc.perform(get("/locking/docs/" + docId))
                .andExpect(status().isOk())
                .andExpect(header().string("ETag", "\"1\""));

        // PATCH with matching If-Match: "1" succeeds -> bumps version to 2
        mockMvc.perform(patch("/locking/docs/" + docId)
                        .header("If-Match", "\"1\"")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\": \"v2\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("v2"));

        // PATCH with stale If-Match: "1" returns 409 Conflict
        mockMvc.perform(patch("/locking/docs/" + docId)
                        .header("If-Match", "\"1\"")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\": \"stale\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.currentVersion").value(2));
    }
}
