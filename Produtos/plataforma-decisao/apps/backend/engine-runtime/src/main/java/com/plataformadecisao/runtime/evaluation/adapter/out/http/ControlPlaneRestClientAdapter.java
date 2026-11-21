package com.plataformadecisao.runtime.evaluation.adapter.out.http;

import com.plataformadecisao.core.engine.EngineKey;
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

/**
 * Cliente HTTP REST para carga inicial do último snapshot publicado no Control Plane.
 */
@Component
public class ControlPlaneRestClientAdapter implements BootstrapSnapshotClientPort {

    private final RestClient restClient;
    private final SnapshotJsonMapper snapshotJsonMapper;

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
}
