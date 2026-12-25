package com.plataformadecisao.controlplane.ai.adapter.out.llm;

import com.plataformadecisao.controlplane.ai.domain.exception.AiExceptions.AiProviderUnavailableException;
import com.plataformadecisao.controlplane.ai.domain.model.AiModels.LlmCompletion;
import com.plataformadecisao.controlplane.ai.domain.port.out.AiPorts.LlmProviderPort;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
@ConditionalOnProperty(name = "app.ai.enabled", havingValue = "true")
public class OpenAiCompatibleLlmAdapter implements LlmProviderPort {

    private final String providerUrl;
    private final String apiKeyEnvVar;
    private final String model;
    private final int timeoutMs;
    private final JsonMapper jsonMapper;
    private final HttpClient httpClient;

    public OpenAiCompatibleLlmAdapter(
        @Value("${app.ai.provider-url:}") String providerUrl,
        @Value("${app.ai.api-key-env-var:AI_PROVIDER_API_KEY}") String apiKeyEnvVar,
        @Value("${app.ai.model:gpt-4o-mini}") String model,
        @Value("${app.ai.timeout-ms:15000}") int timeoutMs,
        JsonMapper jsonMapper
    ) {
        this.providerUrl = providerUrl;
        this.apiKeyEnvVar = apiKeyEnvVar;
        this.model = model;
        this.timeoutMs = Math.max(1000, timeoutMs);
        this.jsonMapper = jsonMapper;
        this.httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofMillis(this.timeoutMs))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();
    }

    @Override
    public LlmCompletion complete(String systemPrompt, String sanitizedUserPrompt) {
        if (providerUrl == null || providerUrl.isBlank()) {
            throw new AiProviderUnavailableException("URL do provedor LLM não configurada (app.ai.provider-url).");
        }
        String endpoint = providerUrl.endsWith("/")
            ? providerUrl + "v1/chat/completions"
            : providerUrl + "/v1/chat/completions";
        String body = jsonMapper.writeValueAsString(Map.of(
            "model", model,
            "temperature", 0.0,
            "messages", List.of(
                Map.of("role", "system", "content", systemPrompt),
                Map.of("role", "user", "content", sanitizedUserPrompt)
            )
        ));

        HttpRequest.Builder reqBuilder = HttpRequest.newBuilder(URI.create(endpoint))
            .timeout(Duration.ofMillis(timeoutMs))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body));

        String apiKey = System.getenv(apiKeyEnvVar);
        if (apiKey != null && !apiKey.isBlank()) {
            reqBuilder.header("Authorization", "Bearer " + apiKey);
        }

        long started = System.currentTimeMillis();
        try {
            HttpResponse<String> response = httpClient.send(reqBuilder.build(), HttpResponse.BodyHandlers.ofString());
            long latency = System.currentTimeMillis() - started;
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new AiProviderUnavailableException("Provedor LLM retornou HTTP " + response.statusCode());
            }
            JsonNode root = jsonMapper.readTree(response.body());
            String content = root.path("choices").path(0).path("message").path("content").asText("");
            String usedModel = root.path("model").asText(model);
            return new LlmCompletion(content, usedModel, latency);
        } catch (AiProviderUnavailableException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new AiProviderUnavailableException("Falha ao comunicar com provedor LLM: " + ex.getMessage());
        }
    }
}
