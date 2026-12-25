package com.plataformadecisao.runtime.evaluation.adapter.out.http;

import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.experiment.ExperimentMode;
import com.plataformadecisao.core.experiment.ExperimentPolicy;
import com.plataformadecisao.core.experiment.ExperimentStatus;
import com.plataformadecisao.runtime.evaluation.adapter.support.SnapshotJsonMapper;
import com.plataformadecisao.runtime.evaluation.domain.model.IncomingRuleSnapshot;
import com.plataformadecisao.runtime.evaluation.domain.port.out.BootstrapSnapshotClientPort;
import java.time.Duration;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Cliente HTTP REST para carga inicial de snapshots publicados e experimentos ativos no Control Plane.
 */
@Component
public class ControlPlaneRestClientAdapter implements BootstrapSnapshotClientPort {

    private final RestClient restClient;
    private final SnapshotJsonMapper snapshotJsonMapper;
    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    public ControlPlaneRestClientAdapter(
        SnapshotJsonMapper snapshotJsonMapper,
        @Value("${app.control-plane.url:http://localhost:8080}") String controlPlaneUrl,
        @Value("${app.control-plane.connect-timeout-ms:2000}") int connectTimeoutMs,
        @Value("${app.control-plane.read-timeout-ms:3000}") int readTimeoutMs
    ) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofMillis(connectTimeoutMs));
        requestFactory.setReadTimeout(Duration.ofMillis(readTimeoutMs));
        this.restClient = RestClient.builder()
            .baseUrl(controlPlaneUrl)
            .requestFactory(requestFactory)
            .build();
        this.snapshotJsonMapper = snapshotJsonMapper;
    }

    @Override
    public Optional<IncomingRuleSnapshot> fetchLatestSnapshot(EngineKey engineKey) {
        try {
            String rawJson = restClient.get()
                .uri("/api/v1/engines/{engineKey}/versions/latest", engineKey.value())
                .retrieve()
                .body(String.class);
            if (rawJson == null || rawJson.isBlank()) {
                return Optional.empty();
            }
            return Optional.of(snapshotJsonMapper.fromHttpSnapshotJson(rawJson));
        } catch (HttpClientErrorException.NotFound ex) {
            return Optional.empty();
        }
    }

    @Override
    public Optional<IncomingRuleSnapshot> fetchSnapshotByVersion(EngineKey engineKey, int versionNumber) {
        try {
            String rawJson = restClient.get()
                .uri("/api/v1/engines/{engineKey}/versions/{version}", engineKey.value(), versionNumber)
                .retrieve()
                .body(String.class);
            if (rawJson == null || rawJson.isBlank()) {
                return Optional.empty();
            }
            return Optional.of(snapshotJsonMapper.fromHttpSnapshotJson(rawJson));
        } catch (HttpClientErrorException.NotFound ex) {
            return Optional.empty();
        }
    }

    @Override
    public Optional<ExperimentPolicy> fetchActiveExperiment(EngineKey engineKey) {
        try {
            String rawJson = restClient.get()
                .uri("/api/v1/engines/{engineKey}/experiments/active", engineKey.value())
                .retrieve()
                .body(String.class);
            if (rawJson == null || rawJson.isBlank()) {
                return Optional.empty();
            }
            JsonNode n = jsonMapper.readTree(rawJson);
            return Optional.of(new ExperimentPolicy(
                n.get("id").asString(),
                n.get("engineType").asString(),
                n.get("engineKey").asString(),
                ExperimentMode.valueOf(n.get("mode").asString()),
                n.get("championVersion").asInt(),
                n.get("challengerVersion").asInt(),
                n.get("challengerPercentage").asInt(),
                n.has("routingKeyField") && !n.get("routingKeyField").isNull() ? n.get("routingKeyField").asString() : null,
                n.get("policyVersion").asLong(),
                ExperimentStatus.valueOf(n.get("status").asString())
            ));
        } catch (RuntimeException ex) {
            return Optional.empty();
        }
    }
}
