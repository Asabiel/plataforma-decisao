package com.plataformadecisao.core.enrichment;

import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Definição imutável de conector HTTP/REST de enriquecimento pré-avaliação (US-027, RN-028).
 */
public record ConnectorDefinition(
        String connectorKey,
        String name,
        String baseUrl,
        String pathTemplate,
        ConnectorHttpMethod httpMethod,
        ConnectorAuthType authType,
        String secretEnvVarName,
        int timeoutMs,
        int cacheTtlSeconds,
        FallbackPolicy fallbackPolicy,
        Map<String, Object> defaultValues,
        Map<String, String> requestMapping,
        Map<String, String> responseMapping,
        long configVersion
) {
    private static final Pattern KEBAB_CASE = Pattern.compile("^[a-z0-9][a-z0-9-]{1,62}[a-z0-9]$");
    private static final Pattern ENV_VAR_PATTERN = Pattern.compile("^[A-Z][A-Z0-9_]{1,63}$");

    public ConnectorDefinition {
        if (connectorKey == null || !KEBAB_CASE.matcher(connectorKey).matches()) {
            throw new IllegalArgumentException("connectorKey deve estar em kebab-case (3 a 64 caracteres)");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("name é obrigatório");
        }
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new IllegalArgumentException("baseUrl é obrigatório");
        }
        pathTemplate = (pathTemplate == null || pathTemplate.isBlank()) ? "/" : pathTemplate.trim();
        Objects.requireNonNull(httpMethod, "httpMethod é obrigatório");
        Objects.requireNonNull(authType, "authType é obrigatório");
        Objects.requireNonNull(fallbackPolicy, "fallbackPolicy é obrigatório");

        if (timeoutMs < 50 || timeoutMs > 3000) {
            throw new IllegalArgumentException("timeoutMs deve estar entre 50 e 3000");
        }
        if (cacheTtlSeconds < 0 || cacheTtlSeconds > 3600) {
            throw new IllegalArgumentException("cacheTtlSeconds deve estar entre 0 e 3600");
        }
        if (authType != ConnectorAuthType.NONE) {
            if (secretEnvVarName == null || !ENV_VAR_PATTERN.matcher(secretEnvVarName).matches()) {
                throw new IllegalArgumentException("secretEnvVarName inválido; informe apenas o nome da variável de ambiente (ex.: BUREAU_API_TOKEN)");
            }
        } else {
            secretEnvVarName = null;
        }
        name = name.trim();
        baseUrl = baseUrl.trim();
        defaultValues = defaultValues == null ? Map.of() : Map.copyOf(defaultValues);
        requestMapping = requestMapping == null ? Map.of() : Map.copyOf(requestMapping);
        responseMapping = responseMapping == null ? Map.of() : Map.copyOf(responseMapping);
    }
}
