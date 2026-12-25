package com.plataformadecisao.runtime.enrichment.adapter.out.http;

import com.plataformadecisao.core.enrichment.ConnectorAuthType;
import com.plataformadecisao.core.enrichment.ConnectorDefinition;
import com.plataformadecisao.core.enrichment.ConnectorHttpMethod;
import com.plataformadecisao.core.enrichment.SsrfUrlValidator;
import com.plataformadecisao.runtime.enrichment.domain.port.ConnectorHttpClientPort;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.Set;

public class JdkEnrichmentHttpClientAdapter implements ConnectorHttpClientPort {

    private final Set<String> allowedHosts;
    private final boolean allowHttpLocal;
    private final JsonMapper jsonMapper;
    private final HttpClient httpClient;

    public JdkEnrichmentHttpClientAdapter(Set<String> allowedHosts, boolean allowHttpLocal, JsonMapper jsonMapper) {
        this.allowedHosts = allowedHosts == null ? Set.of() : Set.copyOf(allowedHosts);
        this.allowHttpLocal = allowHttpLocal;
        this.jsonMapper = jsonMapper;
        this.httpClient = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(Duration.ofSeconds(2))
                .build();
    }

    @Override
    public Map<String, Object> fetch(ConnectorDefinition definition, Map<String, Object> requestPayload) {
        try {
            URI uri = SsrfUrlValidator.validateUrl(definition.baseUrl(), definition.pathTemplate(), allowedHosts, allowHttpLocal);
            for (InetAddress address : InetAddress.getAllByName(uri.getHost())) {
                SsrfUrlValidator.validateResolvedAddress(address, allowHttpLocal);
            }
            HttpRequest.Builder builder = HttpRequest.newBuilder(uri)
                    .timeout(Duration.ofMillis(definition.timeoutMs()))
                    .header("Accept", "application/json");
            if (definition.authType() == ConnectorAuthType.BEARER_ENV && definition.secretEnvVarName() != null) {
                String secret = System.getenv(definition.secretEnvVarName());
                if (secret != null && !secret.isBlank()) {
                    builder.header("Authorization", "Bearer " + secret);
                }
            } else if (definition.authType() == ConnectorAuthType.API_KEY_HEADER_ENV && definition.secretEnvVarName() != null) {
                String secret = System.getenv(definition.secretEnvVarName());
                if (secret != null && !secret.isBlank()) {
                    builder.header("X-API-Key", secret);
                }
            }
            if (definition.httpMethod() == ConnectorHttpMethod.POST) {
                String json = jsonMapper.writeValueAsString(requestPayload == null ? Map.of() : requestPayload);
                builder.header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(json));
            } else {
                builder.GET();
            }
            HttpResponse<String> response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException("HTTP " + response.statusCode());
            }
            if (response.body() == null || response.body().isBlank()) {
                return Map.of();
            }
            return jsonMapper.readValue(response.body(), new TypeReference<Map<String, Object>>() {});
        } catch (Exception ex) {
            throw new RuntimeException("Falha no conector " + definition.connectorKey() + ": " + ex.getMessage(), ex);
        }
    }
}
