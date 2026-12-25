package com.plataformadecisao.controlplane.connector.adapter.out.http;

import com.plataformadecisao.controlplane.connector.domain.exception.ConnectorExceptions;
import com.plataformadecisao.controlplane.connector.domain.model.ConnectorTestResult;
import com.plataformadecisao.controlplane.connector.domain.port.ConnectorProbePort;
import com.plataformadecisao.core.enrichment.ConnectorAuthType;
import com.plataformadecisao.core.enrichment.ConnectorDefinition;
import com.plataformadecisao.core.enrichment.ConnectorHttpMethod;
import com.plataformadecisao.core.enrichment.SsrfUrlValidator;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Sonda HTTP segura para teste de conectividade de conectores (Redirect.NEVER + DNS anti-SSRF).
 */
public class JdkConnectorProbeAdapter implements ConnectorProbePort {

    private final Set<String> allowedHosts;
    private final boolean allowHttpLocal;
    private final JsonMapper jsonMapper;
    private final HttpClient httpClient;

    public JdkConnectorProbeAdapter(Set<String> allowedHosts, boolean allowHttpLocal, JsonMapper jsonMapper) {
        this.allowedHosts = allowedHosts == null ? Set.of() : Set.copyOf(allowedHosts);
        this.allowHttpLocal = allowHttpLocal;
        this.jsonMapper = jsonMapper;
        this.httpClient = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(Duration.ofSeconds(2))
                .build();
    }

    @Override
    public ConnectorTestResult executeProbe(ConnectorDefinition definition, Map<String, Object> sampleInput) {
        URI uri;
        try {
            uri = SsrfUrlValidator.validateUrl(definition.baseUrl(), definition.pathTemplate(), allowedHosts, allowHttpLocal);
            InetAddress[] addresses = InetAddress.getAllByName(uri.getHost());
            for (InetAddress address : addresses) {
                SsrfUrlValidator.validateResolvedAddress(address, allowHttpLocal);
            }
        } catch (IllegalArgumentException ex) {
            throw new ConnectorExceptions.SsrfPolicyViolationException(ex.getMessage());
        } catch (Exception ex) {
            return new ConnectorTestResult("ERROR", 0L, 0, Map.of(), "Falha na resolução DNS: " + ex.getMessage());
        }

        long started = System.nanoTime();
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder(uri)
                    .timeout(Duration.ofMillis(definition.timeoutMs()))
                    .header("Accept", "application/json");
            applyAuthHeader(builder, definition);

            if (definition.httpMethod() == ConnectorHttpMethod.POST) {
                String json = jsonMapper.writeValueAsString(sampleInput == null ? Map.of() : sampleInput);
                builder.header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(json));
            } else {
                builder.GET();
            }

            HttpResponse<String> response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            long latencyMs = (System.nanoTime() - started) / 1_000_000L;
            if (response.statusCode() >= 300 && response.statusCode() < 400) {
                return new ConnectorTestResult("ERROR", latencyMs, response.statusCode(), Map.of(),
                        "Redirecionamento bloqueado pela política anti-SSRF");
            }
            if (response.statusCode() >= 400) {
                return new ConnectorTestResult("ERROR", latencyMs, response.statusCode(), Map.of(),
                        "Destino retornou HTTP " + response.statusCode());
            }
            Map<String, Object> mapped = extractMappedOutput(response.body(), definition.responseMapping());
            return new ConnectorTestResult("OK", latencyMs, response.statusCode(), mapped, null);
        } catch (Exception ex) {
            long latencyMs = (System.nanoTime() - started) / 1_000_000L;
            return new ConnectorTestResult("ERROR", latencyMs, 0, Map.of(), ex.getMessage());
        }
    }

    private void applyAuthHeader(HttpRequest.Builder builder, ConnectorDefinition definition) {
        if (definition.authType() == ConnectorAuthType.NONE || definition.secretEnvVarName() == null) {
            return;
        }
        String secret = System.getenv(definition.secretEnvVarName());
        if (secret == null || secret.isBlank()) {
            return;
        }
        if (definition.authType() == ConnectorAuthType.BEARER_ENV) {
            builder.header("Authorization", "Bearer " + secret);
        } else if (definition.authType() == ConnectorAuthType.API_KEY_HEADER_ENV) {
            builder.header("X-API-Key", secret);
        }
    }

    private Map<String, Object> extractMappedOutput(String body, Map<String, String> responseMapping) {
        if (body == null || body.isBlank()) {
            return Map.of();
        }
        try {
            Map<String, Object> raw = jsonMapper.readValue(body, new TypeReference<Map<String, Object>>() {});
            if (responseMapping == null || responseMapping.isEmpty()) {
                return raw;
            }
            Map<String, Object> mapped = new LinkedHashMap<>();
            responseMapping.forEach((sourceField, targetField) -> {
                if (raw.containsKey(sourceField)) {
                    mapped.put(targetField, raw.get(sourceField));
                }
            });
            return mapped;
        } catch (Exception ex) {
            return Map.of();
        }
    }
}
