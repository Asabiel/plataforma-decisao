package com.plataformadecisao.controlplane.onda4;

import static org.assertj.core.api.Assertions.assertThat;

import com.plataformadecisao.core.ml.onnx.OnnxMinimalModelBuilder;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.mongodb.MongoDBContainer;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
class Onda4DecisionIntelligenceMultiTenantIT {

    @Container
    static final MongoDBContainer MONGO = new MongoDBContainer(DockerImageName.parse("mongo:8"));

    @Container
    static final KafkaContainer KAFKA = new KafkaContainer(DockerImageName.parse("apache/kafka:4.2.2"));

    private static HttpServer llmStub;
    private static int llmPort;
    private static final AtomicReference<String> LAST_LLM_REQUEST = new AtomicReference<>("");

    @LocalServerPort
    private int port;

    @Autowired
    private JsonMapper jsonMapper;

    private final HttpClient http = HttpClient.newHttpClient();

    private static final String SCORECARD_PMML = """
        <PMML version="4.4">
          <DataDictionary>
            <DataField name="renda" dataType="double"/>
          </DataDictionary>
          <Scorecard initialScore="100">
            <MiningSchema>
              <MiningField name="renda" usageType="active"/>
            </MiningSchema>
            <Output>
              <OutputField name="score" dataType="double"/>
            </Output>
            <Characteristics>
              <Characteristic>
                <Attribute partialScore="300">
                  <SimplePredicate field="renda" operator="greaterOrEqual" value="5000"/>
                </Attribute>
              </Characteristic>
            </Characteristics>
          </Scorecard>
        </PMML>
        """;

    @BeforeAll
    static void startLlmStub() throws IOException {
        llmStub = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        llmPort = llmStub.getAddress().getPort();
        llmStub.createContext("/v1/chat/completions", exchange -> {
            String reqBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            LAST_LLM_REQUEST.set(reqBody);
            String assistantContent = "{\\\"hitPolicy\\\":\\\"FIRST\\\",\\\"rules\\\":[{\\\"id\\\":\\\"r1\\\",\\\"order\\\":0,\\\"priority\\\":0,\\\"description\\\":\\\"aprov\\\",\\\"enabled\\\":true,\\\"conditions\\\":[{\\\"field\\\":\\\"score\\\",\\\"operator\\\":\\\"GREATER_OR_EQUAL\\\",\\\"value\\\":700}],\\\"outputs\\\":{\\\"decisao\\\":\\\"APROVADO\\\"}},{\\\"id\\\":\\\"r2\\\",\\\"order\\\":1,\\\"priority\\\":1,\\\"description\\\":\\\"fb\\\",\\\"enabled\\\":true,\\\"conditions\\\":[],\\\"outputs\\\":{\\\"decisao\\\":\\\"NEGADO\\\"}}],\\\"defaultOutput\\\":{\\\"decisao\\\":\\\"NEGADO\\\"}}";
            byte[] resp = ("{\"model\":\"stub-llm\",\"choices\":[{\"message\":{\"content\":\"" + assistantContent + "\"}}]}").getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, resp.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(resp);
            }
        });
        llmStub.start();
    }

    @AfterAll
    static void stopLlmStub() {
        if (llmStub != null) {
            llmStub.stop(0);
        }
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        registry.add("spring.mongodb.uri", MONGO::getReplicaSetUrl);
        registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
        registry.add("app.topology.consumer.auto-startup", () -> "false");
        registry.add("app.audit.consumer.auto-startup", () -> "false");
        registry.add("app.experiment.shadow-consumer.auto-startup", () -> "false");
        registry.add("app.analytics.consumer.auto-startup", () -> "false");
        registry.add("app.analytics.drift.scheduler-enabled", () -> "false");
        registry.add("app.connectors.allow-http-local", () -> "true");
        registry.add("app.ml.relay.enabled", () -> "false");
        registry.add("app.ai.enabled", () -> "true");
        registry.add("app.ai.provider-url", () -> "http://127.0.0.1:" + llmPort);
        registry.add("app.promotion.environment-name", () -> "DEV");
        registry.add("app.promotion.signature-algorithm", () -> "HMAC_SHA256");
        registry.add("app.promotion.hmac-secret", () -> "it-promotion-secret-key-2026");
    }

    @Test
    void shouldValidateOnda4EndToEndMultiTenancyMlAiCounterfactualPromotion() throws Exception {
        // 1) Multi-tenancy: create tenant-a & tenant-b and verify default exists
        HttpResponse<String> tenantsResp = get("/api/v1/tenants", "default");
        assertThat(tenantsResp.statusCode()).isEqualTo(200);
        assertThat(tenantsResp.body()).contains("default");

        assertThat(postJson("/api/v1/tenants", "default",
            "{\"tenantId\":\"tenant-a\",\"displayName\":\"Tenant A\",\"description\":\"A\"}").statusCode()).isEqualTo(201);
        assertThat(postJson("/api/v1/tenants", "default",
            "{\"tenantId\":\"tenant-b\",\"displayName\":\"Tenant B\",\"description\":\"B\"}").statusCode()).isEqualTo(201);

        String enginePayload = """
            {
              "engineKey": "credito-onda4",
              "name": "Credito Onda 4",
              "description": "Motor de teste Onda 4",
              "inputFields": [{"name": "score", "type": "NUMBER", "required": true, "description": "score"}],
              "outputFields": [{"name": "decisao", "type": "STRING", "description": "decisao"}]
            }
            """;
        // Same engineKey allowed in both tenants without unique-index collision!
        assertThat(postJson("/api/v1/engines", "tenant-a", enginePayload).statusCode()).isEqualTo(201);
        assertThat(get("/api/v1/engines/credito-onda4", "tenant-b").statusCode()).isEqualTo(404);
        assertThat(get("/api/v1/engines/credito-onda4", "tenant-a").statusCode()).isEqualTo(200);

        // 2) Draft + publish v1 in tenant-a
        String draftPayload = """
            {
              "ruleType": "DECISION_TABLE",
              "hitPolicy": "FIRST",
              "rules": [
                {"id": "r1", "order": 0, "priority": 0, "description": "aprov", "enabled": true,
                 "conditions": [{"field": "score", "operator": "GREATER_OR_EQUAL", "value": 700}],
                 "outputs": {"decisao": "APROVADO"}},
                {"id": "r2", "order": 1, "priority": 1, "description": "fb", "enabled": true,
                 "conditions": [], "outputs": {"decisao": "NEGADO"}}
              ],
              "defaultOutput": {"decisao": "NEGADO"}
            }
            """;
        assertThat(putJson("/api/v1/engines/credito-onda4/draft", "tenant-a", draftPayload).statusCode()).isEqualTo(200);
        HttpResponse<String> pubResp = postJsonWithHeader("/api/v1/engines/credito-onda4/publish", "tenant-a",
            "{\"expectedDraftVersion\":0,\"releaseNotes\":\"v1\"}", "Idempotency-Key", "it-onda4-pub-1");
        assertThat(pubResp.statusCode()).isIn(200, 201);

        // 3) AI Draft with PII redaction verified against HttpServer stub
        HttpResponse<String> aiResp = postJson("/api/v1/engines/credito-onda4/ai/generate-draft", "tenant-a",
            "{\"prompt\":\"Aprovar cliente CPF 123.456.789-00 email maria@empresa.com com score >= 700\"}");
        assertThat(aiResp.statusCode()).isEqualTo(200);
        JsonNode aiNode = jsonMapper.readTree(aiResp.body());
        assertThat(aiNode.path("validationPassed").asBoolean()).isTrue();
        assertThat(aiNode.path("redactedPiiCount").asInt()).isGreaterThanOrEqualTo(2);
        assertThat(LAST_LLM_REQUEST.get()).contains("[REDACTED_CPF]").contains("[REDACTED_EMAIL]")
            .doesNotContain("123.456.789-00").doesNotContain("maria@empresa.com");
        assertThat(get("/api/v1/ai/audit?engineKey=credito-onda4", "tenant-a").statusCode()).isEqualTo(200);

        // 4) Counterfactual deterministic read-only in sandbox
        String cfPayload = """
            {
              "target": "PUBLISHED",
              "input": {"score": 500},
              "targetOutputField": "decisao",
              "desiredOutputValue": "APROVADO",
              "mutableFields": [{"fieldName": "score", "fieldType": "NUMBER", "minValue": 0, "maxValue": 1000, "step": 10}],
              "maxIterations": 200,
              "maxFieldsToChange": 1
            }
            """;
        HttpResponse<String> cfResp = postJson("/api/v1/engines/credito-onda4/sandbox/counterfactual", "tenant-a", cfPayload);
        assertThat(cfResp.statusCode()).isEqualTo(200);
        JsonNode cfNode = jsonMapper.readTree(cfResp.body());
        assertThat(cfNode.path("achieved").asBoolean()).isTrue();
        assertThat(cfNode.path("changes").get(0).path("suggestedValue").asInt()).isEqualTo(700);

        // 5) ML Registry: PMML anti-XXE block, valid PMML/ONNX GridFS upload, SHA-256 download, NATIVE PMML rejection, in-use delete block
        assertThat(postJson("/api/v1/ml-models", "tenant-a",
            "{\"modelKey\":\"score-pmml\",\"name\":\"Score PMML\",\"format\":\"PMML\"}").statusCode()).isEqualTo(201);
        assertThat(postJson("/api/v1/ml-models", "tenant-a",
            "{\"modelKey\":\"risk-onnx\",\"name\":\"Risk ONNX\",\"format\":\"ONNX\"}").statusCode()).isEqualTo(201);

        String xxe = "<!DOCTYPE foo [<!ENTITY xxe SYSTEM \"file:///etc/passwd\">]><PMML version=\"4.4\"/>";
        assertThat(postMultipart("/api/v1/ml-models/score-pmml/versions", "tenant-a", "xxe.pmml", xxe.getBytes(StandardCharsets.UTF_8)).statusCode())
            .isEqualTo(422);
        assertThat(postMultipart("/api/v1/ml-models/score-pmml/versions", "tenant-a", "score.pmml", SCORECARD_PMML.getBytes(StandardCharsets.UTF_8)).statusCode())
            .isEqualTo(201);

        byte[] onnxBytes = OnnxMinimalModelBuilder.buildLinearModel("g", List.of("score"), "prob", new float[]{0.001f}, 0.0f, true);
        HttpResponse<String> onnxUp = postMultipart("/api/v1/ml-models/risk-onnx/versions", "tenant-a", "risk.onnx", onnxBytes);
        assertThat(onnxUp.statusCode()).isEqualTo(201);
        String expectedSha = jsonMapper.readTree(onnxUp.body()).path("checksumSha256").asText();

        HttpResponse<byte[]> dlResp = getBytes("/api/v1/ml-models/risk-onnx/versions/1/artifact", "tenant-a");
        assertThat(dlResp.statusCode()).isEqualTo(200);
        assertThat(dlResp.headers().firstValue("X-Artifact-Checksum-Sha256")).contains(expectedSha);
        assertThat(dlResp.body()).isEqualTo(onnxBytes);

        // PMML blocked on NATIVE
        String pmmlBind = "{\"bindings\":[{\"bindingId\":\"b1\",\"modelKey\":\"score-pmml\",\"modelVersion\":1,\"format\":\"PMML\",\"inputMapping\":{\"score\":\"renda\"},\"outputMapping\":{\"score\":\"s\"},\"enabled\":true,\"failClosed\":true}]}";
        assertThat(putJson("/api/v1/engines/credito-onda4/ml-bindings", "tenant-a", pmmlBind).statusCode()).isEqualTo(422);

        // ONNX allowed on NATIVE -> Sandbox returns appliedModels[] -> delete returns 409 ML_MODEL_IN_USE
        String onnxBind = "{\"bindings\":[{\"bindingId\":\"b1\",\"modelKey\":\"risk-onnx\",\"modelVersion\":1,\"format\":\"ONNX\",\"inputMapping\":{\"score\":\"score\"},\"outputMapping\":{\"prob\":\"riskProb\"},\"enabled\":true,\"failClosed\":false}]}";
        assertThat(putJson("/api/v1/engines/credito-onda4/ml-bindings", "tenant-a", onnxBind).statusCode()).isEqualTo(200);
        HttpResponse<String> simMlResp = postJson("/api/v1/engines/credito-onda4/simulate", "tenant-a",
            "{\"target\":\"DRAFT\",\"input\":{\"score\":750}}");
        assertThat(simMlResp.statusCode()).isEqualTo(200);
        assertThat(simMlResp.body()).contains("\"risk-onnx\"").contains("\"appliedModels\"");
        assertThat(delete("/api/v1/ml-models/risk-onnx", "tenant-a").statusCode()).isEqualTo(409);

        // 6) Signed promotion bundle export (tenant-a) -> tamper rejection -> valid import AS_DRAFT into tenant-b
        // Unbind ML before export so bundle has zero missing deps in tenant-b
        assertThat(putJson("/api/v1/engines/credito-onda4/ml-bindings", "tenant-a", "{\"bindings\":[]}").statusCode()).isEqualTo(200);
        HttpResponse<String> exportResp = postJson("/api/v1/engines/credito-onda4/versions/1/export-bundle", "tenant-a", "{}");
        assertThat(exportResp.statusCode()).isEqualTo(200);
        String bundleJson = exportResp.body();

        String badSigBundle = bundleJson.replace("\"signatureBase64\":\"", "\"signatureBase64\":\"AAAA");
        assertThat(postJson("/api/v1/promotions/import", "tenant-b",
            "{\"bundle\":" + badSigBundle + ",\"mode\":\"AS_DRAFT\"}").statusCode()).isEqualTo(422);

        String badChecksumBundle = bundleJson.replace("\"checksumSha256\":\"", "\"checksumSha256\":\"0000");
        assertThat(postJson("/api/v1/promotions/import", "tenant-b",
            "{\"bundle\":" + badChecksumBundle + ",\"mode\":\"AS_DRAFT\"}").statusCode()).isEqualTo(422);

        HttpResponse<String> importResp = postJsonWithHeader("/api/v1/promotions/import", "tenant-b",
            "{\"bundle\":" + bundleJson + ",\"mode\":\"AS_DRAFT\",\"reason\":\"Promo DEV->HML\"}",
            "Idempotency-Key", "promo-it-1");
        assertThat(importResp.statusCode()).isEqualTo(201);
        assertThat(get("/api/v1/engines/credito-onda4", "tenant-b").statusCode()).isEqualTo(200);
        assertThat(get("/api/v1/promotions/history", "tenant-b").body()).contains("APPLIED_AS_DRAFT");

        // Publish the imported draft in tenant-b: sequence must start at v1 independently of tenant-a!
        HttpResponse<String> pubB = postJsonWithHeader("/api/v1/engines/credito-onda4/publish", "tenant-b",
            "{\"expectedDraftVersion\":0,\"releaseNotes\":\"tenant-b-v1\"}", "Idempotency-Key", "it-onda4-pub-b1");
        assertThat(pubB.statusCode()).isIn(200, 201);
        assertThat(jsonMapper.readTree(pubB.body()).path("versionNumber").asInt()).isEqualTo(1);

        // Topology instances endpoint must resolve engine per tenant without IncorrectResultSizeDataAccessException (500)
        assertThat(get("/api/v1/engines/credito-onda4/instances", "tenant-a").statusCode()).isEqualTo(200);
        assertThat(get("/api/v1/engines/credito-onda4/instances", "tenant-b").statusCode()).isEqualTo(200);

        // 7) test_scenarios multi-tenant isolation (same scenario name & engineKey across tenant-a and tenant-b)
        String scenarioJson = """
            {"name":"cenario-aprovado","description":"d","input":{"score":750},"expectedOutput":{"decisao":"APROVADO"},"expectedMatched":true,"enabled":true}
            """;
        assertThat(postJson("/api/v1/engines/credito-onda4/scenarios", "tenant-a", scenarioJson).statusCode()).isEqualTo(201);
        assertThat(postJson("/api/v1/engines/credito-onda4/scenarios", "tenant-b", scenarioJson).statusCode()).isEqualTo(201);
        assertThat(jsonMapper.readTree(get("/api/v1/engines/credito-onda4/scenarios", "tenant-a").body()).path("totalElements").asInt()).isEqualTo(1);
        assertThat(jsonMapper.readTree(get("/api/v1/engines/credito-onda4/scenarios", "tenant-b").body()).path("totalElements").asInt()).isEqualTo(1);

        // 8) GitOps config + webhook HMAC constant-time (401 invalid, 202 valid, DUPLICATE_IGNORED replay)
        String gitOpsCfg = "{\"repositoryUrl\":\"https://example.com/repo.git\",\"branch\":\"main\",\"pathPrefix\":\"rules/\",\"webhookSecretEnvVarName\":\"PATH\",\"autoCreateChangeRequest\":false,\"enabled\":true}";
        HttpResponse<String> cfgResp = putJson("/api/v1/gitops/configs/tenant-a", "tenant-a", gitOpsCfg);
        assertThat(cfgResp.statusCode()).isEqualTo(200);
        String configId = jsonMapper.readTree(cfgResp.body()).path("id").asText();
        String webhookBody = "{\"commitSha\":\"deadbeef1234\",\"branch\":\"main\",\"actor\":\"ci-bot\",\"files\":[]}";
        assertThat(postJsonWithHeader("/api/v1/gitops/webhooks/" + configId, "tenant-a",
            webhookBody, "X-Hub-Signature-256", "sha256=invalid").statusCode()).isEqualTo(401);
        String secretVal = System.getenv("PATH");
        javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
        mac.init(new javax.crypto.spec.SecretKeySpec(secretVal.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String validSig = "sha256=" + java.util.HexFormat.of().formatHex(mac.doFinal(webhookBody.getBytes(StandardCharsets.UTF_8)));
        HttpResponse<String> okHook = postJsonWithHeader("/api/v1/gitops/webhooks/" + configId, "tenant-a",
            webhookBody, "X-Hub-Signature-256", validSig);
        assertThat(okHook.statusCode()).isEqualTo(202);
        assertThat(okHook.body()).contains("APPLIED");
        HttpResponse<String> dupHook = postJsonWithHeader("/api/v1/gitops/webhooks/" + configId, "tenant-a",
            webhookBody, "X-Hub-Signature-256", validSig);
        assertThat(dupHook.statusCode()).isEqualTo(202);
        assertThat(dupHook.body()).contains("DUPLICATE_IGNORED");
    }

    private HttpResponse<String> get(String path, String tenantId) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
            .header("X-Tenant-Id", tenantId).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<byte[]> getBytes(String path, String tenantId) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
            .header("X-Tenant-Id", tenantId).GET().build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    private HttpResponse<String> delete(String path, String tenantId) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
            .header("X-Tenant-Id", tenantId).DELETE().build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> postJson(String path, String tenantId, String body) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
            .header("Content-Type", "application/json")
            .header("X-Tenant-Id", tenantId)
            .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> postJsonWithHeader(String path, String tenantId, String body, String hName, String hVal) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
            .header("Content-Type", "application/json")
            .header("X-Tenant-Id", tenantId)
            .header(hName, hVal)
            .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> putJson(String path, String tenantId, String body) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
            .header("Content-Type", "application/json")
            .header("X-Tenant-Id", tenantId)
            .PUT(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> postMultipart(String path, String tenantId, String filename, byte[] bytes) throws Exception {
        String boundary = "----PdOnda4Boundary";
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
        out.write(("Content-Disposition: form-data; name=\"file\"; filename=\"" + filename + "\"\r\n").getBytes(StandardCharsets.UTF_8));
        out.write("Content-Type: application/octet-stream\r\n\r\n".getBytes(StandardCharsets.UTF_8));
        out.write(bytes);
        out.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        return http.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
            .header("Content-Type", "multipart/form-data; boundary=" + boundary)
            .header("X-Tenant-Id", tenantId)
            .POST(HttpRequest.BodyPublishers.ofByteArray(out.toByteArray())).build(), HttpResponse.BodyHandlers.ofString());
    }
}
