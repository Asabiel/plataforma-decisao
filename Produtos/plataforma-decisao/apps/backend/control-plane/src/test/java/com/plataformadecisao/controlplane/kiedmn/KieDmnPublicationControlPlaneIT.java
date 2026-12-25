package com.plataformadecisao.controlplane.kiedmn;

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

import com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence.KieDmnDraftDocument;
import com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence.KieDmnSnapshotDocument;
import com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence.KieEngineDocument;
import com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence.SpringDataKieDmnDraftRepository;
import com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence.SpringDataKieDmnSnapshotRepository;
import com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence.SpringDataKieEngineRepository;
import com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence.SpringDataKieIdempotencyKeyRepository;
import com.plataformadecisao.controlplane.kiedmn.application.service.KieDmnPublicationOutboxRelay;
import com.plataformadecisao.core.publication.DmnSnapshotChecksum;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
 * Integração ponta a ponta da US-012 (Publicação imutável DMN, Embedded Outbox, Sandbox PUBLISHED e Kafka 4.2.2)
 * utilizando MongoDB 8 e Apache Kafka reais via Testcontainers.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Testcontainers
class KieDmnPublicationControlPlaneIT {

    private static final String TOPIC = "plataforma-decisao.kie.rules.published.v1";
    private static final String ENGINE_KEY = "credito-pub-dmn";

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
        registry.add("spring.kafka.producer.properties.delivery.timeout.ms", () -> "1500");
        registry.add("app.topology.consumer.auto-startup", () -> "false");
        registry.add("app.audit.consumer.auto-startup", () -> "false");
        registry.add("app.experiment.shadow-consumer.auto-startup", () -> "false");
    }

    private static String dmnXmlWithCutoff(int cutoff) {
        return """
            <?xml version="1.0" encoding="UTF-8"?>
            <dmn:definitions xmlns="https://www.omg.org/spec/DMN/20230324/MODEL/"
                             xmlns:dmn="https://www.omg.org/spec/DMN/20230324/MODEL/"
                             xmlns:feel="https://www.omg.org/spec/DMN/20230324/FEEL/"
                             id="_def_pub"
                             name="CreditoPubDRD"
                             namespace="https://plataforma-decisao.local/dmn/credito-pub-dmn"
                             expressionLanguage="https://www.omg.org/spec/DMN/20230324/FEEL/"
                             typeLanguage="https://www.omg.org/spec/DMN/20230324/FEEL/">
              <dmn:inputData id="_in_score" name="score">
                <dmn:variable id="_var_score" name="score" typeRef="number"/>
              </dmn:inputData>
              <dmn:decision id="_dec_class" name="Classificacao">
                <dmn:variable id="_var_class" name="Classificacao" typeRef="string"/>
                <dmn:informationRequirement id="_ir_1"><dmn:requiredInput href="#_in_score"/></dmn:informationRequirement>
                <dmn:decisionTable id="_dt_class" hitPolicy="FIRST" outputLabel="Classificacao">
                  <dmn:input id="_c_s">
                    <dmn:inputExpression id="_ie_s" typeRef="number"><dmn:text>score</dmn:text></dmn:inputExpression>
                  </dmn:input>
                  <dmn:output id="_o_c" typeRef="string"/>
                  <dmn:rule id="_r1">
                    <dmn:inputEntry id="_ie1"><dmn:text>&gt;= %d</dmn:text></dmn:inputEntry>
                    <dmn:outputEntry id="_oe1"><dmn:text>"APROVADO"</dmn:text></dmn:outputEntry>
                  </dmn:rule>
                  <dmn:rule id="_r2">
                    <dmn:inputEntry id="_ie2"><dmn:text>-</dmn:text></dmn:inputEntry>
                    <dmn:outputEntry id="_oe2"><dmn:text>"REPROVADO"</dmn:text></dmn:outputEntry>
                  </dmn:rule>
                </dmn:decisionTable>
              </dmn:decision>
            </dmn:definitions>
            """.formatted(cutoff);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private SpringDataKieEngineRepository engineRepository;

    @Autowired
    private SpringDataKieDmnDraftRepository draftRepository;

    @Autowired
    private SpringDataKieDmnSnapshotRepository snapshotRepository;

    @Autowired
    private SpringDataKieIdempotencyKeyRepository idempotencyKeyRepository;

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private KieDmnPublicationOutboxRelay outboxRelay;

    @Autowired
    private com.plataformadecisao.controlplane.kiedmn.domain.port.out.KiePublicationOutboxPort outboxPort;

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
    @DisplayName("CT-01..CT-08: deve publicar versões DMN, emitir Kafka dedicado, simular PUBLISHED, preservar sequência e isolar domínio nativo")
    void devePublicarSnapshotsDmnEmitirKafkaESimularPublished() throws Exception {
        List<String> snapshotIndexes = mongoTemplate.indexOps("kie_snapshots").getIndexInfo().stream()
            .map(IndexInfo::getName)
            .toList();
        assertThat(snapshotIndexes).contains(
            "idx_kie_snapshots_tenant_engine_version_unique",
            "idx_kie_snapshots_tenant_engine_version_desc",
            "idx_kie_snapshots_outbox_pending_claim"
        );
        List<String> idempIndexes = mongoTemplate.indexOps("kie_idempotency_keys").getIndexInfo().stream()
            .map(IndexInfo::getName)
            .toList();
        assertThat(idempIndexes).contains("idx_kie_idempotency_keys_ttl_24h");

        // Cadastra motor DMN segregado
        mockMvc.perform(post("/api/v1/kie-engines")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "engineKey": "credito-pub-dmn",
                      "name": "Motor Crédito Publicação IT",
                      "description": "Motor DMN IT US-012",
                      "modelNamespace": "https://plataforma-decisao.local/dmn/credito-pub-dmn",
                      "modelName": "CreditoPubDRD"
                    }
                    """))
            .andExpect(status().isCreated());

        // CT-03: sem rascunho -> 404 KIE_DRAFT_NOT_FOUND
        mockMvc.perform(post("/api/v1/kie-engines/credito-pub-dmn/publish")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "expectedDraftVersion": 0, "releaseNotes": "Sem rascunho" }
                    """))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("KIE_DRAFT_NOT_FOUND"));

        // Salva rascunho v0 (cutoff 700)
        String v1Xml = dmnXmlWithCutoff(700);
        String expectedV1Sha = DmnSnapshotChecksum.computeSha256(v1Xml);
        mockMvc.perform(put("/api/v1/kie-engines/credito-pub-dmn/draft")
                .header("X-Actor-Id", "ana.dmn")
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(Map.of("dmnXml", v1Xml))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.version").value(0));

        // CT-01: Publica v1 com Idempotency-Key e X-Correlation-Id
        String idempKey = "kie-pub-v1-" + UUID.randomUUID();
        String corrId = "corr-kie-v1";
        mockMvc.perform(post("/api/v1/kie-engines/credito-pub-dmn/publish")
                .header("Idempotency-Key", idempKey)
                .header("X-Actor-Id", "ana.dmn")
                .header("X-Correlation-Id", corrId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "expectedDraftVersion": 0, "releaseNotes": "Versão inicial DMN" }
                    """))
            .andExpect(status().isCreated())
            .andExpect(header().string("Location", "/api/v1/kie-engines/credito-pub-dmn/versions/1"))
            .andExpect(jsonPath("$.versionNumber").value(1))
            .andExpect(jsonPath("$.checksumSha256").value(expectedV1Sha))
            .andExpect(jsonPath("$.publishedBy").value("ana.dmn"))
            .andExpect(jsonPath("$.publicationDispatch.status").value("SENT"));

        KieEngineDocument engineAfterV1 = engineRepository.findByEngineKey(ENGINE_KEY).orElseThrow();
        assertThat(engineAfterV1.getLatestPublishedVersion()).isEqualTo(1);
        assertThat(engineAfterV1.getPublishedVersionSequence()).isEqualTo(1);
        KieDmnDraftDocument draftAfterV1 = draftRepository.findByEngineKey(ENGINE_KEY).orElseThrow();
        assertThat(draftAfterV1.getBasedOnVersion()).isEqualTo(1);

        // CT-02: Replay idempotente -> 200 OK
        mockMvc.perform(post("/api/v1/kie-engines/credito-pub-dmn/publish")
                .header("Idempotency-Key", idempKey)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "expectedDraftVersion": 0, "releaseNotes": "Versão inicial DMN" }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.versionNumber").value(1))
            .andExpect(jsonPath("$.checksumSha256").value(expectedV1Sha));

        // CT-02: Conflito Idempotency-Key -> 409 IDEMPOTENCY_CONFLICT
        mockMvc.perform(post("/api/v1/kie-engines/credito-pub-dmn/publish")
                .header("Idempotency-Key", idempKey)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "expectedDraftVersion": 0, "releaseNotes": "Notas divergentes" }
                    """))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("IDEMPOTENCY_CONFLICT"));

        // CT-02: Conflito lock otimista -> 409 KIE_DRAFT_CONCURRENCY_CONFLICT
        mockMvc.perform(post("/api/v1/kie-engines/credito-pub-dmn/publish")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "expectedDraftVersion": 99 }
                    """))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("KIE_DRAFT_CONCURRENCY_CONFLICT"));

        // Verifica evento no tópico Kafka dedicado DMN
        List<ConsumerRecord<String, String>> records = pollKafkaRecords(1);
        ConsumerRecord<String, String> v1Record = records.getFirst();
        assertThat(v1Record.key()).isEqualTo(ENGINE_KEY);
        assertThat(kafkaHeader(v1Record, "eventType")).isEqualTo("plataforma-decisao.kie.rules.published");
        assertThat(kafkaHeader(v1Record, "engineType")).isEqualTo("APACHE_KIE_DMN");
        assertThat(kafkaHeader(v1Record, "correlationId")).isEqualTo(corrId);
        JsonNode eventJson = jsonMapper.readTree(v1Record.value());
        assertThat(eventJson.path("payload").path("versionNumber").asInt()).isEqualTo(1);
        assertThat(eventJson.path("payload").path("checksumSha256").asText()).isEqualTo(expectedV1Sha);
        assertThat(eventJson.path("payload").path("dmnXml").asText()).contains("&gt;= 700");

        // CT-06: Atualiza draft para cutoff 850 (draft v1), valida Sandbox PUBLISHED v1 ainda aprova score=760!
        String v2Xml = dmnXmlWithCutoff(850);
        mockMvc.perform(put("/api/v1/kie-engines/credito-pub-dmn/draft")
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(Map.of("dmnXml", v2Xml, "version", 0))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.version").value(1));

        mockMvc.perform(post("/api/v1/kie-engines/credito-pub-dmn/simulate")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "target": "PUBLISHED",
                      "versionNumber": 1,
                      "input": { "score": 760 }
                    }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.target").value("PUBLISHED"))
            .andExpect(jsonPath("$.ruleVersion").value(1))
            .andExpect(jsonPath("$.outputs.Classificacao").value("APROVADO"));

        // CT-04: Publica v2, consulta histórico decrescente (sem dmnXml), /latest e /versions/1
        mockMvc.perform(post("/api/v1/kie-engines/credito-pub-dmn/publish")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "expectedDraftVersion": 1, "releaseNotes": "Corte ajustado para 850" }
                    """))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.versionNumber").value(2));

        mockMvc.perform(get("/api/v1/kie-engines/credito-pub-dmn/versions?page=0&size=10"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalElements").value(2))
            .andExpect(jsonPath("$.items[0].versionNumber").value(2))
            .andExpect(jsonPath("$.items[0].dmnXml").doesNotExist())
            .andExpect(jsonPath("$.items[1].versionNumber").value(1));

        mockMvc.perform(get("/api/v1/kie-engines/credito-pub-dmn/versions/latest"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.versionNumber").value(2));

        mockMvc.perform(get("/api/v1/kie-engines/credito-pub-dmn/versions/1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.versionNumber").value(1))
            .andExpect(jsonPath("$.checksumSha256").value(expectedV1Sha));

        // CT-06: Edita metadados do motor DMN e garante preservação da sequência (v3)
        mockMvc.perform(put("/api/v1/kie-engines/credito-pub-dmn")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "name": "Motor Crédito DMN Editado",
                      "description": "Metadados atualizados",
                      "modelNamespace": "https://plataforma-decisao.local/dmn/credito-pub-dmn",
                      "modelName": "CreditoPubDRD",
                      "version": %d
                    }
                    """.formatted(engineAfterV1.getVersion())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.latestPublishedVersion").value(2));

        mockMvc.perform(post("/api/v1/kie-engines/credito-pub-dmn/publish")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "expectedDraftVersion": 1, "releaseNotes": "v3 após update de metadados" }
                    """))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.versionNumber").value(3));

        // CT-04: Imutabilidade 405
        mockMvc.perform(put("/api/v1/kie-engines/credito-pub-dmn/versions/1").contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isMethodNotAllowed());
        mockMvc.perform(patch("/api/v1/kie-engines/credito-pub-dmn/versions/1").contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isMethodNotAllowed());
        mockMvc.perform(delete("/api/v1/kie-engines/credito-pub-dmn/versions/1"))
            .andExpect(status().isMethodNotAllowed());

        // CT-08: Segregação total do domínio nativo
        assertThat(mongoTemplate.getCollection("engines").countDocuments()).isZero();
        assertThat(mongoTemplate.getCollection("rule_snapshots").countDocuments()).isZero();
        assertThat(mongoTemplate.getCollection("idempotency_keys").countDocuments()).isZero();
    }

    @Test
    @DisplayName("CT-05: deve persistir PENDING no Embedded Outbox com Kafka pausado e reenviar mantendo eventId ao recuperar")
    void devePersistirPendingEReenviarQuandoKafkaRecuperar() throws Exception {
        mockMvc.perform(post("/api/v1/kie-engines")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "engineKey": "credito-pub-dmn",
                      "name": "Motor Outbox DMN",
                      "modelNamespace": "https://plataforma-decisao.local/dmn/credito-pub-dmn",
                      "modelName": "CreditoPubDRD"
                    }
                    """))
            .andExpect(status().isCreated());

        mockMvc.perform(put("/api/v1/kie-engines/credito-pub-dmn/draft")
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(Map.of("dmnXml", dmnXmlWithCutoff(700)))))
            .andExpect(status().isOk());

        kafkaContainer.getDockerClient().pauseContainerCmd(kafkaContainer.getContainerId()).exec();
        String snapshotId;
        String fixedEventId;
        try {
            String responseJson = mockMvc.perform(post("/api/v1/kie-engines/credito-pub-dmn/publish")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        { "expectedDraftVersion": 0, "releaseNotes": "Publicação com Kafka pausado" }
                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.versionNumber").value(1))
                .andExpect(jsonPath("$.publicationDispatch.status").value("PENDING"))
                .andReturn().getResponse().getContentAsString();

            snapshotId = jsonMapper.readTree(responseJson).path("snapshotId").asText();
            KieDmnSnapshotDocument stored = snapshotRepository.findById(snapshotId).orElseThrow();
            assertThat(stored.getPublicationDispatch().getStatus()).isEqualTo("PENDING");
            assertThat(stored.getPublicationDispatch().getAttempts()).isEqualTo(1);
            fixedEventId = stored.getPublicationDispatch().getEventId();
        } finally {
            kafkaContainer.getDockerClient().unpauseContainerCmd(kafkaContainer.getContainerId()).exec();
        }

        // CT-06 (US-017): claim atômico impede dupla seleção no outbox DMN durante lease de 30s
        var retryBefore = java.time.Instant.now().plusSeconds(60);
        var firstClaim = outboxPort.findPendingForRelay(retryBefore, 10);
        assertThat(firstClaim).extracting(s -> s.id()).containsExactly(snapshotId);
        KieDmnSnapshotDocument claimedDoc = snapshotRepository.findById(snapshotId).orElseThrow();
        assertThat(claimedDoc.getPublicationDispatch().getClaimUntil()).isNotNull();
        assertThat(claimedDoc.getPublicationDispatch().getClaimOwner()).isNotBlank();
        assertThat(outboxPort.findPendingForRelay(retryBefore, 10)).isEmpty();

        outboxPort.markDispatchFailedAttempt(snapshotId, 2, java.time.Instant.now(), "retry-check", 5);
        KieDmnSnapshotDocument releasedAfterFail = snapshotRepository.findById(snapshotId).orElseThrow();
        assertThat(releasedAfterFail.getPublicationDispatch().getClaimUntil()).isNull();
        assertThat(releasedAfterFail.getPublicationDispatch().getClaimOwner()).isNull();

        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
            outboxRelay.relayPending();
            KieDmnSnapshotDocument updated = snapshotRepository.findById(snapshotId).orElseThrow();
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
        props.put(ConsumerConfig.GROUP_ID_CONFIG, "it-kie-pub-" + UUID.randomUUID());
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
