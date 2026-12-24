package com.plataformadecisao.runtime.heartbeat.adapter.out.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.runtime.evaluation.RuntimeTestFixtures;
import com.plataformadecisao.runtime.heartbeat.domain.model.RuntimeHeartbeat;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.concurrent.CompletableFuture;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.kafka.core.KafkaOperations;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class KafkaHeartbeatPublisherAdapterTest {

    private static final Instant NOW = Instant.parse("2026-11-21T15:05:00Z");

    @Test
    @SuppressWarnings("unchecked")
    void shouldSerializeEnvelopeAndSendToKafkaWithPartitionKeyAndHeaders() throws Exception {
        KafkaOperations<String, String> kafkaOps = mock(KafkaOperations.class);
        ObjectProvider<KafkaOperations<String, String>> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(kafkaOps);
        when(kafkaOps.send(any(ProducerRecord.class))).thenReturn(CompletableFuture.completedFuture(null));

        KafkaHeartbeatPublisherAdapter adapter = new KafkaHeartbeatPublisherAdapter(
            provider,
            "plataforma-decisao.runtime.heartbeat.v1",
            1000L
        );
        RuntimeHeartbeat heartbeat = new RuntimeHeartbeat(
            new EngineKey("elegibilidade-credito"),
            "credito-1",
            4,
            RuntimeTestFixtures.FIXED_STARTED_AT,
            NOW,
            "172.18.0.10",
            37L,
            RuntimeHeartbeat.LIFECYCLE_SHUTDOWN,
            "k8s-node-1",
            "prod"
        );

        adapter.publish(heartbeat);

        ArgumentCaptor<ProducerRecord<String, String>> captor = ArgumentCaptor.forClass(ProducerRecord.class);
        verify(kafkaOps).send(captor.capture());
        ProducerRecord<String, String> sent = captor.getValue();

        assertThat(sent.topic()).isEqualTo("plataforma-decisao.runtime.heartbeat.v1");
        assertThat(sent.key()).isEqualTo("elegibilidade-credito:credito-1");
        assertThat(new String(sent.headers().lastHeader("eventType").value(), StandardCharsets.UTF_8))
            .isEqualTo("plataforma-decisao.runtime.heartbeat");
        assertThat(new String(sent.headers().lastHeader("engineKey").value(), StandardCharsets.UTF_8))
            .isEqualTo("elegibilidade-credito");

        JsonNode root = JsonMapper.builder().build().readTree(sent.value());
        assertThat(root.path("eventType").asString()).isEqualTo("plataforma-decisao.runtime.heartbeat");
        assertThat(root.path("eventVersion").asString()).isEqualTo("1.0");
        assertThat(root.path("source").asString()).isEqualTo("engine-runtime");
        assertThat(root.path("aggregateId").asString()).isEqualTo("credito-1");
        assertThat(root.path("payload").path("engineKey").asString()).isEqualTo("elegibilidade-credito");
        assertThat(root.path("payload").path("activeVersion").asInt()).isEqualTo(4);
        assertThat(root.path("payload").path("hostAddress").asString()).isEqualTo("172.18.0.10");
        assertThat(root.path("payload").path("executionsLastMinute").asLong()).isEqualTo(37L);
        assertThat(root.path("payload").path("lifecycleState").asString()).isEqualTo("SHUTDOWN");
        assertThat(root.path("payload").path("nodeName").asString()).isEqualTo("k8s-node-1");
        assertThat(root.path("payload").path("podNamespace").asString()).isEqualTo("prod");
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldThrowWhenKafkaOperationsMissingOrSendFails() {
        ObjectProvider<KafkaOperations<String, String>> emptyProvider = mock(ObjectProvider.class);
        KafkaHeartbeatPublisherAdapter adapter = new KafkaHeartbeatPublisherAdapter(
            emptyProvider,
            "plataforma-decisao.runtime.heartbeat.v1",
            500L
        );
        RuntimeHeartbeat hb = new RuntimeHeartbeat(
            new EngineKey("elegibilidade-credito"), "credito-1", null, RuntimeTestFixtures.FIXED_STARTED_AT, NOW, null
        );
        assertThatThrownBy(() -> adapter.publish(hb)).isInstanceOf(IllegalStateException.class);

        KafkaOperations<String, String> failingOps = mock(KafkaOperations.class);
        ObjectProvider<KafkaOperations<String, String>> failingProvider = mock(ObjectProvider.class);
        when(failingProvider.getIfAvailable()).thenReturn(failingOps);
        when(failingOps.send(any(ProducerRecord.class)))
            .thenReturn(CompletableFuture.failedFuture(new RuntimeException("broker down")));

        KafkaHeartbeatPublisherAdapter failingAdapter = new KafkaHeartbeatPublisherAdapter(
            failingProvider,
            "plataforma-decisao.runtime.heartbeat.v1",
            500L
        );
        assertThatThrownBy(() -> failingAdapter.publish(hb)).isInstanceOf(IllegalStateException.class);
    }
}
