package com.plataformadecisao.controlplane.topology;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.plataformadecisao.controlplane.topology.adapter.out.persistence.RuntimeInstanceDocument;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.IndexInfo;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.MediaType;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.springframework.kafka.test.utils.ContainerTestUtils;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.mongodb.MongoDBContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Integração ponta a ponta da topologia ({@code US-006} e {@code US-014}) com MongoDB 8 e Apache Kafka 4.2.2 reais.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
class TopologyControlPlaneIT {

    private static final String TOPIC = "plataforma-decisao.runtime.heartbeat.v1";
    private static final String TOPIC_DLT = "plataforma-decisao.runtime.heartbeat.v1-dlt";

    @ServiceConnection
    static MongoDBContainer mongoDBContainer = new MongoDBContainer("mongo:8");

    @ServiceConnection
    static KafkaContainer kafkaContainer = new KafkaContainer(DockerImageName.parse("apache/kafka:4.2.2"));

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private KafkaListenerEndpointRegistry kafkaRegistry;

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        mongoDBContainer.start();
        kafkaContainer.start();
        ensureTopicsExist();
        registry.add("app.topology.consumer.auto-startup", () -> "true");
        registry.add("app.analytics.consumer.auto-startup", () -> "false");
        registry.add("app.audit.consumer.auto-startup", () -> "false");
        registry.add("app.experiment.shadow-consumer.auto-startup", () -> "false");
        registry.add("app.topology.heartbeat-timeout-seconds", () -> "30");
        registry.add("app.topology.consumer.retry.initial-interval-ms", () -> "50");
        registry.add("app.topology.consumer.retry.max-attempts", () -> "1");
        registry.add("app.outbox.relay.enabled", () -> "false");
    }

    private static void ensureTopicsExist() {
        try (AdminClient admin = AdminClient.create(Map.of(
            AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG,
            kafkaContainer.getBootstrapServers()
        ))) {
            admin.createTopics(List.of(
                new NewTopic(TOPIC, 1, (short) 1),
                new NewTopic(TOPIC_DLT, 1, (short) 1)
            )).all().get();
        } catch (Exception ex) {
            throw new IllegalStateException("Falha ao criar tópicos de heartbeat para TopologyControlPlaneIT.", ex);
        }
    }

    @BeforeEach
    void cleanDatabaseAndWaitListener() {
        mongoTemplate.remove(new Query(), "runtime_instances");
        mongoTemplate.remove(new Query(), "engines");
        mongoTemplate.remove(new Query(), "kie_engines");
        mongoTemplate.remove(new Query(), "rule_drafts");
        mongoTemplate.remove(new Query(), "rule_snapshots");
        for (MessageListenerContainer container : kafkaRegistry.getListenerContainers()) {
            if (container.isRunning()) {
                ContainerTestUtils.waitForAssignment(container, 1);
            }
        }
    }

    @Test
    void shouldVerifyCompositeIndexesNonCollisionMonotonicUpsertsFiltersAndDlt() throws Exception {
        List<IndexInfo> indexes = mongoTemplate.indexOps(RuntimeInstanceDocument.class).getIndexInfo();
        assertThat(indexes).extracting(IndexInfo::getName).contains(
            "idx_runtime_instances_type_engine_instance_unique",
            "idx_runtime_instances_type_engine_heartbeat_desc",
            "idx_runtime_instances_ttl_24h"
        );
        IndexInfo ttlIndex = indexes.stream()
            .filter(i -> "idx_runtime_instances_ttl_24h".equals(i.getName()))
            .findFirst()
            .orElseThrow();
        assertThat(ttlIndex.getExpireAfter()).contains(Duration.ofSeconds(86400));

        // Cadastra motores homônimos (NATIVE e APACHE_KIE_DMN) para provar não-colisão (RN-016)
        mockMvc.perform(post("/api/v1/engines")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "engineKey": "motor-compartilhado",
                      "name": "Motor Nativo Compartilhado",
                      "description": "Motor IT US-014",
                      "inputFields": [{"name": "score", "type": "NUMBER", "required": true}],
                      "outputFields": [{"name": "aprovado", "type": "BOOLEAN"}]
                    }
                    """))
            .andExpect(status().isCreated());

        mockMvc.perform(put("/api/v1/engines/motor-compartilhado/draft")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "ruleType": "DECISION_TABLE",
                      "hitPolicy": "PRIORITY",
                      "rules": [{
                        "id": "r1",
                        "priority": 10,
                        "enabled": true,
                        "conditions": [{"field": "score", "operator": "GREATER_OR_EQUAL", "value": 700}],
                        "outputs": {"aprovado": true}
                      }],
                      "defaultOutput": {"aprovado": false},
                      "version": null
                    }
                    """))
            .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/engines/motor-compartilhado/publish")
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"expectedDraftVersion\":0,\"releaseNotes\":\"v1 IT\"}"))
            .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/kie-engines")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "engineKey": "motor-compartilhado",
                      "name": "Motor DMN Compartilhado",
                      "description": "Motor DMN homônimo IT US-014",
                      "modelNamespace": "https://plataforma-decisao.local/dmn/motor-compartilhado",
                      "modelName": "MotorCompartilhadoDRD"
                    }
                    """))
            .andExpect(status().isCreated());

        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        Instant tRecent = now.minusSeconds(5);
        Instant tOlder = now.minusSeconds(25);
        Instant tNewest = now.minusSeconds(1);

        try (
            KafkaProducer<String, String> producer = createProducer();
            KafkaConsumer<String, String> dltConsumer = createDltConsumer()
        ) {
            dltConsumer.subscribe(List.of(TOPIC_DLT));
            dltConsumer.poll(Duration.ofMillis(200));

            // Heartbeat legado SEM engineType -> default NATIVE
            producer.send(new ProducerRecord<>(TOPIC, "motor-compartilhado:replica-1",
                heartbeatJson(null, "motor-compartilhado", "replica-1", 1, tRecent, 45L, "RUNNING", "k8s-node-1"))).get();

            // Heartbeat APACHE_KIE_DMN com MESMO engineKey e instanceId -> NÃO colide!
            producer.send(new ProducerRecord<>(TOPIC, "APACHE_KIE_DMN:motor-compartilhado:replica-1",
                heartbeatJson("APACHE_KIE_DMN", "motor-compartilhado", "replica-1", 2, tRecent, 120L, "RUNNING", "k8s-node-dmn-1"))).get();

            await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
                RuntimeInstanceDocument nativeDoc = mongoTemplate.findById(
                    "NATIVE:motor-compartilhado:replica-1", RuntimeInstanceDocument.class
                );
                RuntimeInstanceDocument kieDoc = mongoTemplate.findById(
                    "APACHE_KIE_DMN:motor-compartilhado:replica-1", RuntimeInstanceDocument.class
                );
                assertThat(nativeDoc).isNotNull();
                assertThat(nativeDoc.getEngineType()).isEqualTo("NATIVE");
                assertThat(nativeDoc.getActiveVersion()).isEqualTo(1);
                assertThat(kieDoc).isNotNull();
                assertThat(kieDoc.getEngineType()).isEqualTo("APACHE_KIE_DMN");
                assertThat(kieDoc.getActiveVersion()).isEqualTo(2);
            });

            // Evento atrasado não sobrescreve
            producer.send(new ProducerRecord<>(TOPIC, "NATIVE:motor-compartilhado:replica-1",
                heartbeatJson("NATIVE", "motor-compartilhado", "replica-1", null, tOlder, 1L, "RUNNING", "k8s-node-1"))).get();

            // Réplica OFFLINE + OUT_OF_SYNC no motor nativo (mesmo reportando 999, OFFLINE exibe 0) + atualização mais nova
            producer.send(new ProducerRecord<>(TOPIC, "NATIVE:motor-compartilhado:replica-2",
                heartbeatJson("NATIVE", "motor-compartilhado", "replica-2", null, now.minusSeconds(45), 999L, "RUNNING", "k8s-node-2"))).get();
            producer.send(new ProducerRecord<>(TOPIC, "NATIVE:motor-compartilhado:replica-1",
                heartbeatJson("NATIVE", "motor-compartilhado", "replica-1", 1, tNewest, 80L, "RUNNING", "k8s-node-1"))).get();

            await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
                RuntimeInstanceDocument doc1 = mongoTemplate.findById(
                    "NATIVE:motor-compartilhado:replica-1", RuntimeInstanceDocument.class
                );
                assertThat(doc1).isNotNull();
                assertThat(doc1.getLastHeartbeatAt()).isEqualTo(tNewest);
                assertThat(doc1.getActiveVersion()).isEqualTo(1);
                assertThat(mongoTemplate.findAll(RuntimeInstanceDocument.class)).hasSize(3);
            });

            // Consultas segregadas e filtro por engineType
            mockMvc.perform(get("/api/v1/topology"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalEngines").value(2))
                .andExpect(jsonPath("$.totalOnlineInstances").value(2))
                .andExpect(jsonPath("$.totalOfflineInstances").value(1))
                .andExpect(jsonPath("$.totalExecutionsLastMinute").value(200));

            mockMvc.perform(get("/api/v1/topology").param("engineType", "APACHE_KIE_DMN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalEngines").value(1))
                .andExpect(jsonPath("$.totalExecutionsLastMinute").value(120))
                .andExpect(jsonPath("$.engines[0].engineType").value("APACHE_KIE_DMN"))
                .andExpect(jsonPath("$.engines[0].totalExecutionsLastMinute").value(120))
                .andExpect(jsonPath("$.engines[0].instances[0].instanceId").value("replica-1"))
                .andExpect(jsonPath("$.engines[0].instances[0].executionsLastMinute").value(120))
                .andExpect(jsonPath("$.engines[0].instances[0].nodeName").value("k8s-node-dmn-1"));

            mockMvc.perform(get("/api/v1/engines/motor-compartilhado/instances"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.engineType").value("NATIVE"))
                .andExpect(jsonPath("$.onlineCount").value(1))
                .andExpect(jsonPath("$.offlineCount").value(1))
                .andExpect(jsonPath("$.outOfSyncCount").value(1))
                .andExpect(jsonPath("$.totalExecutionsLastMinute").value(80));

            // SHUTDOWN atrasado é ignorado; SHUTDOWN recente remove instância monotonicamente (US-017)
            producer.send(new ProducerRecord<>(TOPIC, "APACHE_KIE_DMN:motor-compartilhado:replica-1",
                heartbeatJson("APACHE_KIE_DMN", "motor-compartilhado", "replica-1", 2, tOlder, 0L, "SHUTDOWN", "k8s-node-dmn-1"))).get();
            Thread.sleep(400);
            assertThat(mongoTemplate.findById("APACHE_KIE_DMN:motor-compartilhado:replica-1", RuntimeInstanceDocument.class))
                .isNotNull();

            producer.send(new ProducerRecord<>(TOPIC, "APACHE_KIE_DMN:motor-compartilhado:replica-1",
                heartbeatJson("APACHE_KIE_DMN", "motor-compartilhado", "replica-1", 2, tNewest, 0L, "SHUTDOWN", "k8s-node-dmn-1"))).get();
            await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertThat(mongoTemplate.findById("APACHE_KIE_DMN:motor-compartilhado:replica-1", RuntimeInstanceDocument.class))
                    .isNull()
            );

            mockMvc.perform(get("/api/v1/kie-engines/motor-compartilhado/instances"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.engineType").value("APACHE_KIE_DMN"))
                .andExpect(jsonPath("$.onlineCount").value(0))
                .andExpect(jsonPath("$.offlineCount").value(0))
                .andExpect(jsonPath("$.totalExecutionsLastMinute").value(0));

            mockMvc.perform(get("/api/v1/kie-engines/inexistente/instances"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("KIE_ENGINE_NOT_FOUND"));

            // DLT: JSON corrompido, engineKey inválido, engineType inválido, executionsLastMinute negativo e lifecycleState inválido
            producer.send(new ProducerRecord<>(TOPIC, "bad-key", "{corrupted-heartbeat-json")).get();
            producer.send(new ProducerRecord<>(TOPIC, "Chave_Invalida:bad-1",
                heartbeatJson("NATIVE", "Chave_Invalida", "bad-1", 1, Instant.now()))).get();
            producer.send(new ProducerRecord<>(TOPIC, "BAD:motor-compartilhado:bad-2",
                heartbeatJson("TIPO_INVALIDO", "motor-compartilhado", "bad-2", 1, Instant.now()))).get();
            producer.send(new ProducerRecord<>(TOPIC, "NEG:motor-compartilhado:bad-3",
                heartbeatJson("NATIVE", "motor-compartilhado", "bad-3", 1, Instant.now(), -1L, "RUNNING", null))).get();
            producer.send(new ProducerRecord<>(TOPIC, "LIFE:motor-compartilhado:bad-4",
                heartbeatJson("NATIVE", "motor-compartilhado", "bad-4", 1, Instant.now(), 0L, "DESCONHECIDO", null))).get();

            int[] dltSeen = {0};
            await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
                ConsumerRecords<String, String> records = dltConsumer.poll(Duration.ofMillis(250));
                for (ConsumerRecord<String, String> ignored : records) {
                    dltSeen[0]++;
                }
                assertThat(dltSeen[0]).isGreaterThanOrEqualTo(5);
            });
        }
    }

    private static String heartbeatJson(
        String engineType,
        String engineKey,
        String instanceId,
        Integer activeVersion,
        Instant timestamp
    ) {
        return heartbeatJson(engineType, engineKey, instanceId, activeVersion, timestamp, 0L, "RUNNING", null);
    }

    private static String heartbeatJson(
        String engineType,
        String engineKey,
        String instanceId,
        Integer activeVersion,
        Instant timestamp,
        long executionsLastMinute,
        String lifecycleState,
        String nodeName
    ) {
        String typeField = engineType == null ? "" : "\"engineType\": \"%s\",".formatted(engineType);
        String nodeField = nodeName == null ? "" : "\"nodeName\": \"%s\",".formatted(nodeName);
        return """
            {
              "eventId": "%s",
              "eventType": "plataforma-decisao.runtime.heartbeat",
              "eventVersion": "1.0",
              "occurredAt": "%s",
              "source": "engine-runtime",
              "correlationId": "%s-hb",
              "aggregateId": "%s",
              "payload": {
                %s
                %s
                "engineKey": "%s",
                "instanceId": "%s",
                "activeVersion": %s,
                "executionsLastMinute": %d,
                "lifecycleState": "%s",
                "startedAt": "%s",
                "timestamp": "%s",
                "hostAddress": "172.18.0.10"
              }
            }
            """.formatted(
                UUID.randomUUID(),
                timestamp.toString(),
                instanceId,
                instanceId,
                typeField,
                nodeField,
                engineKey,
                instanceId,
                activeVersion == null ? "null" : activeVersion.toString(),
                executionsLastMinute,
                lifecycleState,
                timestamp.minusSeconds(60).toString(),
                timestamp.toString()
            );
    }

    private static KafkaProducer<String, String> createProducer() {
        Properties props = new Properties();
        props.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, kafkaContainer.getBootstrapServers());
        props.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName());
        props.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName());
        return new KafkaProducer<>(props);
    }

    private static KafkaConsumer<String, String> createDltConsumer() {
        Properties props = new Properties();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafkaContainer.getBootstrapServers());
        props.put(ConsumerConfig.GROUP_ID_CONFIG, "it-hb-dlt-" + UUID.randomUUID());
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        return new KafkaConsumer<>(props);
    }
}
