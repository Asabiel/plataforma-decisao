package com.plataformadecisao.kieruntime.evaluation.adapter.in.messaging;

import com.plataformadecisao.core.audit.AuditPolicy;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieDmnSnapshotCandidate;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieRuntimeIdentity;
import java.time.Instant;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Converte payloads JSON do bootstrap HTTP ({@code /api/v1/kie-engines/{engineKey}/versions/latest})
 * e do envelope Kafka ({@code plataforma-decisao.kie.rules.published.v1}) para {@link KieDmnSnapshotCandidate}.
 */
@Component
public class KieRulePublishedJsonMapper {

    private final JsonMapper precisionJsonMapper;

    public KieRulePublishedJsonMapper() {
        this.precisionJsonMapper = JsonMapper.builder()
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .build();
    }

    public KieDmnSnapshotCandidate fromHttpSnapshotJson(String rawJson) {
        try {
            HttpKieSnapshotPayload dto = precisionJsonMapper.readValue(rawJson, HttpKieSnapshotPayload.class);
            if (dto == null || dto.engineKey() == null) {
                throw new KieSnapshotDeserializationException("Payload HTTP /versions/latest incompleto ou nulo.");
            }
            return new KieDmnSnapshotCandidate(
                null,
                new EngineKey(dto.engineKey()),
                requireVersion(dto.versionNumber()),
                dto.dmnXml(),
                dto.checksumSha256(),
                dto.publishedAt(),
                dto.auditPolicy()
            );
        } catch (KieSnapshotDeserializationException ex) {
            throw ex;
        } catch (JacksonException | IllegalArgumentException | NullPointerException ex) {
            throw new KieSnapshotDeserializationException(
                "Falha ao deserializar snapshot DMN HTTP: " + ex.getMessage(),
                ex
            );
        }
    }

    public KieDmnSnapshotCandidate fromKafkaEnvelopeJson(String rawJson) {
        try {
            KafkaKieEnvelopePayload envelope = precisionJsonMapper.readValue(rawJson, KafkaKieEnvelopePayload.class);
            if (envelope == null || envelope.payload() == null) {
                throw new KieSnapshotDeserializationException("Envelope Kafka DMN nulo ou sem payload.");
            }
            KafkaKieEventData payload = envelope.payload();
            if (payload.engineType() != null && !KieRuntimeIdentity.ENGINE_TYPE.equals(payload.engineType())) {
                throw new KieSnapshotDeserializationException(
                    "engineType incompatível com kie-engine-runtime: " + payload.engineType()
                );
            }
            String eventId = envelope.eventId() != null ? envelope.eventId() : payload.snapshotId();
            Instant publishedAt = payload.publishedAt() != null ? payload.publishedAt() : envelope.occurredAt();
            return new KieDmnSnapshotCandidate(
                eventId,
                new EngineKey(payload.engineKey()),
                requireVersion(payload.versionNumber()),
                payload.dmnXml(),
                payload.checksumSha256(),
                publishedAt,
                payload.auditPolicy()
            );
        } catch (KieSnapshotDeserializationException ex) {
            throw ex;
        } catch (JacksonException | IllegalArgumentException | NullPointerException ex) {
            throw new KieSnapshotDeserializationException(
                "Falha ao deserializar envelope Kafka DMN: " + ex.getMessage(),
                ex
            );
        }
    }

    private static int requireVersion(Integer versionNumber) {
        if (versionNumber == null || versionNumber < 1) {
            throw new KieSnapshotDeserializationException("versionNumber deve ser >= 1.");
        }
        return versionNumber;
    }

    record HttpKieSnapshotPayload(
        String snapshotId,
        String engineKey,
        Integer versionNumber,
        String dmnXml,
        String checksumSha256,
        Instant publishedAt,
        AuditPolicy auditPolicy
    ) {
    }

    record KafkaKieEnvelopePayload(
        String eventId,
        String eventType,
        Instant occurredAt,
        KafkaKieEventData payload
    ) {
    }

    record KafkaKieEventData(
        String snapshotId,
        String engineKey,
        String engineType,
        Integer versionNumber,
        String checksumSha256,
        String dmnXml,
        Instant publishedAt,
        AuditPolicy auditPolicy
    ) {
    }
}
