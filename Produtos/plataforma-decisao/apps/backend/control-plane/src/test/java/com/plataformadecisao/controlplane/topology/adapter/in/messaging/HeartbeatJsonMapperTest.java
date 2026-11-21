package com.plataformadecisao.controlplane.topology.adapter.in.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.plataformadecisao.controlplane.topology.domain.port.in.RecordHeartbeatUseCase.RecordHeartbeatCommand;
import org.junit.jupiter.api.Test;

class HeartbeatJsonMapperTest {

    private final HeartbeatJsonMapper mapper = new HeartbeatJsonMapper();

    @Test
    void shouldDeserializeValidEnvelopeAndFallbackTimestampFromOccurredAt() {
        String json = """
            {
              "eventId": "evt-hb-1",
              "eventType": "plataforma-decisao.runtime.heartbeat",
              "eventVersion": "1.0",
              "occurredAt": "2026-11-21T15:00:00Z",
              "source": "engine-runtime",
              "payload": {
                "engineKey": "elegibilidade-credito",
                "instanceId": "credito-1",
                "activeVersion": 3,
                "startedAt": "2026-11-21T14:00:00Z",
                "hostAddress": "172.18.0.10"
              }
            }
            """;

        RecordHeartbeatCommand cmd = mapper.fromEnvelopeJson(json);

        assertThat(cmd.engineKey()).isEqualTo("elegibilidade-credito");
        assertThat(cmd.instanceId()).isEqualTo("credito-1");
        assertThat(cmd.activeVersion()).isEqualTo(3);
        assertThat(cmd.timestamp()).hasToString("2026-11-21T15:00:00Z");
        assertThat(cmd.hostAddress()).isEqualTo("172.18.0.10");
    }

    @Test
    void shouldRejectMalformedEmptyOrIncompleteHeartbeatPayloads() {
        assertThatThrownBy(() -> mapper.fromEnvelopeJson(null))
            .isInstanceOf(HeartbeatDeserializationException.class);
        assertThatThrownBy(() -> mapper.fromEnvelopeJson("  "))
            .isInstanceOf(HeartbeatDeserializationException.class);
        assertThatThrownBy(() -> mapper.fromEnvelopeJson("{invalid-json"))
            .isInstanceOf(HeartbeatDeserializationException.class);
        assertThatThrownBy(() -> mapper.fromEnvelopeJson("{\"eventId\":\"1\"}"))
            .isInstanceOf(HeartbeatDeserializationException.class);
        assertThatThrownBy(() -> mapper.fromEnvelopeJson("""
            {"payload":{"engineKey":"elegibilidade-credito"}}
            """)).isInstanceOf(HeartbeatDeserializationException.class);
    }
}
