package com.plataformadecisao.controlplane.topology.adapter.in.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.plataformadecisao.controlplane.topology.domain.model.TopologyEngineType;
import com.plataformadecisao.controlplane.topology.domain.port.in.RecordHeartbeatUseCase.RecordHeartbeatCommand;
import org.junit.jupiter.api.Test;

class HeartbeatJsonMapperTest {

    private final HeartbeatJsonMapper mapper = new HeartbeatJsonMapper();

    @Test
    void shouldDeserializeLegacyEnvelopeAsNativeAndKieEnvelopeAsApacheKieDmn() {
        String legacyJson = """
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

        RecordHeartbeatCommand legacyCmd = mapper.fromEnvelopeJson(legacyJson);
        assertThat(legacyCmd.engineType()).isEqualTo(TopologyEngineType.NATIVE);
        assertThat(legacyCmd.engineKey()).isEqualTo("elegibilidade-credito");
        assertThat(legacyCmd.instanceId()).isEqualTo("credito-1");
        assertThat(legacyCmd.activeVersion()).isEqualTo(3);
        assertThat(legacyCmd.timestamp()).hasToString("2026-11-21T15:00:00Z");
        assertThat(legacyCmd.hostAddress()).isEqualTo("172.18.0.10");

        String kieJson = """
            {
              "eventId": "evt-hb-2",
              "eventType": "plataforma-decisao.runtime.heartbeat",
              "eventVersion": "1.0",
              "occurredAt": "2026-12-21T15:00:00Z",
              "source": "kie-engine-runtime",
              "payload": {
                "engineType": "APACHE_KIE_DMN",
                "engineKey": "credito-scorecard-dmn",
                "instanceId": "kie-credito-1",
                "activeVersion": 2,
                "startedAt": "2026-12-21T14:00:00Z",
                "timestamp": "2026-12-21T15:00:00Z",
                "hostAddress": "pd-kie-runtime-credito-1",
                "compilationTimeMs": 145.2
              }
            }
            """;

        RecordHeartbeatCommand kieCmd = mapper.fromEnvelopeJson(kieJson);
        assertThat(kieCmd.engineType()).isEqualTo(TopologyEngineType.APACHE_KIE_DMN);
        assertThat(kieCmd.engineKey()).isEqualTo("credito-scorecard-dmn");
        assertThat(kieCmd.instanceId()).isEqualTo("kie-credito-1");
        assertThat(kieCmd.executionsLastMinute()).isZero();
        assertThat(kieCmd.lifecycleState()).isEqualTo(com.plataformadecisao.controlplane.topology.domain.model.HeartbeatLifecycleState.RUNNING);
        assertThat(legacyCmd.executionsLastMinute()).isZero();
        assertThat(legacyCmd.lifecycleState()).isEqualTo(com.plataformadecisao.controlplane.topology.domain.model.HeartbeatLifecycleState.RUNNING);

        String enrichedJson = """
            {
              "eventId": "evt-hb-3",
              "occurredAt": "2026-12-21T15:05:00Z",
              "payload": {
                "engineType": "APACHE_KIE_DMN",
                "engineKey": "credito-scorecard-dmn",
                "instanceId": "kie-credito-1",
                "activeVersion": 2,
                "startedAt": "2026-12-21T14:00:00Z",
                "timestamp": "2026-12-21T15:05:00Z",
                "hostAddress": "10.0.0.5",
                "executionsLastMinute": 142,
                "lifecycleState": "SHUTDOWN",
                "nodeName": "k8s-node-1",
                "podNamespace": "prod"
              }
            }
            """;
        RecordHeartbeatCommand enrichedCmd = mapper.fromEnvelopeJson(enrichedJson);
        assertThat(enrichedCmd.executionsLastMinute()).isEqualTo(142L);
        assertThat(enrichedCmd.lifecycleState()).isEqualTo(com.plataformadecisao.controlplane.topology.domain.model.HeartbeatLifecycleState.SHUTDOWN);
        assertThat(enrichedCmd.nodeName()).isEqualTo("k8s-node-1");
        assertThat(enrichedCmd.podNamespace()).isEqualTo("prod");
    }

    @Test
    void shouldRejectNegativeExecutionsOrInvalidLifecycleState() {
        assertThatThrownBy(() -> mapper.fromEnvelopeJson("""
            {
              "eventId": "evt-hb-neg",
              "payload": {
                "engineKey": "elegibilidade-credito",
                "instanceId": "pod-1",
                "startedAt": "2026-12-21T14:00:00Z",
                "timestamp": "2026-12-21T15:00:00Z",
                "executionsLastMinute": -5
              }
            }
            """)).isInstanceOf(HeartbeatDeserializationException.class);
        assertThatThrownBy(() -> mapper.fromEnvelopeJson("""
            {
              "eventId": "evt-hb-state",
              "payload": {
                "engineKey": "elegibilidade-credito",
                "instanceId": "pod-1",
                "startedAt": "2026-12-21T14:00:00Z",
                "timestamp": "2026-12-21T15:00:00Z",
                "lifecycleState": "TERMINANDO"
              }
            }
            """)).isInstanceOf(HeartbeatDeserializationException.class);
    }

    @Test
    void shouldRejectMalformedEmptyIncompleteOrInvalidEngineTypeHeartbeatPayloads() {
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
        assertThatThrownBy(() -> mapper.fromEnvelopeJson("""
            {
              "eventId": "evt-hb-bad",
              "payload": {
                "engineType": "TIPO_DESCONHECIDO",
                "engineKey": "credito-scorecard-dmn",
                "instanceId": "kie-1",
                "startedAt": "2026-12-21T14:00:00Z",
                "timestamp": "2026-12-21T15:00:00Z"
              }
            }
            """)).isInstanceOf(HeartbeatDeserializationException.class);
    }
}
