package com.mockforge;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
        registry.add("spring.datasource.url", () -> "jdbc:sqlite:" + dbPath.toAbsolutePath() + "?date_class=TEXT");
        registry.add("mockforge.home", () -> tempDir.toAbsolutePath().toString());
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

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
}
