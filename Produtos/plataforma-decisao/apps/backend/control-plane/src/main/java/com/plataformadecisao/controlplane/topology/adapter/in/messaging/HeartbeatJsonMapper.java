package com.plataformadecisao.controlplane.topology.adapter.in.messaging;

import com.plataformadecisao.controlplane.topology.domain.model.HeartbeatLifecycleState;
import com.plataformadecisao.controlplane.topology.domain.model.TopologyEngineType;
import com.plataformadecisao.controlplane.topology.domain.port.in.RecordHeartbeatUseCase.RecordHeartbeatCommand;
import java.time.Instant;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Desserializa envelopes JSON {@code 1.0} do tópico {@code plataforma-decisao.runtime.heartbeat.v1},
 * aplicando {@code NATIVE} como default quando {@code engineType} está ausente (retrocompatibilidade US-006).
 */
@Component
public class HeartbeatJsonMapper {

    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    public RecordHeartbeatCommand fromEnvelopeJson(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            throw new HeartbeatDeserializationException("Payload de heartbeat vazio ou nulo.");
        }
        try {
            HeartbeatEnvelope envelope = jsonMapper.readValue(rawJson, HeartbeatEnvelope.class);
            if (envelope == null || envelope.payload() == null) {
                throw new HeartbeatDeserializationException("Envelope de heartbeat nulo ou sem objeto payload.");
            }
            HeartbeatPayload data = envelope.payload();
            Instant timestamp = data.timestamp() != null ? data.timestamp() : envelope.occurredAt();
            if (data.engineKey() == null || data.instanceId() == null || data.startedAt() == null || timestamp == null) {
                throw new HeartbeatDeserializationException(
                    "Campos obrigatórios de heartbeat ausentes (engineKey, instanceId, startedAt, timestamp)."
                );
            }
            TopologyEngineType engineType = TopologyEngineType.fromRawOrDefault(data.engineType());
            long executionsLastMinute = data.executionsLastMinute() == null ? 0L : data.executionsLastMinute();
            if (executionsLastMinute < 0L) {
                throw new HeartbeatDeserializationException(
                    "executionsLastMinute não pode ser negativo: " + executionsLastMinute
                );
            }
            HeartbeatLifecycleState lifecycleState = HeartbeatLifecycleState.fromRawOrDefault(data.lifecycleState());
            return new RecordHeartbeatCommand(
                engineType,
                data.engineKey(),
                data.instanceId(),
                data.activeVersion(),
                data.startedAt(),
                timestamp,
                data.hostAddress(),
                executionsLastMinute,
                lifecycleState,
                data.nodeName(),
                data.podNamespace()
            );
        } catch (HeartbeatDeserializationException ex) {
            throw ex;
        } catch (JacksonException | IllegalArgumentException ex) {
            throw new HeartbeatDeserializationException("JSON ou engineType inválido no evento de heartbeat: " + ex.getMessage(), ex);
        }
    }

    record HeartbeatEnvelope(
        String eventId,
        String eventType,
        String eventVersion,
        Instant occurredAt,
        String source,
        String correlationId,
        String aggregateId,
        HeartbeatPayload payload
    ) {
    }

    record HeartbeatPayload(
        String engineType,
        String engineKey,
        String instanceId,
        Integer activeVersion,
        Instant startedAt,
        Instant timestamp,
        String hostAddress,
        Double compilationTimeMs,
        Long executionsLastMinute,
        String lifecycleState,
        String nodeName,
        String podNamespace
    ) {
    }
}
