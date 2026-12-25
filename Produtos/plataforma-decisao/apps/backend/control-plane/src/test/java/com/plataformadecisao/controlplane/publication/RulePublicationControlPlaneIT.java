package com.plataformadecisao.controlplane.publication;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.plataformadecisao.controlplane.engine.adapter.out.persistence.EngineDocument;
import com.plataformadecisao.controlplane.engine.adapter.out.persistence.SpringDataEngineRepository;
import com.plataformadecisao.controlplane.publication.adapter.out.persistence.RuleSnapshotDocument;
import com.plataformadecisao.controlplane.publication.adapter.out.persistence.SpringDataIdempotencyKeyRepository;
import com.plataformadecisao.controlplane.publication.adapter.out.persistence.SpringDataRuleSnapshotRepository;
import com.plataformadecisao.controlplane.publication.application.service.RulePublicationOutboxRelay;
import com.plataformadecisao.controlplane.ruleset.adapter.out.persistence.RuleDraftDocument;
import com.plataformadecisao.controlplane.ruleset.adapter.out.persistence.SpringDataRuleDraftRepository;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.IndexInfo;
import org.springframework.http.MediaType;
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
 * Integração ponta a ponta da US-004 com MongoDB 8 e Apache Kafka 4.2.2 reais via Testcontainers.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Testcontainers
class RulePublicationControlPlaneIT {

    private static final String TOPIC = "plataforma-decisao.rules.published.v1";

    @Container
    @ServiceConnection
    static MongoDBContainer mongoDBContainer = new MongoDBContainer("mongo:8");

    @Container
    @ServiceConnection
    static KafkaContainer kafkaContainer = new KafkaContainer(DockerImageName.parse("apache/kafka:4.2.2"));

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("app.outbox.relay.enabled", () -> "false");
        registry.add("app.outbox.relay.retry-backoff-ms", () -> "0");
        registry.add("app.outbox.relay.max-attempts", () -> "4");
        registry.add("app.kafka.send-timeout-seconds", () -> "2");
        registry.add("spring.kafka.producer.retries", () -> "1");
        registry.add("spring.kafka.producer.properties.max.block.ms", () -> "1000");
        registry.add("app.analytics.consumer.auto-startup", () -> "false");
        registry.add("spring.kafka.producer.properties.request.timeout.ms", () -> "1000");
        registry.add("app.topology.consumer.auto-startup", () -> "false");
        registry.add("app.audit.consumer.auto-startup", () -> "false");
        registry.add("app.experiment.shadow-consumer.auto-startup", () -> "false");
        registry.add("spring.kafka.producer.properties.delivery.timeout.ms", () -> "1500");
    }

    private static final String CREATE_ENGINE_JSON = """
        {
          "engineKey": "elegibilidade-credito",
          "name": "Elegibilidade Crédito PF",
          "description": "Motor IT US-004",
          "inputFields": [
            { "name": "scoreCredito", "type": "NUMBER", "required": true, "description": "Score 0-1000" },
            { "name": "rendaMensal", "type": "NUMBER", "required": true, "description": "Renda PF" }
          ],
          "outputFields": [
            { "name": "aprovado", "type": "BOOLEAN", "description": "Aprovado" },
            { "name": "motivo", "type": "STRING", "description": "Motivo" }
          ]
        }
        """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private SpringDataEngineRepository engineRepository;

    @Autowired
    private SpringDataRuleDraftRepository draftRepository;

    @Autowired
    private SpringDataRuleSnapshotRepository snapshotRepository;

    @Autowired
    private SpringDataIdempotencyKeyRepository idempotencyKeyRepository;

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private RulePublicationOutboxRelay outboxRelay;

    @Autowired
    private com.plataformadecisao.controlplane.publication.domain.port.out.PublicationOutboxPort outboxPort;

    @Autowired
    private JsonMapper jsonMapper;

    @BeforeEach
    void cleanDatabase() {
        idempotencyKeyRepository.deleteAll();
        snapshotRepository.deleteAll();
        draftRepository.deleteAll();
        engineRepository.deleteAll();
    }

    @Test
    @DisplayName("CT-01..CT-05: deve publicar v1/v2, emitir evento Kafka com partition key, garantir idempotência, 405 e simular PUBLISHED")
    void shouldPublishSequentialVersionsEmitKafkaAndPreserveImmutability() throws Exception {
        // Garante que índices MongoDB exigidos foram criados
        List<String> snapshotIndexes = mongoTemplate.indexOps("rule_snapshots").getIndexInfo().stream()
            .map(IndexInfo::getName)
            .toList();
        assertThat(snapshotIndexes).contains(
            "idx_rule_snapshots_tenant_engine_version_unique",
            "idx_rule_snapshots_tenant_engine_version_desc",
            "idx_rule_snapshots_outbox_pending_claim"
        );
        List<String> idempIndexes = mongoTemplate.indexOps("idempotency_keys").getIndexInfo().stream()
            .map(IndexInfo::getName)
            .toList();
        assertThat(idempIndexes).contains("idx_idempotency_keys_ttl_24h");

        mockMvc.perform(post("/api/v1/engines")
                .contentType(MediaType.APPLICATION_JSON)
                .content(CREATE_ENGINE_JSON))
            .andExpect(status().isCreated());

        // CT-03: sem rascunho -> 404 DRAFT_NOT_FOUND
        mockMvc.perform(post("/api/v1/engines/elegibilidade-credito/publish")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "expectedDraftVersion": 0, "releaseNotes": "Falha sem draft" }
                    """))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("DRAFT_NOT_FOUND"));

        // CT-03: rascunho vazio -> 422 RN-006
        mockMvc.perform(put("/api/v1/engines/elegibilidade-credito/draft")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "hitPolicy": "PRIORITY",
                      "rules": [],
                      "defaultOutput": { "aprovado": false, "motivo": "NEGADO" }
                    }
                    """))
            .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/engines/elegibilidade-credito/publish")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "expectedDraftVersion": 0 }
                    """))
            .andExpect(status().isUnprocessableContent())
            .andExpect(jsonPath("$.code").value("RN-006"));

        // CT-03: rascunho com apenas regras desabilitadas -> 422 RN-006
        mockMvc.perform(put("/api/v1/engines/elegibilidade-credito/draft")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "hitPolicy": "PRIORITY",
                      "rules": [
                        {
                          "id": "r-off",
                          "order": 0,
                          "priority": 100,
                          "description": "Desativada",
                          "enabled": false,
                          "conditions": [{ "field": "scoreCredito", "operator": "GREATER_OR_EQUAL", "value": 750 }],
                          "outputs": { "aprovado": true, "motivo": "OK" }
                        }
                      ],
                      "defaultOutput": { "aprovado": false, "motivo": "NEGADO" },
                      "version": 0
                    }
                    """))
            .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/engines/elegibilidade-credito/publish")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "expectedDraftVersion": 1 }
                    """))
            .andExpect(status().isUnprocessableContent())
            .andExpect(jsonPath("$.code").value("RN-006"));

        // Salva rascunho válido (version = 2)
        mockMvc.perform(put("/api/v1/engines/elegibilidade-credito/draft")
                .header("X-Actor-Id", "ana.credito")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "hitPolicy": "PRIORITY",
                      "rules": [
                        {
                          "id": "regra-score-750",
                          "order": 0,
                          "priority": 100,
                          "description": "Corte 750",
                          "enabled": true,
                          "conditions": [{ "field": "scoreCredito", "operator": "GREATER_OR_EQUAL", "value": 750 }],
                          "outputs": { "aprovado": true, "motivo": "APROVADO_750" }
                        }
                      ],
                      "defaultOutput": { "aprovado": false, "motivo": "REPROVADO_V1" },
                      "version": 1
                    }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.version").value(2));

        // CT-01: Publica v1 com Idempotency-Key + X-Correlation-Id
        String idempKey = "pub-v1-" + UUID.randomUUID();
        String corrId = "corr-pub-v1";
        String pub1Body = mockMvc.perform(post("/api/v1/engines/elegibilidade-credito/publish")
                .header("Idempotency-Key", idempKey)
                .header("X-Actor-Id", "ana.credito")
                .header("X-Correlation-Id", corrId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "expectedDraftVersion": 2, "releaseNotes": "Versão inicial PF" }
                    """))
            .andExpect(status().isCreated())
            .andExpect(header().string("Location", "/api/v1/engines/elegibilidade-credito/versions/1"))
            .andExpect(jsonPath("$.versionNumber").value(1))
            .andExpect(jsonPath("$.publicationStatus").value("SENT"))
            .andExpect(jsonPath("$.publishedBy").value("ana.credito"))
            .andReturn().getResponse().getContentAsString();

        JsonNode pub1Json = jsonMapper.readTree(pub1Body);
        String v1Checksum = pub1Json.path("checksumSha256").asText();
        assertThat(v1Checksum).matches("[0-9a-f]{64}");

        // Confirma estado no MongoDB após v1
        EngineDocument engineAfterV1 = engineRepository.findByEngineKey("elegibilidade-credito").orElseThrow();
        assertThat(engineAfterV1.getLatestPublishedVersion()).isEqualTo(1);
        assertThat(engineAfterV1.getPublishedVersionSequence()).isEqualTo(1);
        RuleDraftDocument draftAfterV1 = draftRepository.findByEngineKey("elegibilidade-credito").orElseThrow();
        assertThat(draftAfterV1.getBasedOnVersion()).isEqualTo(1);

        // CT-05: Replay com mesmo Idempotency-Key -> 200 OK e não incrementa versão
        mockMvc.perform(post("/api/v1/engines/elegibilidade-credito/publish")
                .header("Idempotency-Key", idempKey)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "expectedDraftVersion": 2, "releaseNotes": "Versão inicial PF" }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.versionNumber").value(1))
            .andExpect(jsonPath("$.checksumSha256").value(v1Checksum));

        // CT-05: Conflito de idempotência -> 409 IDEMPOTENCY_CONFLICT
        mockMvc.perform(post("/api/v1/engines/elegibilidade-credito/publish")
                .header("Idempotency-Key", idempKey)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "expectedDraftVersion": 2, "releaseNotes": "Nota alterada" }
                    """))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("IDEMPOTENCY_CONFLICT"));

        // CT-05: Conflito otimista no draft -> 409 OPTIMISTIC_LOCK_CONFLICT
        mockMvc.perform(post("/api/v1/engines/elegibilidade-credito/publish")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "expectedDraftVersion": 99, "releaseNotes": "Stale" }
                    """))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("OPTIMISTIC_LOCK_CONFLICT"));

        // Verifica que o evento v1 chegou ao tópico Kafka real com key e headers corretos
        List<ConsumerRecord<String, String>> consumed = pollKafkaRecords(1);
        ConsumerRecord<String, String> v1EventRecord = consumed.getFirst();
        assertThat(v1EventRecord.key()).isEqualTo("elegibilidade-credito");
        assertThat(kafkaHeader(v1EventRecord, "eventType")).isEqualTo("plataforma-decisao.rules.published");
        assertThat(kafkaHeader(v1EventRecord, "correlationId")).isEqualTo(corrId);
        assertThat(kafkaHeader(v1EventRecord, "engineKey")).isEqualTo("elegibilidade-credito");
        assertThat(kafkaHeader(v1EventRecord, "contentType")).isEqualTo("application/json");
        JsonNode eventJson = jsonMapper.readTree(v1EventRecord.value());
        assertThat(eventJson.path("payload").path("versionNumber").asInt()).isEqualTo(1);
        assertThat(eventJson.path("payload").path("checksumSha256").asText()).isEqualTo(v1Checksum);

        // Atualiza rascunho (corte 800, draft version passa a 3) e valida que Sandbox target=PUBLISHED v1 ainda usa v1!
        mockMvc.perform(put("/api/v1/engines/elegibilidade-credito/draft")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "hitPolicy": "PRIORITY",
                      "rules": [
                        {
                          "id": "regra-score-800",
                          "order": 0,
                          "priority": 100,
                          "description": "Corte 800",
                          "enabled": true,
                          "conditions": [{ "field": "scoreCredito", "operator": "GREATER_OR_EQUAL", "value": 800 }],
                          "outputs": { "aprovado": true, "motivo": "APROVADO_800" }
                        }
                      ],
                      "defaultOutput": { "aprovado": false, "motivo": "REPROVADO_V2" },
                      "version": 2
                    }
                    """))
            .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/engines/elegibilidade-credito/simulate")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "target": "PUBLISHED",
                      "versionNumber": 1,
                      "input": { "scoreCredito": 760, "rendaMensal": 5000 }
                    }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.target").value("PUBLISHED"))
            .andExpect(jsonPath("$.ruleVersion").value(1))
            .andExpect(jsonPath("$.output.aprovado").value(true))
            .andExpect(jsonPath("$.output.motivo").value("APROVADO_750"));

        // CT-02: Publica v2 sequencialmente e verifica histórico decrescente + latest + /versions/1 + 405
        mockMvc.perform(post("/api/v1/engines/elegibilidade-credito/publish")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "expectedDraftVersion": 3, "releaseNotes": "Corte para 800" }
                    """))
            .andExpect(status().isCreated())
            .andExpect(header().string("Location", "/api/v1/engines/elegibilidade-credito/versions/2"))
            .andExpect(jsonPath("$.versionNumber").value(2));

        mockMvc.perform(get("/api/v1/engines/elegibilidade-credito/versions"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalElements").value(2))
            .andExpect(jsonPath("$.items[0].versionNumber").value(2))
            .andExpect(jsonPath("$.items[1].versionNumber").value(1));

        mockMvc.perform(get("/api/v1/engines/elegibilidade-credito/versions/latest"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.versionNumber").value(2));

        mockMvc.perform(get("/api/v1/engines/elegibilidade-credito/versions/1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.versionNumber").value(1))
            .andExpect(jsonPath("$.checksumSha256").value(v1Checksum));

        // Atualiza metadados do motor e garante preservação de publishedVersionSequence via $inc seguinte (v3)
        mockMvc.perform(put("/api/v1/engines/elegibilidade-credito")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "name": "Elegibilidade Crédito PF Atualizado",
                      "description": "Descrição editada",
                      "inputFields": [
                        { "name": "scoreCredito", "type": "NUMBER", "required": true, "description": "Score 0-1000" },
                        { "name": "rendaMensal", "type": "NUMBER", "required": true, "description": "Renda PF" }
                      ],
                      "outputFields": [
                        { "name": "aprovado", "type": "BOOLEAN", "description": "Aprovado" },
                        { "name": "motivo", "type": "STRING", "description": "Motivo" }
                      ],
                      "version": %d
                    }
                    """.formatted(engineAfterV1.getVersion())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.latestPublishedVersion").value(2));

        mockMvc.perform(post("/api/v1/engines/elegibilidade-credito/publish")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "expectedDraftVersion": 3, "releaseNotes": "v3 após update de motor" }
                    """))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.versionNumber").value(3));

        // CT-04: Imutabilidade 405 Method Not Allowed
        mockMvc.perform(put("/api/v1/engines/elegibilidade-credito/versions/1").contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isMethodNotAllowed());
        mockMvc.perform(patch("/api/v1/engines/elegibilidade-credito/versions/1").contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isMethodNotAllowed());
        mockMvc.perform(delete("/api/v1/engines/elegibilidade-credito/versions/1"))
            .andExpect(status().isMethodNotAllowed());
    }

    @Test
    @DisplayName("CT-06: deve persistir PENDING no Embedded Outbox quando Kafka estiver pausado e reenviar com mesmo eventId ao recuperar")
    void shouldPersistPendingWhenKafkaUnavailableAndRelayOnRecovery() throws Exception {
        mockMvc.perform(post("/api/v1/engines")
                .contentType(MediaType.APPLICATION_JSON)
                .content(CREATE_ENGINE_JSON))
            .andExpect(status().isCreated());

        mockMvc.perform(put("/api/v1/engines/elegibilidade-credito/draft")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "hitPolicy": "PRIORITY",
                      "rules": [
                        {
                          "id": "regra-outbox",
                          "order": 0,
                          "priority": 100,
                          "description": "Outbox test",
                          "enabled": true,
                          "conditions": [{ "field": "scoreCredito", "operator": "GREATER_OR_EQUAL", "value": 700 }],
                          "outputs": { "aprovado": true, "motivo": "APROVADO_OUTBOX" }
                        }
                      ],
                      "defaultOutput": { "aprovado": false, "motivo": "NEGADO" }
                    }
                    """))
            .andExpect(status().isOk());

        kafkaContainer.getDockerClient().pauseContainerCmd(kafkaContainer.getContainerId()).exec();
        String snapshotId;
        String fixedEventId;
        try {
            String responseJson = mockMvc.perform(post("/api/v1/engines/elegibilidade-credito/publish")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        { "expectedDraftVersion": 0, "releaseNotes": "Publicação durante indisponibilidade Kafka" }
                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.versionNumber").value(1))
                .andExpect(jsonPath("$.publicationStatus").value("PENDING"))
                .andReturn().getResponse().getContentAsString();

            snapshotId = jsonMapper.readTree(responseJson).path("id").asText();
            RuleSnapshotDocument storedPending = snapshotRepository.findById(snapshotId).orElseThrow();
            assertThat(storedPending.getPublicationDispatch().getStatus()).isEqualTo("PENDING");
            assertThat(storedPending.getPublicationDispatch().getAttempts()).isEqualTo(1);
            fixedEventId = storedPending.getPublicationDispatch().getEventId();
        } finally {
            kafkaContainer.getDockerClient().unpauseContainerCmd(kafkaContainer.getContainerId()).exec();
        }

        // CT-06 (US-017): claim atômico impede dupla seleção enquanto lease de 30s estiver ativo
        var retryBefore = java.time.Instant.now().plusSeconds(60);
        var firstClaim = outboxPort.findPendingForRelay(retryBefore, 10);
        assertThat(firstClaim).extracting(s -> s.id()).containsExactly(snapshotId);
        RuleSnapshotDocument claimedDoc = snapshotRepository.findById(snapshotId).orElseThrow();
        assertThat(claimedDoc.getPublicationDispatch().getClaimUntil()).isNotNull();
        assertThat(claimedDoc.getPublicationDispatch().getClaimOwner()).isNotBlank();
        assertThat(outboxPort.findPendingForRelay(retryBefore, 10)).isEmpty();

        // markDispatchFailedAttempt libera o lease; markDispatchSent também limpa claimUntil/claimOwner
        outboxPort.markDispatchFailedAttempt(snapshotId, 2, java.time.Instant.now(), "retry-check", 5);
        RuleSnapshotDocument releasedAfterFail = snapshotRepository.findById(snapshotId).orElseThrow();
        assertThat(releasedAfterFail.getPublicationDispatch().getClaimUntil()).isNull();
        assertThat(releasedAfterFail.getPublicationDispatch().getClaimOwner()).isNull();

        // Aguarda relay recuperar e marcar como SENT reutilizando o mesmo eventId
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
            outboxRelay.relayPending();
            RuleSnapshotDocument updated = snapshotRepository.findById(snapshotId).orElseThrow();
            assertThat(updated.getPublicationDispatch().getStatus()).isEqualTo("SENT");
            assertThat(updated.getPublicationDispatch().getEventId()).isEqualTo(fixedEventId);
            assertThat(updated.getPublicationDispatch().getClaimUntil()).isNull();
            assertThat(updated.getPublicationDispatch().getClaimOwner()).isNull();
        });

        List<ConsumerRecord<String, String>> records = pollKafkaRecords(1);
        assertThat(records)
            .anySatisfy(record -> assertThat(kafkaHeader(record, "eventId")).isEqualTo(fixedEventId));
    }

    private List<ConsumerRecord<String, String>> pollKafkaRecords(int minimumCount) {
        Properties props = new Properties();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafkaContainer.getBootstrapServers());
        props.put(ConsumerConfig.GROUP_ID_CONFIG, "it-consumer-" + UUID.randomUUID());
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());

        List<ConsumerRecord<String, String>> collected = new ArrayList<>();
        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(props)) {
            consumer.subscribe(List.of(TOPIC));
            await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
                ConsumerRecords<String, String> batch = consumer.poll(Duration.ofMillis(300));
                for (ConsumerRecord<String, String> rec : batch) {
                    collected.add(rec);
                }
                assertThat(collected.size()).isGreaterThanOrEqualTo(minimumCount);
            });
        }
        return collected;
    }

    private static String kafkaHeader(ConsumerRecord<String, String> record, String key) {
        var hdr = record.headers().lastHeader(key);
        assertThat(hdr).isNotNull();
        return new String(hdr.value(), StandardCharsets.UTF_8);
    }
}
