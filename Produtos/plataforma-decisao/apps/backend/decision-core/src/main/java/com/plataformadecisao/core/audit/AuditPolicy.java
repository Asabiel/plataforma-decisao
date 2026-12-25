package com.plataformadecisao.core.audit;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Política de auditoria e mascaramento LGPD propagada nos snapshots publicados (RN-008, RN-025).
 */
public record AuditPolicy(
    boolean enabled,
    double sampleRate,
    int retentionDays,
    MaskingStrategy maskingMode,
    List<String> maskedFields
) {

    public static final int DEFAULT_RETENTION_DAYS = 90;
    public static final int MAX_RETENTION_DAYS = 3650;

    public static final AuditPolicy DEFAULT = new AuditPolicy(
        true,
        1.0,
        DEFAULT_RETENTION_DAYS,
        MaskingStrategy.REDACT,
        List.of()
    );

    public AuditPolicy {
        if (Double.isNaN(sampleRate) || Double.isInfinite(sampleRate) || sampleRate < 0.0 || sampleRate > 1.0) {
            throw new IllegalArgumentException("auditPolicy.sampleRate deve estar entre 0.0 e 1.0.");
        }
        if (retentionDays < 1 || retentionDays > MAX_RETENTION_DAYS) {
            throw new IllegalArgumentException("auditPolicy.retentionDays deve estar entre 1 e " + MAX_RETENTION_DAYS + ".");
        }
        maskingMode = maskingMode == null ? MaskingStrategy.REDACT : maskingMode;
        if (maskedFields == null || maskedFields.isEmpty()) {
            maskedFields = List.of();
        } else {
            List<String> normalized = new ArrayList<>();
            Set<String> seen = new LinkedHashSet<>();
            for (String field : maskedFields) {
                if (field == null || field.isBlank()) {
                    throw new IllegalArgumentException("auditPolicy.maskedFields não aceita nomes vazios.");
                }
                String trimmed = field.trim();
                if (seen.add(trimmed)) {
                    normalized.add(trimmed);
                }
            }
            maskedFields = List.copyOf(normalized);
        }
    }

    public AuditPolicy mergeMaskedFields(Collection<String> additionalFields) {
        if (additionalFields == null || additionalFields.isEmpty()) {
            return this;
        }
        Set<String> merged = new LinkedHashSet<>(maskedFields);
        for (String field : additionalFields) {
            if (field != null && !field.isBlank()) {
                merged.add(field.trim());
            }
        }
        return new AuditPolicy(enabled, sampleRate, retentionDays, maskingMode, List.copyOf(merged));
    }

    public Set<String> maskedFieldSet() {
        return maskedFields.isEmpty() ? Set.of() : Set.copyOf(maskedFields);
    }
}
