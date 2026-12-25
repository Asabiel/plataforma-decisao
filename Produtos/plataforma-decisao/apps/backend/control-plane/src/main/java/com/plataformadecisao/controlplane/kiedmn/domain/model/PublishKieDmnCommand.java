package com.plataformadecisao.controlplane.kiedmn.domain.model;

import com.plataformadecisao.controlplane.kiedmn.domain.exception.InvalidKieEngineMetadataException;

/**
 * Comando de publicação de rascunho DMN (.dmn) em snapshot imutável.
 */
public record PublishKieDmnCommand(
    String engineKey,
    Long expectedDraftVersion,
    String releaseNotes,
    String idempotencyKey,
    String actorId,
    String correlationId,
    String approvedBy
) {

    public static final int MAX_IDEMPOTENCY_KEY_LENGTH = 128;

    public PublishKieDmnCommand(
        String engineKey,
        Long expectedDraftVersion,
        String releaseNotes,
        String idempotencyKey,
        String actorId,
        String correlationId
    ) {
        this(engineKey, expectedDraftVersion, releaseNotes, idempotencyKey, actorId, correlationId, null);
    }

    public PublishKieDmnCommand {
        if (expectedDraftVersion == null || expectedDraftVersion < 0) {
            throw new InvalidKieEngineMetadataException(
                "expectedDraftVersion",
                "A versão esperada do rascunho (expectedDraftVersion) é obrigatória e deve ser >= 0."
            );
        }
        releaseNotes = normalizeReleaseNotes(releaseNotes);
        idempotencyKey = normalizeIdempotencyKey(idempotencyKey);
        actorId = normalizeOptional(actorId, KieDmnSnapshot.MAX_PUBLISHED_BY_LENGTH);
        correlationId = normalizeOptional(correlationId, 64);
        approvedBy = normalizeOptional(approvedBy, KieDmnSnapshot.MAX_PUBLISHED_BY_LENGTH);
    }

    private static String normalizeReleaseNotes(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > KieDmnSnapshot.MAX_RELEASE_NOTES_LENGTH) {
            throw new InvalidKieEngineMetadataException(
                "releaseNotes",
                "Notas da versão devem ter no máximo %d caracteres."
                    .formatted(KieDmnSnapshot.MAX_RELEASE_NOTES_LENGTH)
            );
        }
        return trimmed;
    }

    private static String normalizeIdempotencyKey(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > MAX_IDEMPOTENCY_KEY_LENGTH) {
            throw new InvalidKieEngineMetadataException(
                "Idempotency-Key",
                "Idempotency-Key deve ter no máximo %d caracteres.".formatted(MAX_IDEMPOTENCY_KEY_LENGTH)
            );
        }
        return trimmed;
    }

    private static String normalizeOptional(String raw, int maxLength) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed.length() > maxLength ? trimmed.substring(0, maxLength) : trimmed;
    }
}
