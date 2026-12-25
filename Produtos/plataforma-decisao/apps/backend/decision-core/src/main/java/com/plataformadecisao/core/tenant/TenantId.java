package com.plataformadecisao.core.tenant;

import java.util.regex.Pattern;

/**
 * Identificador lógico de tenant em {@code kebab-case}, retrocompatível com {@code "default"} (US-030, RN-031).
 */
public record TenantId(String value) {

    private static final Pattern PATTERN = Pattern.compile("^[a-z0-9]+(?:-[a-z0-9]+)*$");
    public static final TenantId DEFAULT = new TenantId("default");

    public TenantId {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("tenantId não pode ser vazio.");
        }
        if (value.length() < 2 || value.length() > 48 || !PATTERN.matcher(value).matches()) {
            throw new IllegalArgumentException(
                "tenantId inválido: '" + value + "'. Use kebab-case (2..48 caracteres, [a-z0-9-])."
            );
        }
    }

    public static TenantId ofNullable(String raw) {
        if (raw == null || raw.isBlank()) {
            return DEFAULT;
        }
        return new TenantId(raw.trim());
    }
}
