package com.plataformadecisao.kieruntime.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.plataformadecisao.kieruntime.KieEngineRuntimeApplication;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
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
import java.util.regex.Matcher;
import java.util.regex.Pattern;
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
 * Teste de integração ponta a ponta do {@code kie-engine-runtime} com Apache Kafka 4.2.2 real (Testcontainers)
 * e stub HTTP embarcado simulando o Control Plane DMN (CT-02 a CT-10).
 */
@SpringBootTest(
    classes = KieEngineRuntimeApplication.class,
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT
)
class KieEngineRuntimeIT {

    private static final String TOPIC = "plataforma-decisao.kie.rules.published.v1";
    private static final String TOPIC_DLT = "plataforma-decisao.kie.rules.published.v1-dlt";
    private static final String TOPIC_HEARTBEAT = "plataforma-decisao.runtime.heartbeat.v1";
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Pattern COMPILATION_COUNT_PATTERN = Pattern.compile(
        "plataforma_decisao_kie_compilation_duration_seconds_count\\{[^}]*}\\s+([0-9.]+)"
    );

    private static final HttpServer MOCK_CONTROL_PLANE = startMockControlPlane();

    @ServiceConnection
    static KafkaContainer kafkaContainer = new KafkaContainer(DockerImageName.parse("apache/kafka:4.2.2"));

    @LocalServerPort
    private int port;

    @Autowired
    private KafkaListenerEndpointRegistry kafkaRegistry;

    private int seenDltCount = 0;

    private static HttpServer startMockControlPlane() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            String bootstrapPayload = KieRuntimeTestFixtures.httpLatestSnapshotJson(
                KieRuntimeTestFixtures.ENGINE_KEY,
                1,
                700
            );
            byte[] responseBytes = bootstrapPayload.getBytes(StandardCharsets.UTF_8);
            server.createContext(
                "/api/v1/kie-engines/" + KieRuntimeTestFixtures.ENGINE_KEY + "/versions/latest",
                exchange -> {
                    exchange.getResponseHeaders().add("Content-Type", "application/json");
                    exchange.sendResponseHeaders(200, responseBytes.length);
                    try (OutputStream out = exchange.getResponseBody()) {
                        out.write(responseBytes);
                    }
                }
            );
            server.start();
            return server;
        } catch (IOException ex) {
            throw new IllegalStateException("Falha ao iniciar stub HTTP de bootstrap para KieEngineRuntimeIT.", ex);
        }
    }

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        ensureTopicsExist();
        registry.add("app.runtime.engine-key", () -> KieRuntimeTestFixtures.ENGINE_KEY);
        registry.add("app.runtime.instance-id", () -> "kie-it-1");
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
            throw new IllegalStateException("Falha ao preparar tópicos Kafka DMN para KieEngineRuntimeIT.", ex);
        }
    }

    @AfterAll
    static void tearDownServer() {
        MOCK_CONTROL_PLANE.stop(0);
    }

    @Test
    void shouldExecuteFullKieLifecycleBootstrapOfflinePrecompileDltHotReloadAndFanOut() throws Exception {
        waitForKafkaListenerReady(kafkaRegistry);

        // CT-03: Bootstrap HTTP pré-compilou v1
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
            HttpResponse<String> info = get(port, "/api/v1/runtime/info");
            assertThat(info.statusCode()).isEqualTo(200);
            JsonNode body = JSON.readTree(info.body());
            assertThat(body.path("engineKey").asString()).isEqualTo(KieRuntimeTestFixtures.ENGINE_KEY);
            assertThat(body.path("engineType").asString()).isEqualTo("APACHE_KIE_DMN");
            assertThat(body.path("instanceId").asString()).isEqualTo("kie-it-1");
            assertThat(body.path("snapshotLoaded").asBoolean()).isTrue();
            assertThat(body.path("activeVersion").asInt()).isEqualTo(1);
            assertThat(body.path("decisionCount").asInt()).isEqualTo(3);
            assertThat(body.path("compilationTimeMs").asDouble()).isPositive();
        });

        HttpResponse<String> health = get(port, "/actuator/health");
        assertThat(health.statusCode()).isEqualTo(200);
        assertThat(JSON.readTree(health.body()).path("status").asString()).isEqualTo("UP");

        // CT-05 (RN-008): Desliga Control Plane após carga inicial -> avaliação continua 200 OK
        MOCK_CONTROL_PLANE.stop(0);

        // CT-04 (RN-015): Avaliações completas e filtradas sem nova compilação
        HttpResponse<String> evalFull = postEvaluate(port, """
            {"input":{"idade":30,"renda":7500,"dataReferencia":"2026-12-21"}}
            """);
        assertThat(evalFull.statusCode()).isEqualTo(200);
        JsonNode evalFullJson = JSON.readTree(evalFull.body());
        assertThat(evalFullJson.path("engineType").asString()).isEqualTo("APACHE_KIE_DMN");
        assertThat(evalFullJson.path("ruleVersion").asInt()).isEqualTo(1);
        assertThat(evalFullJson.path("outputs").path("PontuacaoParcial").decimalValue()).isEqualByComparingTo("750");
        assertThat(evalFullJson.path("outputs").path("DecisaoFinal").asString()).isEqualTo("APROVADO");
        assertThat(evalFullJson.path("outputs").path("DataCalculada").asString()).isEqualTo("2026-12-21");

        HttpResponse<String> evalPartial = postEvaluate(port, """
            {"input":{"idade":30,"renda":7500,"dataReferencia":"2026-12-21"},"decisionNames":["PontuacaoParcial"]}
            """);
        assertThat(evalPartial.statusCode()).isEqualTo(200);
        assertThat(JSON.readTree(evalPartial.body()).path("outputs").size()).isEqualTo(1);

        // CT-10: Métrica de compilação deve ser exatamente 1 (apenas bootstrap, zero compilações em /evaluate)
        assertThat(readCompilationCount(port)).isEqualTo(1);

        // CT-09: Payload > 64 KB retorna 400 VALIDATION_ERROR
        String oversizedReq = "{\"input\":{\"blob\":\"" + "x".repeat(66_000) + "\"}}";
        HttpResponse<String> tooLarge = postEvaluate(port, oversizedReq);
        assertThat(tooLarge.statusCode()).isEqualTo(400);
        assertThat(JSON.readTree(tooLarge.body()).path("code").asString()).isEqualTo("VALIDATION_ERROR");

        try (
            KafkaProducer<String, String> producer = createProducer();
            KafkaConsumer<String, String> dltConsumer = createConsumer("kie-it-dlt-" + UUID.randomUUID());
            KafkaConsumer<String, String> hbConsumer = createConsumer("kie-it-hb-" + UUID.randomUUID())
        ) {
            dltConsumer.subscribe(List.of(TOPIC_DLT));
            dltConsumer.poll(Duration.ofMillis(200));
            hbConsumer.subscribe(List.of(TOPIC_HEARTBEAT));
            hbConsumer.poll(Duration.ofMillis(200));

            // CT-07: Outro ENGINE_KEY ignorado
            sendRecord(producer, KieRuntimeTestFixtures.OTHER_ENGINE_KEY,
                KieRuntimeTestFixtures.kafkaPublishedEnvelopeJson(
                    "evt-other", KieRuntimeTestFixtures.OTHER_ENGINE_KEY, 9, KieRuntimeTestFixtures.drdScorecardDmn(500), null
                ));

            // CT-08: JSON corrompido, SHA-256 inválido, XXE (mesmo com SHA válido!) e DMN inválido -> DLT
            sendRecord(producer, KieRuntimeTestFixtures.ENGINE_KEY, "{corrupted-kie-json");
            sendRecord(producer, KieRuntimeTestFixtures.ENGINE_KEY,
                KieRuntimeTestFixtures.kafkaPublishedEnvelopeJson(
                    "evt-bad-sha", KieRuntimeTestFixtures.ENGINE_KEY, 99, KieRuntimeTestFixtures.drdScorecardDmn(500), "f".repeat(64)
                ));
            sendRecord(producer, KieRuntimeTestFixtures.ENGINE_KEY,
                KieRuntimeTestFixtures.kafkaPublishedEnvelopeJson(
                    "evt-xxe", KieRuntimeTestFixtures.ENGINE_KEY, 100, KieRuntimeTestFixtures.xxeDmn(), null
                ));
            sendRecord(producer, KieRuntimeTestFixtures.ENGINE_KEY,
                KieRuntimeTestFixtures.kafkaPublishedEnvelopeJson(
                    "evt-invalid-feel", KieRuntimeTestFixtures.ENGINE_KEY, 101, KieRuntimeTestFixtures.invalidFeelDmn(), null
                ));

            await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
                assertThat(pollCount(dltConsumer)).isGreaterThanOrEqualTo(4);
            });

            // v1 permanece intacta e respondendo 200 OK
            assertThat(JSON.readTree(get(port, "/api/v1/runtime/info").body()).path("activeVersion").asInt()).isEqualTo(1);
            assertThat(readCompilationCount(port)).isEqualTo(1);

            // CT-06 + CT-07: v1 obsoleta ignorada; v2 válida com threshold 800 (750 -> REVISAR) e duplicado ignorado
            sendRecord(producer, KieRuntimeTestFixtures.ENGINE_KEY,
                KieRuntimeTestFixtures.kafkaPublishedEnvelopeJson(
                    "evt-stale-v1", KieRuntimeTestFixtures.ENGINE_KEY, 1, KieRuntimeTestFixtures.drdScorecardDmn(100), null
                ));
            String v2Payload = KieRuntimeTestFixtures.kafkaPublishedEnvelopeJson(
                "evt-v2", KieRuntimeTestFixtures.ENGINE_KEY, 2, KieRuntimeTestFixtures.drdScorecardDmn(800), null
            );
            sendRecord(producer, KieRuntimeTestFixtures.ENGINE_KEY, v2Payload);
            sendRecord(producer, KieRuntimeTestFixtures.ENGINE_KEY, v2Payload);

            await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
                JsonNode info = JSON.readTree(get(port, "/api/v1/runtime/info").body());
                assertThat(info.path("activeVersion").asInt()).isEqualTo(2);
            });

            assertThat(readCompilationCount(port)).isEqualTo(2);
            // US-014 CT-01: ImmediateKieHeartbeatOnReloadHook emite heartbeat APACHE_KIE_DMN com activeVersion=2
            await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
                ConsumerRecords<String, String> hbRecords = hbConsumer.poll(Duration.ofMillis(250));
                boolean seenV2 = false;
                for (ConsumerRecord<String, String> rec : hbRecords) {
                    if ("APACHE_KIE_DMN:credito-scorecard-dmn:kie-it-1".equals(rec.key())) {
                        JsonNode hb = JSON.readTree(rec.value());
                        if ("APACHE_KIE_DMN".equals(hb.path("payload").path("engineType").asString())
                            && hb.path("payload").path("activeVersion").asInt() == 2) {
                            seenV2 = true;
                        }
                    }
                }
                assertThat(seenV2).isTrue();
            });
            HttpResponse<String> evalV2 = postEvaluate(port, """
                {"input":{"idade":30,"renda":7500,"dataReferencia":"2026-12-21"}}
                """);
            assertThat(evalV2.statusCode()).isEqualTo(200);
            assertThat(JSON.readTree(evalV2.body()).path("outputs").path("DecisaoFinal").asString()).isEqualTo("REVISAR");

            // CT-02 + CT-06: 2ª instância sem snapshot inicia UP, retorna 503 ENGINE_NOT_READY e recebe v3 em fan-out
            try (ConfigurableApplicationContext secondInstance = new SpringApplicationBuilder(KieEngineRuntimeApplication.class)
                .run(
                    "--server.port=0",
                    "--app.runtime.engine-key=" + KieRuntimeTestFixtures.ENGINE_KEY,
                    "--app.runtime.instance-id=kie-it-2",
                    "--app.bootstrap.enabled=false",
                    "--spring.kafka.bootstrap-servers=" + kafkaContainer.getBootstrapServers()
                )) {
                waitForKafkaListenerReady(secondInstance.getBean(KafkaListenerEndpointRegistry.class));
                int secondPort = Integer.parseInt(
                    secondInstance.getEnvironment().getProperty("local.server.port")
                );

                assertThat(JSON.readTree(get(secondPort, "/actuator/health").body()).path("status").asString()).isEqualTo("UP");
                assertThat(JSON.readTree(get(secondPort, "/api/v1/runtime/info").body()).path("snapshotLoaded").asBoolean()).isFalse();
                HttpResponse<String> notReady = postEvaluate(secondPort, """
                    {"input":{"idade":30,"renda":7500,"dataReferencia":"2026-12-21"}}
                    """);
                assertThat(notReady.statusCode()).isEqualTo(503);
                assertThat(JSON.readTree(notReady.body()).path("code").asString()).isEqualTo("ENGINE_NOT_READY");

                sendRecord(producer, KieRuntimeTestFixtures.ENGINE_KEY,
                    KieRuntimeTestFixtures.kafkaPublishedEnvelopeJson(
                        "evt-fanout-v3", KieRuntimeTestFixtures.ENGINE_KEY, 3, KieRuntimeTestFixtures.drdScorecardDmn(600), null
                    ));

                await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
                    assertThat(JSON.readTree(get(port, "/api/v1/runtime/info").body()).path("activeVersion").asInt()).isEqualTo(3);
                    assertThat(JSON.readTree(get(secondPort, "/api/v1/runtime/info").body()).path("activeVersion").asInt()).isEqualTo(3);
                });

                HttpResponse<String> secondEval = postEvaluate(secondPort, """
                    {"input":{"idade":30,"renda":7500,"dataReferencia":"2026-12-21"}}
                    """);
                assertThat(secondEval.statusCode()).isEqualTo(200);
                assertThat(JSON.readTree(secondEval.body()).path("outputs").path("DecisaoFinal").asString()).isEqualTo("APROVADO");
            }
        }
    }

    private int readCompilationCount(int targetPort) throws Exception {
        HttpResponse<String> prom = get(targetPort, "/actuator/prometheus");
        assertThat(prom.statusCode()).isEqualTo(200);
        Matcher matcher = COMPILATION_COUNT_PATTERN.matcher(prom.body());
        assertThat(matcher.find()).as("Métrica plataforma_decisao_kie_compilation_duration_seconds_count deve estar presente").isTrue();
        return (int) Double.parseDouble(matcher.group(1));
    }

    private int pollCount(KafkaConsumer<String, String> consumer) {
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

    private static HttpResponse<String> get(int targetPort, String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create("http://127.0.0.1:" + targetPort + path))
            .GET()
            .build();
        return HTTP.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> postEvaluate(int targetPort, String body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create("http://127.0.0.1:" + targetPort + "/api/v1/evaluate"))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build();
        return HTTP.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
