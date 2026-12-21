package com.plataformadecisao.kieruntime.evaluation.adapter.out.http;

import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.kieruntime.evaluation.adapter.in.messaging.KieRulePublishedJsonMapper;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieDmnSnapshotCandidate;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.ControlPlaneKieSnapshotClientPort;
import java.time.Duration;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/**
 * Cliente HTTP REST para carga inicial do último snapshot DMN publicado no Control Plane.
 */
@Component
public class ControlPlaneKieRestClientAdapter implements ControlPlaneKieSnapshotClientPort {

    private final RestClient restClient;
    private final KieRulePublishedJsonMapper jsonMapper;

    public ControlPlaneKieRestClientAdapter(
        KieRulePublishedJsonMapper jsonMapper,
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
        this.jsonMapper = jsonMapper;
    }

    @Override
    public Optional<KieDmnSnapshotCandidate> fetchLatestSnapshot(EngineKey engineKey) {
        try {
            String rawJson = restClient.get()
                .uri("/api/v1/kie-engines/{engineKey}/versions/latest", engineKey.value())
                .retrieve()
                .body(String.class);
            if (rawJson == null || rawJson.isBlank()) {
                return Optional.empty();
            }
            return Optional.of(jsonMapper.fromHttpSnapshotJson(rawJson));
        } catch (HttpClientErrorException.NotFound ex) {
            return Optional.empty();
        }
    }
}
