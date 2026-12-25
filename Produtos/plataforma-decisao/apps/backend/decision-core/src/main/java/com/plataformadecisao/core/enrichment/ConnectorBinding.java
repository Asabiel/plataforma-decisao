package com.plataformadecisao.core.enrichment;

import java.util.Map;
import java.util.regex.Pattern;

/**
 * Vínculo entre um conector gerenciado e os campos de entrada de um motor.
 */
public record ConnectorBinding(
        String connectorKey,
        int order,
        boolean enabled,
        Map<String, String> fieldMappings
) {
    private static final Pattern KEBAB_CASE = Pattern.compile("^[a-z0-9][a-z0-9-]{1,62}[a-z0-9]$");

    public ConnectorBinding {
        if (connectorKey == null || !KEBAB_CASE.matcher(connectorKey).matches()) {
            throw new IllegalArgumentException("connectorKey deve estar em kebab-case");
        }
        if (order < 0) {
            throw new IllegalArgumentException("order não pode ser negativo");
        }
        fieldMappings = fieldMappings == null ? Map.of() : Map.copyOf(fieldMappings);
    }
}
