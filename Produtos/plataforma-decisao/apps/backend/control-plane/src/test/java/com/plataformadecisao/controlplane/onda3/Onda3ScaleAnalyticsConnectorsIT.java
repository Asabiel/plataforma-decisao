package com.plataformadecisao.controlplane.onda3;

import com.plataformadecisao.controlplane.analytics.application.service.DriftDetectionService;
import com.plataformadecisao.controlplane.analytics.domain.model.DriftAlert;
import com.sun.net.httpserver.HttpServer;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.mongodb.MongoDBContainer;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
class Onda3ScaleAnalyticsConnectorsIT {

    @Container
    static final MongoDBContainer MONGO = new MongoDBContainer(DockerImageName.parse("mongo:8"));

    @Container
    static final KafkaContainer KAFKA = new KafkaContainer(DockerImageName.parse("apache/kafka:4.2.2"));

    private static HttpServer stubBureau;
    private static int stubPort;

    @LocalServerPort
    private int port;

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    private DriftDetectionService driftDetectionService;

    @Autowired
    private JsonMapper jsonMapper;

    private final HttpClient http = HttpClient.newHttpClient();

    @BeforeAll
    static void startStub() throws IOException {
        stubBureau = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        stubPort = stubBureau.getAddress().getPort();
        stubBureau.createContext("/v1/score", exchange -> {
            byte[] body = "{\"extScore\":785}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });
        stubBureau.start();
    }

    @AfterAll
    static void stopStub() {
        if (stubBureau != null) {
            stubBureau.stop(0);
        }
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        registry.add("spring.mongodb.uri", MONGO::getReplicaSetUrl);
        registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
        registry.add("app.topology.consumer.auto-startup", () -> "false");
        registry.add("app.audit.consumer.auto-startup", () -> "false");
        registry.add("app.experiment.shadow-consumer.auto-startup", () -> "false");
        registry.add("app.analytics.consumer.auto-startup", () -> "true");
        registry.add("app.analytics.drift.scheduler-enabled", () -> "false");
        registry.add("app.connectors.allowed-hosts", () -> "127.0.0.1");
        registry.add("app.connectors.allow-http-local", () -> "true");
        registry.add("app.connectors.relay.enabled", () -> "false");
        registry.add("app.outbox.relay.enabled", () -> "false");
    }

    @Test
    void fullOnda3AnalyticsDriftAndConnectorsFlow() throws Exception {
        // 1. Create native engine with PII output field "cpfOut" and non-PII "decision"
        String createEngineJson = """
            {
              "engineKey": "motor-onda3",
              "name": "Motor Onda 3",
              "description": "Teste E2E analytics e conectores",
              "inputFields": [{"name": "score", "type": "NUMBER", "required": true}],
              "outputFields": [
                {"name": "decision", "type": "STRING"},
                {"name": "cpfOut", "type": "STRING", "pii": true}
              ]
            }
            """;
        HttpResponse<String> createdEngine = post("/api/v1/engines", createEngineJson);
        assertThat(createdEngine.statusCode()).isEqualTo(201);
        long ver = jsonMapper.readTree(createdEngine.body()).get("version").asLong();

        // 2. Reject driftPolicy referencing PII output field (422 INVALID_DRIFT_POLICY)
        String piiDriftUpdate = """
            {
              "name": "Motor Onda 3",
              "description": "Teste E2E",
              "inputFields": [{"name": "score", "type": "NUMBER", "required": true}],
              "outputFields": [
                {"name": "decision", "type": "STRING"},
                {"name": "cpfOut", "type": "STRING", "pii": true}
              ],
              "version": %d,
              "driftPolicy": {
                "enabled": true,
                "primaryOutputField": "cpfOut",
                "baselineWindowHours": 24,
                "currentWindowHours": 1,
                "maxDeltaPercent": 15.0,
                "minSamples": 2,
                "deadRuleWindowDays": 30
              }
            }
            """.formatted(ver);
        HttpResponse<String> piiResp = put("/api/v1/engines/motor-onda3", piiDriftUpdate);
        assertThat(piiResp.statusCode()).isEqualTo(422);
        assertThat(piiResp.body()).contains("INVALID_DRIFT_POLICY");

        // 3. Enable valid driftPolicy on non-PII "decision"
        String validDriftUpdate = piiDriftUpdate.replace("\"primaryOutputField\": \"cpfOut\"", "\"primaryOutputField\": \"decision\"");
        HttpResponse<String> okUpdate = put("/api/v1/engines/motor-onda3", validDriftUpdate);
        assertThat(okUpdate.statusCode()).isEqualTo(200);

        // 4. Publish audit events into Kafka (baseline 2h ago vs current hour) + 1 duplicate + 1 SHADOW
        Instant currentHour = Instant.now().truncatedTo(ChronoUnit.HOURS).plusSeconds(10);
        Instant baselineHour = currentHour.minus(Duration.ofHours(2));
        publishAuditEvent("d-b1", "motor-onda3", "CHAMPION", "r1", "APROVADO", baselineHour);
        publishAuditEvent("d-b2", "motor-onda3", "CHAMPION", "r1", "APROVADO", baselineHour);
        publishAuditEvent("d-c1", "motor-onda3", "CHAMPION", "r2", "NEGADO", currentHour);
        publishAuditEvent("d-c2", "motor-onda3", "CHAMPION", "r2", "NEGADO", currentHour);
        publishAuditEvent("d-c2", "motor-onda3", "CHAMPION", "r2", "NEGADO", currentHour); // duplicate
        publishAuditEvent("d-sh", "motor-onda3", "SHADOW", "r2", "NEGADO", currentHour);   // shadow

        Awaitility.await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
            HttpResponse<String> sumResp = get("/api/v1/engines/motor-onda3/analytics/summary?window=24h");
            assertThat(sumResp.statusCode()).isEqualTo(200);
            JsonNode node = jsonMapper.readTree(sumResp.body());
            assertThat(node.get("totalEvaluations").asLong()).isEqualTo(4L);
            assertThat(node.get("shadowEvaluations").asLong()).isEqualTo(1L);
        });

        // 5. Evaluate drift and acknowledge alert
        List<DriftAlert> alerts = driftDetectionService.evaluateAllEnabled();
        assertThat(alerts).isNotEmpty();
        String alertId = alerts.get(0).id();
        HttpResponse<String> ackResp = post("/api/v1/engines/motor-onda3/analytics/drift-alerts/" + alertId + "/acknowledge",
                "{\"note\":\"Validado em IT\"}");
        assertThat(ackResp.statusCode()).isEqualTo(200);
        assertThat(ackResp.body()).contains("ACKNOWLEDGED");

        // 6. Connector anti-SSRF rejection
        HttpResponse<String> ssrfResp = post("/api/v1/connectors", """
            {
              "connectorKey": "evil-meta",
              "name": "Metadata",
              "baseUrl": "http://169.254.169.254",
              "pathTemplate": "/latest/meta-data",
              "httpMethod": "GET",
              "authType": "NONE",
              "timeoutMs": 500,
              "cacheTtlSeconds": 30,
              "fallbackPolicy": "FAIL_OPEN_DEFAULT"
            }
            """);
        assertThat(ssrfResp.statusCode()).isEqualTo(422);
        assertThat(ssrfResp.body()).contains("SSRF_POLICY_VIOLATION");

        // 7. Create valid local stub connector, test connectivity, bind to engine, reject delete (409 CONNECTOR_IN_USE)
        HttpResponse<String> connResp = post("/api/v1/connectors", """
            {
              "connectorKey": "bureau-stub",
              "name": "Bureau Stub",
              "baseUrl": "http://127.0.0.1:%d",
              "pathTemplate": "/v1/score",
              "httpMethod": "POST",
              "authType": "NONE",
              "timeoutMs": 1000,
              "cacheTtlSeconds": 60,
              "fallbackPolicy": "FAIL_OPEN_DEFAULT",
              "defaultValues": {"score": 500},
              "responseMapping": {"extScore": "score"}
            }
            """.formatted(stubPort));
        assertThat(connResp.statusCode()).isEqualTo(201);

        HttpResponse<String> testResp = post("/api/v1/connectors/bureau-stub/test", "{\"sampleInput\":{}}");
        assertThat(testResp.statusCode()).isEqualTo(200);
        assertThat(testResp.body()).contains("\"status\":\"OK\"").contains("785");

        HttpResponse<String> bindResp = put("/api/v1/engines/motor-onda3/connectors", """
            {
              "bindings": [
                {"connectorKey": "bureau-stub", "order": 0, "enabled": true, "fieldMappings": {"extScore": "score"}}
              ]
            }
            """);
        assertThat(bindResp.statusCode()).isEqualTo(200);

        HttpResponse<String> delInUse = delete("/api/v1/connectors/bureau-stub");
        assertThat(delInUse.statusCode()).isEqualTo(409);
        assertThat(delInUse.body()).contains("CONNECTOR_IN_USE");
    }

    private void publishAuditEvent(String decisionId, String engineKey, String variant, String ruleId, String decision, Instant evaluatedAt) {
        String event = """
            {
              "eventId": "%s",
              "correlationId": "corr-%s",
              "payload": {
                "decisionId": "%s",
                "engineType": "NATIVE",
                "engineKey": "%s",
                "ruleVersion": 1,
                "variant": "%s",
                "instanceId": "inst-1",
                "matched": true,
                "appliedRuleId": "%s",
                "hasErrors": false,
                "evaluationTimeMs": 4.2,
                "inputMasked": {},
                "outputMasked": {"decision": "%s"},
                "trace": [],
                "evaluatedAt": "%s"
              }
            }
            """.formatted(decisionId, decisionId, decisionId, engineKey, variant, ruleId, decision, evaluatedAt);
        kafkaTemplate.send("plataforma-decisao.decisions.audit.v1", engineKey, event);
    }

    private HttpResponse<String> get(String path) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> post(String path, String json) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(json)).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> put(String path, String json) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                        .header("Content-Type", "application/json")
                        .PUT(HttpRequest.BodyPublishers.ofString(json)).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> delete(String path) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).DELETE().build(),
                HttpResponse.BodyHandlers.ofString());
    }
}
