package com.plataformadecisao.controlplane.governance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.mongodb.MongoDBContainer;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Integração ponta a ponta da Onda 1 (EP-006: US-018, US-019, US-020, US-021)
 * com MongoDB 8 e Apache Kafka 4.2.2 (KRaft) reais via Testcontainers.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Testcontainers
class Onda1GovernanceIT {

    @Container
    @ServiceConnection
    static MongoDBContainer mongoDBContainer = new MongoDBContainer("mongo:8");

    @Container
    @ServiceConnection
    static KafkaContainer kafkaContainer = new KafkaContainer(DockerImageName.parse("apache/kafka:4.2.2"));

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("app.outbox.relay.enabled", () -> "false");
        registry.add("app.topology.consumer.auto-startup", () -> "false");
        registry.add("app.audit.consumer.auto-startup", () -> "false");
        registry.add("app.analytics.consumer.auto-startup", () -> "false");
        registry.add("app.experiment.shadow-consumer.auto-startup", () -> "false");
        registry.add("app.security.enabled", () -> "false");
    }

    @Autowired
    private MockMvc mockMvc;

    private final JsonMapper json = JsonMapper.builder().build();

    private long currentDraftVersion(String key) throws Exception {
        String body = mockMvc.perform(get("/api/v1/engines/" + key + "/draft"))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("version").asLong();
    }

    private long currentEngineVersion(String key) throws Exception {
        String body = mockMvc.perform(get("/api/v1/engines/" + key))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("version").asLong();
    }

    @Test
    @DisplayName("Fluxo completo Onda 1: Diff/Rollback (US-018), Análise Estática (US-019), Regressão (US-020) e 4-Olhos (US-021)")
    void deveExecutarFluxoCompletoOnda1() throws Exception {
        String key = "onda1-credito";

        // 1. Cria motor nativo
        mockMvc.perform(post("/api/v1/engines")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "engineKey": "%s",
                      "name": "Crédito Onda 1",
                      "description": "Teste IT de governança",
                      "inputFields": [
                        { "name": "score", "type": "NUMBER", "required": true, "description": "Score" }
                      ],
                      "outputFields": [
                        { "name": "decisao", "type": "STRING", "description": "Decisão" }
                      ]
                    }
                    """.formatted(key)))
            .andExpect(status().isCreated());

        // 2. Salva draft v0 (score >= 700 -> APROVADO, fallback REPROVADO) e publica v1
        mockMvc.perform(put("/api/v1/engines/" + key + "/draft")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "hitPolicy": "FIRST",
                      "rules": [
                        {
                          "id": "r1", "order": 1, "priority": 10, "description": "Aprova", "enabled": true,
                          "conditions": [{ "field": "score", "operator": "GREATER_OR_EQUAL", "value": 700 }],
                          "outputs": { "decisao": "APROVADO" }
                        },
                        {
                          "id": "fb", "order": 2, "priority": 1, "description": "Fallback", "enabled": true,
                          "conditions": [],
                          "outputs": { "decisao": "REPROVADO" }
                        }
                      ],
                      "defaultOutput": { "decisao": "REPROVADO" }
                    }
                    """))
            .andExpect(status().isOk());

        String pub1Body = mockMvc.perform(post("/api/v1/engines/" + key + "/publish")
                .header("Idempotency-Key", "it-pub-1")
                .header("X-Actor-Id", "alice")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "expectedDraftVersion": 0, "releaseNotes": "v1 inicial" }
                    """))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.versionNumber").value(1))
            .andReturn().getResponse().getContentAsString();
        String v1Checksum = json.readTree(pub1Body).get("checksumSha256").asString();

        // 3. Atualiza draft (score >= 650) e publica v2
        long dv = currentDraftVersion(key);
        mockMvc.perform(put("/api/v1/engines/" + key + "/draft")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "version": %d,
                      "hitPolicy": "FIRST",
                      "rules": [
                        {
                          "id": "r1", "order": 1, "priority": 10, "description": "Aprova flex", "enabled": true,
                          "conditions": [{ "field": "score", "operator": "GREATER_OR_EQUAL", "value": 650 }],
                          "outputs": { "decisao": "APROVADO" }
                        },
                        {
                          "id": "fb", "order": 2, "priority": 1, "description": "Fallback", "enabled": true,
                          "conditions": [],
                          "outputs": { "decisao": "REPROVADO" }
                        }
                      ],
                      "defaultOutput": { "decisao": "REPROVADO" }
                    }
                    """.formatted(dv)))
            .andExpect(status().isOk());

        dv = currentDraftVersion(key);
        mockMvc.perform(post("/api/v1/engines/" + key + "/publish")
                .header("Idempotency-Key", "it-pub-2")
                .header("X-Actor-Id", "alice")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "expectedDraftVersion": %d, "releaseNotes": "v2 flex" }
                    """.formatted(dv)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.versionNumber").value(2));

        // 4. US-018: Diff 1 -> 2 e rollback imutável para v1 -> v3 com checksum idêntico
        mockMvc.perform(get("/api/v1/engines/" + key + "/versions/diff")
                .param("from", "1")
                .param("to", "2"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.diff.hasDifferences").value(true));

        String rbBody = mockMvc.perform(post("/api/v1/engines/" + key + "/versions/1/rollback")
                .header("Idempotency-Key", "it-rb-1")
                .header("X-Actor-Id", "alice")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "reason": "Retorno seguro para corte 700", "expectedLatestVersion": 2 }
                    """))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.versionNumber").value(3))
            .andExpect(jsonPath("$.rollbackOfVersion").value(1))
            .andReturn().getResponse().getContentAsString();
        assertThat(json.readTree(rbBody).get("checksumSha256").asString()).isEqualTo(v1Checksum);

        // 5. Ativa todas as políticas (blockOnErrors, regressionGate, fourEyes)
        long ev = currentEngineVersion(key);
        mockMvc.perform(put("/api/v1/engines/" + key)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "name": "Crédito Onda 1",
                      "description": "Teste IT de governança",
                      "inputFields": [
                        { "name": "score", "type": "NUMBER", "required": true, "description": "Score" }
                      ],
                      "outputFields": [
                        { "name": "decisao", "type": "STRING", "description": "Decisão" }
                      ],
                      "version": %d,
                      "staticAnalysisPolicy": { "blockOnErrors": true },
                      "regressionGatePolicy": { "enabled": true },
                      "governancePolicy": { "fourEyesRequired": true }
                    }
                    """.formatted(ev)))
            .andExpect(status().isOk());

        // 6. US-019: rascunho com conflito bloqueia publicação com 422 STATIC_ANALYSIS_BLOCKED
        dv = currentDraftVersion(key);
        mockMvc.perform(put("/api/v1/engines/" + key + "/draft")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "version": %d,
                      "hitPolicy": "PRIORITY",
                      "rules": [
                        {
                          "id": "r1", "order": 1, "priority": 10, "description": "Aprova", "enabled": true,
                          "conditions": [{ "field": "score", "operator": "GREATER_OR_EQUAL", "value": 700 }],
                          "outputs": { "decisao": "APROVADO" }
                        },
                        {
                          "id": "r2", "order": 2, "priority": 10, "description": "Conflito", "enabled": true,
                          "conditions": [{ "field": "score", "operator": "GREATER_OR_EQUAL", "value": 700 }],
                          "outputs": { "decisao": "REPROVADO" }
                        }
                      ],
                      "defaultOutput": { "decisao": "REPROVADO" }
                    }
                    """.formatted(dv)))
            .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/engines/" + key + "/draft/analyze")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.errorCount").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)));

        dv = currentDraftVersion(key);
        mockMvc.perform(post("/api/v1/engines/" + key + "/publish")
                .header("X-Actor-Id", "alice")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "expectedDraftVersion": %d, "releaseNotes": "deve bloquear" }
                    """.formatted(dv)))
            .andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.code").value("STATIC_ANALYSIS_BLOCKED"));

        // Corrige draft (sem conflito)
        dv = currentDraftVersion(key);
        mockMvc.perform(put("/api/v1/engines/" + key + "/draft")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "version": %d,
                      "hitPolicy": "FIRST",
                      "rules": [
                        {
                          "id": "r1", "order": 1, "priority": 10, "description": "Aprova", "enabled": true,
                          "conditions": [{ "field": "score", "operator": "GREATER_OR_EQUAL", "value": 720 }],
                          "outputs": { "decisao": "APROVADO" }
                        },
                        {
                          "id": "fb", "order": 2, "priority": 1, "description": "Fallback", "enabled": true,
                          "conditions": [],
                          "outputs": { "decisao": "REPROVADO" }
                        }
                      ],
                      "defaultOutput": { "decisao": "REPROVADO" }
                    }
                    """.formatted(dv)))
            .andExpect(status().isOk());

        // 7. US-020: sem execução da suíte -> 422 REGRESSION_GATE_FAILED
        dv = currentDraftVersion(key);
        mockMvc.perform(post("/api/v1/engines/" + key + "/publish")
                .header("X-Actor-Id", "alice")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "expectedDraftVersion": %d, "releaseNotes": "sem regressão" }
                    """.formatted(dv)))
            .andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.code").value("REGRESSION_GATE_FAILED"));

        // Importa cenário via JSON e exporta CSV
        MockMultipartFile file = new MockMultipartFile(
            "file", "scenarios.json", "application/json",
            """
            [
              { "name": "Alto Score", "input": { "score": 800 }, "expectedOutput": { "decisao": "APROVADO" }, "expectedMatched": true },
              { "name": "Baixo Score", "input": { "score": 500 }, "expectedOutput": { "decisao": "REPROVADO" }, "expectedMatched": true }
            ]
            """.getBytes(StandardCharsets.UTF_8)
        );
        mockMvc.perform(multipart("/api/v1/engines/" + key + "/scenarios/import").file(file))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.importedCount").value(2));

        mockMvc.perform(get("/api/v1/engines/" + key + "/scenarios/export").param("format", "csv"))
            .andExpect(status().isOk())
            .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString(".csv")));

        mockMvc.perform(post("/api/v1/engines/" + key + "/scenarios/run")
                .header("X-Actor-Id", "alice")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "target": "DRAFT" }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("PASSED"))
            .andExpect(jsonPath("$.passedCount").value(2));

        // 8. US-021: 4-olhos -> 202 Accepted, bloqueia autoaprovação (403), executa com segundo aprovador
        dv = currentDraftVersion(key);
        String pendingBody = mockMvc.perform(post("/api/v1/engines/" + key + "/publish")
                .header("X-Actor-Id", "alice")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "expectedDraftVersion": %d, "releaseNotes": "v4 governada" }
                    """.formatted(dv)))
            .andExpect(status().isAccepted())
            .andExpect(header().exists("Location"))
            .andExpect(jsonPath("$.status").value("PENDING_APPROVAL"))
            .andReturn().getResponse().getContentAsString();
        String crId = json.readTree(pendingBody).get("changeRequestId").asString();

        mockMvc.perform(post("/api/v1/change-requests/" + crId + "/approve")
                .header("X-Actor-Id", "alice")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "comment": "auto" }
                    """))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("SELF_APPROVAL_FORBIDDEN"));

        mockMvc.perform(post("/api/v1/change-requests/" + crId + "/approve")
                .header("X-Actor-Id", "bob")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "comment": "aprovado por segundo revisor" }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("EXECUTED"))
            .andExpect(jsonPath("$.resultVersionNumber").value(4))
            .andExpect(jsonPath("$.approverId").value("bob"));

        mockMvc.perform(get("/api/v1/engines/" + key + "/versions/4"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.approvedBy").value("bob"));
    }
}
