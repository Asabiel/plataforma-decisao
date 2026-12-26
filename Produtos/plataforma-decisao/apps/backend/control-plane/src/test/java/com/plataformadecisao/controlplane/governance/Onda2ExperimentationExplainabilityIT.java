package com.plataformadecisao.controlplane.governance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.plataformadecisao.controlplane.audit.application.service.AuditIngestionService;
import com.plataformadecisao.core.audit.DecisionAuditRecord;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.awaitility.Awaitility;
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
 * Integração ponta a ponta da Onda 2 (EP-007: US-022 Experimentos, US-023 Backtesting, US-024 Auditoria)
 * com MongoDB 8 e Apache Kafka 4.2.2 (KRaft) reais via Testcontainers.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Testcontainers
class Onda2ExperimentationExplainabilityIT {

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

    @Autowired
    private AuditIngestionService auditIngestionService;

    @Autowired
    private com.plataformadecisao.controlplane.experiment.domain.port.out.ExperimentRepositoryPort experimentRepository;

    private final JsonMapper json = JsonMapper.builder().build();

    private long currentDraftVersion(String key) throws Exception {
        String body = mockMvc.perform(get("/api/v1/engines/" + key + "/draft"))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("version").asLong();
    }

    @Test
    @DisplayName("Fluxo completo Onda 2: US-022 (Experimentos), US-023 (Backtesting) e US-024 (Auditoria LGPD)")
    void deveExecutarFluxoCompletoOnda2() throws Exception {
        String key = "onda2-credito";

        // 1. Cria motor nativo com campo PII
        mockMvc.perform(post("/api/v1/engines")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "engineKey": "%s",
                      "name": "Crédito Onda 2",
                      "description": "IT Onda 2",
                      "inputFields": [
                        { "name": "score", "type": "NUMBER", "required": true, "description": "Score" },
                        { "name": "cpf", "type": "STRING", "required": false, "description": "CPF", "pii": true }
                      ],
                      "outputFields": [
                        { "name": "decisao", "type": "STRING", "description": "Decisão" }
                      ]
                    }
                    """.formatted(key)))
            .andExpect(status().isCreated());

        // 2. Draft v1 (score >= 700 -> APROVADO) e publica v1
        mockMvc.perform(put("/api/v1/engines/" + key + "/draft")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "hitPolicy": "FIRST",
                      "rules": [
                        { "id": "r1", "order": 1, "priority": 10, "description": "Aprova", "enabled": true,
                          "conditions": [{ "field": "score", "operator": "GREATER_OR_EQUAL", "value": 700 }],
                          "outputs": { "decisao": "APROVADO" } },
                        { "id": "fb", "order": 2, "priority": 1, "description": "Fallback", "enabled": true,
                          "conditions": [], "outputs": { "decisao": "NEGADO" } }
                      ],
                      "defaultOutput": { "decisao": "NEGADO" }
                    }
                    """))
            .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/engines/" + key + "/publish")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "expectedDraftVersion": 0, "releaseNotes": "v1" }
                    """))
            .andExpect(status().isCreated());

        // 3. Draft v2 (score >= 650 -> APROVADO) e publica v2
        long dv = currentDraftVersion(key);
        mockMvc.perform(put("/api/v1/engines/" + key + "/draft")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "version": %d,
                      "hitPolicy": "FIRST",
                      "rules": [
                        { "id": "r1", "order": 1, "priority": 10, "description": "Aprova", "enabled": true,
                          "conditions": [{ "field": "score", "operator": "GREATER_OR_EQUAL", "value": 650 }],
                          "outputs": { "decisao": "APROVADO" } },
                        { "id": "fb", "order": 2, "priority": 1, "description": "Fallback", "enabled": true,
                          "conditions": [], "outputs": { "decisao": "NEGADO" } }
                      ],
                      "defaultOutput": { "decisao": "NEGADO" }
                    }
                    """.formatted(dv)))
            .andExpect(status().isOk());
        dv = currentDraftVersion(key);
        mockMvc.perform(post("/api/v1/engines/" + key + "/publish")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "expectedDraftVersion": %d, "releaseNotes": "v2" }
                    """.formatted(dv)))
            .andExpect(status().isCreated());

        // 4. US-022: Cria experimento SPLIT (10%), bloqueia segundo experimento (409), bloqueia publish direto (409)
        String expBody = mockMvc.perform(post("/api/v1/engines/" + key + "/experiments")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "mode": "SPLIT", "championVersion": 1, "challengerVersion": 2, "challengerPercentage": 10, "routingKeyField": "cpf" }
                    """))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("ACTIVE"))
            .andReturn().getResponse().getContentAsString();
        JsonNode expJson = json.readTree(expBody);
        String expId = expJson.get("id").asString();
        long expVer = expJson.get("version").asLong();

        mockMvc.perform(post("/api/v1/engines/" + key + "/experiments")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "mode": "SHADOW", "championVersion": 1, "challengerVersion": 2, "challengerPercentage": 0 }
                    """))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("EXPERIMENT_ALREADY_ACTIVE"));

        mockMvc.perform(post("/api/v1/engines/" + key + "/publish")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "expectedDraftVersion": %d, "releaseNotes": "bloqueada" }
                    """.formatted(dv)))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("ACTIVE_EXPERIMENT_CONFLICT"));

        mockMvc.perform(patch("/api/v1/engines/" + key + "/experiments/" + expId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "challengerPercentage": 25, "version": %d }
                    """.formatted(expVer)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.challengerPercentage").value(25));

        // Verifica que claimPendingForRelay nao lanca InvalidMongoDbApiUsageException (bug duplo orOperator)
        assertThat(experimentRepository.claimPendingForRelay(
            Instant.now().minusSeconds(10), Instant.now().plusSeconds(30), "it-relay", 5
        )).isNotNull();

        mockMvc.perform(post("/api/v1/engines/" + key + "/experiments/" + expId + "/promote")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "reason": "Challenger validada" }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("PROMOTED"))
            .andExpect(jsonPath("$.promotedVersionNumber").value(3));

        // 5. US-024: Ingestão idempotente de auditoria + consulta
        Instant now = Instant.now();
        DecisionAuditRecord rec = new DecisionAuditRecord(
            "dec-it-1", "corr-it-1", "NATIVE", key, 3, "CHAMPION", "pod-1",
            true, "r1", false, 0.7, Map.of("score", 680, "cpf", "***"), Map.of("decisao", "APROVADO"),
            List.of(Map.of("ruleId", "r1", "status", "MATCHED")), now
        );
        assertThat(auditIngestionService.ingest(rec)).isTrue();
        assertThat(auditIngestionService.ingest(rec)).isFalse();

        mockMvc.perform(get("/api/v1/audit/decisions").param("engineKey", key))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalElements").value(1));
        mockMvc.perform(get("/api/v1/audit/decisions/dec-it-1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.inputMasked.cpf").value("***"));

        // 6. US-023: Backtesting CSV (v1 vs v2) detecta transição NEGADO -> APROVADO em score=680
        MockMultipartFile meta = new MockMultipartFile(
            "metadata", "", MediaType.APPLICATION_JSON_VALUE,
            """
            { "name": "IT Backtest", "baselineVersion": 1, "candidateTarget": "PUBLISHED", "candidateVersion": 2, "primaryOutputField": "decisao", "sourceType": "UPLOAD_CSV" }
            """.getBytes(StandardCharsets.UTF_8)
        );
        MockMultipartFile file = new MockMultipartFile(
            "file", "dados.csv", "text/csv",
            "score,cpf\n750,111\n680,222\n500,333\n".getBytes(StandardCharsets.UTF_8)
        );
        String btBody = mockMvc.perform(multipart("/api/v1/engines/" + key + "/backtests").file(meta).file(file))
            .andExpect(status().isAccepted())
            .andReturn().getResponse().getContentAsString();
        String jobId = json.readTree(btBody).get("id").asString();

        Awaitility.await().atMost(10, TimeUnit.SECONDS).untilAsserted(() -> {
            mockMvc.perform(get("/api/v1/engines/" + key + "/backtests/" + jobId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.impactSummary.changedRows").value(1))
                .andExpect(jsonPath("$.impactSummary.unchangedRows").value(2));
        });

        mockMvc.perform(get("/api/v1/engines/" + key + "/backtests/" + jobId + "/report").param("format", "csv"))
            .andExpect(status().isOk());
    }
}
