package com.plataformadecisao.controlplane.kiedmn.domain.model;

import com.plataformadecisao.controlplane.kiedmn.domain.exception.InvalidKieEngineMetadataException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnDraftConcurrencyException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnPayloadTooLargeException;
import com.plataformadecisao.core.engine.EngineKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Objects;

/**
 * Agregado de domínio que representa o rascunho (.dmn) único em edição para um motor Apache KIE DMN (US-010, RN-014).
 */
public record KieDmnDraft(
    String id,
    EngineKey engineKey,
    String dmnXml,
    KieDmnModelSummary modelSummary,
    int xmlSizeBytes,
    Integer basedOnVersion,
    Long version,
    String updatedBy,
    Instant createdAt,
    Instant updatedAt
) {

    public static final int MAX_XML_BYTES = 512 * 1024;

    public KieDmnDraft {
        if (id == null || id.isBlank()) {
            throw new InvalidKieEngineMetadataException("id", "Identificador do rascunho DMN é obrigatório.");
        }
        id = id.trim();
        Objects.requireNonNull(engineKey, "engineKey é obrigatório.");
        if (dmnXml == null || dmnXml.isBlank()) {
            throw new InvalidKieEngineMetadataException("dmnXml", "Conteúdo XML do modelo DMN é obrigatório.");
        }
        Objects.requireNonNull(modelSummary, "modelSummary é obrigatório.");
        if (xmlSizeBytes <= 0) {
            throw new InvalidKieEngineMetadataException("xmlSizeBytes", "Tamanho em bytes do XML DMN deve ser positivo.");
        }
        if (xmlSizeBytes > MAX_XML_BYTES) {
            throw new KieDmnPayloadTooLargeException(xmlSizeBytes, MAX_XML_BYTES);
        }
        updatedBy = normalizeUpdatedBy(updatedBy);
        Objects.requireNonNull(createdAt, "createdAt é obrigatório.");
        Objects.requireNonNull(updatedAt, "updatedAt é obrigatório.");
    }

    public static int calculateUtf8SizeBytes(String dmnXml) {
        if (dmnXml == null || dmnXml.isBlank()) {
            throw new InvalidKieEngineMetadataException("dmnXml", "Conteúdo XML do modelo DMN é obrigatório.");
        }
        int bytes = dmnXml.getBytes(StandardCharsets.UTF_8).length;
        if (bytes > MAX_XML_BYTES) {
            throw new KieDmnPayloadTooLargeException(bytes, MAX_XML_BYTES);
        }
        return bytes;
    }

    public static KieDmnDraft createNew(
        String id,
        EngineKey engineKey,
        String dmnXml,
        KieDmnModelSummary modelSummary,
        String updatedBy,
        Instant now
    ) {
        int bytes = calculateUtf8SizeBytes(dmnXml);
        return new KieDmnDraft(id, engineKey, dmnXml, modelSummary, bytes, null, null, updatedBy, now, now);
    }

    public KieDmnDraft update(
        String newDmnXml,
        KieDmnModelSummary newSummary,
        Long expectedVersion,
        String actor,
        Instant now
    ) {
        if (expectedVersion == null || this.version == null || !this.version.equals(expectedVersion)) {
            throw new KieDmnDraftConcurrencyException(this.engineKey.value());
        }
        int bytes = calculateUtf8SizeBytes(newDmnXml);
        return new KieDmnDraft(
            this.id,
            this.engineKey,
            newDmnXml,
            newSummary,
            bytes,
            this.basedOnVersion,
            this.version,
            actor,
            this.createdAt,
            now
        );
    }

    private static String normalizeUpdatedBy(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
