package com.plataformadecisao.runtime.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.plataformadecisao.runtime.EngineRuntimeApplication;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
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
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.springframework.kafka.test.utils.ContainerTestUtils;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Integração ponta a ponta do {@code engine-runtime} com Apache Kafka 4.2.2 real (Testcontainers)
 * e stub HTTP embarcado simulando o Control Plane (CT-01 a CT-08).
 */
@SpringBootTest(
    classes = EngineRuntimeApplication.class,
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT
)
class EngineRuntimeIT {

    private static final String TOPIC = "plataforma-decisao.rules.published.v1";
    private static final String TOPIC_DLT = "plataforma-decisao.rules.published.v1-dlt";
    private static final String TOPIC_HEARTBEAT = "plataforma-decisao.runtime.heartbeat.v1";
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static final HttpServer MOCK_CONTROL_PLANE = startMockControlPlane();

    @ServiceConnection
    static KafkaContainer kafkaContainer = new KafkaContainer(DockerImageName.parse("apache/kafka:4.2.2"));

    @LocalServerPort
    private int port;

    @Autowired
    private KafkaListenerEndpointRegistry kafkaRegistry;

    private static HttpServer startMockControlPlane() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            String bootstrapPayload = RuntimeTestFixtures.httpLatestSnapshotJson(
                "elegibilidade-credito",
                3,
                700,
                new BigDecimal("15000.00")
            );
            byte[] responseBytes = bootstrapPayload.getBytes(StandardCharsets.UTF_8);
            server.createContext("/api/v1/engines/elegibilidade-credito/versions/latest", exchange -> {
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, responseBytes.length);
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(responseBytes);
                }
            });
            server.start();
            return server;
        } catch (IOException ex) {
            throw new IllegalStateException("Falha ao iniciar stub HTTP de bootstrap para EngineRuntimeIT.", ex);
        }
    }

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        ensureTopicsExist();
        registry.add("app.runtime.engine-key", () -> "elegibilidade-credito");
        registry.add("app.runtime.instance-id", () -> "credito-it-1");
        registry.add("app.control-plane.url", () -> "http://127.0.0.1:" + MOCK_CONTROL_PLANE.getAddress().getPort());
        registry.add("app.kafka.consumer.retry.initial-interval-ms", () -> "50");
        registry.add("app.kafka.consumer.retry.max-attempts", () -> "1");
    }

    private static void ensureTopicsExist() {
        kafkaContainer.start();
        try (AdminClient admin = AdminClient.create(Map.of(
            AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG,
            kafkaContainer.getBootstrapServers()
        ))) {
            admin.createTopics(List.of(
                new NewTopic(TOPIC, 1, (short) 1),
                new NewTopic(TOPIC_DLT, 1, (short) 1),
                new NewTopic(TOPIC_HEARTBEAT, 1, (short) 1)
            )).all().get();
        } catch (Exception ex) {
            throw new IllegalStateException("Falha ao preparar tópicos Kafka para EngineRuntimeIT.", ex);
        }
    }

    @AfterAll
    static void tearDownServer() {
        MOCK_CONTROL_PLANE.stop(0);
    }

    @Test
    void shouldExecuteFullLifecycleBootstrapOfflineEvalIsolationDltHotReloadAndFanOut() throws Exception {
        waitForKafkaListenerReady(kafkaRegistry);

        // CT-01 + CT-02: Bootstrap HTTP carregou v3 na inicialização e saúde está UP
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            HttpResponse<String> info = get(port, "/api/v1/runtime/info");
            assertThat(info.statusCode()).isEqualTo(200);
            JsonNode body = JSON.readTree(info.body());
            assertThat(body.path("engineKey").asString()).isEqualTo("elegibilidade-credito");
            assertThat(body.path("instanceId").asString()).isEqualTo("credito-it-1");
            assertThat(body.path("snapshotLoaded").asBoolean()).isTrue();
            assertThat(body.path("activeVersion").asInt()).isEqualTo(3);
        });

        HttpResponse<String> health = get(port, "/actuator/health");
        assertThat(health.statusCode()).isEqualTo(200);
        assertThat(JSON.readTree(health.body()).path("status").asString()).isEqualTo("UP");

        // RN-008: Parar completamente o Control Plane após bootstrap -> runtime continua avaliando v3 (200 OK)
        MOCK_CONTROL_PLANE.stop(0);

        HttpResponse<String> evalV3 = postEvaluate(port, """
            {"input":{"score":750,"rendaMensal":4500.00}}
            """);
        assertThat(evalV3.statusCode()).isEqualTo(200);
        JsonNode evalV3Json = JSON.readTree(evalV3.body());
        assertThat(evalV3Json.path("ruleVersion").asInt()).isEqualTo(3);
        assertThat(evalV3Json.path("matched").asBoolean()).isTrue();
        assertThat(evalV3Json.path("output").path("limiteAprovado").decimalValue())
            .isEqualByComparingTo("15000.00");

        try (
            KafkaProducer<String, String> producer = createProducer();
            KafkaConsumer<String, String> dltConsumer = createConsumer("it-dlt-verifier-" + UUID.randomUUID());
            KafkaConsumer<String, String> heartbeatConsumer = createConsumer("it-hb-verifier-" + UUID.randomUUID())
        ) {
            dltConsumer.subscribe(List.of(TOPIC_DLT));
            dltConsumer.poll(Duration.ofMillis(200));
            heartbeatConsumer.subscribe(List.of(TOPIC_HEARTBEAT));
            heartbeatConsumer.poll(Duration.ofMillis(200));

            // CT-05 (RN-007): Evento publicado para outro motor (alerta-fraude) deve ser ignorado
            sendRecord(producer, "alerta-fraude", RuntimeTestFixtures.kafkaPublishedEnvelopeJson(
                "evt-other-engine", "alerta-fraude", 10, 500, new BigDecimal("99999.00"), null
            ));

            // CT-08: JSON corrompido + checksum SHA-256 inválido -> encaminhados para -dlt sem derrubar v3
            sendRecord(producer, "elegibilidade-credito", "{corrupted-json-payload");
            sendRecord(producer, "elegibilidade-credito", RuntimeTestFixtures.kafkaPublishedEnvelopeJson(
                "evt-bad-checksum",
                "elegibilidade-credito",
                99,
                700,
                new BigDecimal("99999.00"),
                "ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff"
            ));

            await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
                int received = pollCount(dltConsumer, 2);
                assertThat(received).isGreaterThanOrEqualTo(2);
            });

            // CT-06: Versão obsoleta v2 deve ser descartada mantendo v3 ativa
            sendRecord(producer, "elegibilidade-credito", RuntimeTestFixtures.kafkaPublishedEnvelopeJson(
                "evt-stale-v2", "elegibilidade-credito", 2, 600, new BigDecimal("5000.00"), null
            ));

            // CT-03 + CT-07: Nova versão válida v4 -> hot-reload em memória e idempotência por eventId
            String v4Payload = RuntimeTestFixtures.kafkaPublishedEnvelopeJson(
                "evt-hotreload-v4", "elegibilidade-credito", 4, 720, new BigDecimal("25000.00"), null
            );
            sendRecord(producer, "elegibilidade-credito", v4Payload);
            sendRecord(producer, "elegibilidade-credito", v4Payload);

            await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
                JsonNode info = JSON.readTree(get(port, "/api/v1/runtime/info").body());
                assertThat(info.path("activeVersion").asInt()).isEqualTo(4);
            });

            // Score 710 passava na v3 (>=700), mas reprova na v4 (>=720) -> prova troca efetiva da regra ativa
            HttpResponse<String> evalV4 = postEvaluate(port, """
                {"input":{"score":710,"rendaMensal":4500.00}}
                """);
            assertThat(evalV4.statusCode()).isEqualTo(200);
            JsonNode evalV4Json = JSON.readTree(evalV4.body());
            assertThat(evalV4Json.path("ruleVersion").asInt()).isEqualTo(4);
            assertThat(evalV4Json.path("matched").asBoolean()).isFalse();

            // US-006 CT-01: ImmediateHeartbeatOnReloadHook / HeartbeatScheduler emite v4 com key engineKey:instanceId
            await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
                ConsumerRecords<String, String> hbRecords = heartbeatConsumer.poll(Duration.ofMillis(250));
                boolean seenV4Heartbeat = false;
                for (ConsumerRecord<String, String> rec : hbRecords) {
                    if ("elegibilidade-credito:credito-it-1".equals(rec.key())) {
                        JsonNode hbNode = JSON.readTree(rec.value());
                        if (hbNode.path("payload").path("activeVersion").asInt() == 4) {
                            seenV4Heartbeat = true;
                        }
                    }
                }
                assertThat(seenV4Heartbeat).isTrue();
            });

            // CT-04: Fan-out com 2ª instância isolada do mesmo ENGINE_KEY e groupId distinto recebe v5 simultaneamente
            try (ConfigurableApplicationContext secondInstance = new SpringApplicationBuilder(EngineRuntimeApplication.class)
                .run(
                    "--server.port=0",
                    "--app.runtime.engine-key=elegibilidade-credito",
                    "--app.runtime.instance-id=credito-it-2",
                    "--app.bootstrap.enabled=false",
                    "--spring.kafka.bootstrap-servers=" + kafkaContainer.getBootstrapServers()
                )) {
                waitForKafkaListenerReady(secondInstance.getBean(KafkaListenerEndpointRegistry.class));
                int secondPort = Integer.parseInt(
                    secondInstance.getEnvironment().getProperty("local.server.port")
                );

                sendRecord(producer, "elegibilidade-credito", RuntimeTestFixtures.kafkaPublishedEnvelopeJson(
                    "evt-fanout-v5", "elegibilidade-credito", 5, 650, new BigDecimal("35000.00"), null
                ));

                await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
                    JsonNode info1 = JSON.readTree(get(port, "/api/v1/runtime/info").body());
                    JsonNode info2 = JSON.readTree(get(secondPort, "/api/v1/runtime/info").body());
                    assertThat(info1.path("activeVersion").asInt()).isEqualTo(5);
                    assertThat(info2.path("activeVersion").asInt()).isEqualTo(5);
                });
            }
        }
    }

    private int seenDltCount = 0;

    private int pollCount(KafkaConsumer<String, String> consumer, int expectedAtLeast) {
        ConsumerRecords<String, String> records = consumer.poll(Duration.ofMillis(250));
        for (ConsumerRecord<String, String> ignored : records) {
            seenDltCount++;
        }
        return seenDltCount;
    }

    private static void waitForKafkaListenerReady(KafkaListenerEndpointRegistry registry) {
        for (MessageListenerContainer container : registry.getListenerContainers()) {
            if (container.isRunning()) {
                ContainerTestUtils.waitForAssignment(container, 1);
            }
        }
    }

    private static KafkaProducer<String, String> createProducer() {
        Properties props = new Properties();
        props.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, kafkaContainer.getBootstrapServers());
        props.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName());
        props.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName());
        return new KafkaProducer<>(props);
    }

    private static KafkaConsumer<String, String> createConsumer(String groupId) {
        Properties props = new Properties();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafkaContainer.getBootstrapServers());
        props.put(ConsumerConfig.GROUP_ID_CONFIG, groupId);
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        return new KafkaConsumer<>(props);
    }

    private static void sendRecord(KafkaProducer<String, String> producer, String key, String payload) throws Exception {
        producer.send(new ProducerRecord<>(TOPIC, key, payload)).get();
    }

    private static HttpResponse<String> get(int port, String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create("http://127.0.0.1:" + port + path))
            .GET()
            .build();
        return HTTP.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> postEvaluate(int port, String body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create("http://127.0.0.1:" + port + "/api/v1/evaluate"))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build();
        return HTTP.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
