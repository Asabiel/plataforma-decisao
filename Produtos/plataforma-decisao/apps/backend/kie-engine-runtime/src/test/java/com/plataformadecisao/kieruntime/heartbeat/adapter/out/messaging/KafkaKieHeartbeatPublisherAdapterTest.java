package com.plataformadecisao.kieruntime.heartbeat.adapter.out.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.kieruntime.evaluation.KieRuntimeTestFixtures;
import com.plataformadecisao.kieruntime.heartbeat.domain.model.KieRuntimeHeartbeat;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.kafka.core.KafkaOperations;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class KafkaKieHeartbeatPublisherAdapterTest {

    @SuppressWarnings("unchecked")
    @Test
    void devePublicarEnvelopeKieComHeadersEPartitionKeyComposta() {
        KafkaOperations<String, String> kafkaOps = mock(KafkaOperations.class);
        ObjectProvider<KafkaOperations<String, String>> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(kafkaOps);
        when(kafkaOps.send(any(ProducerRecord.class))).thenReturn(CompletableFuture.completedFuture(null));

        KafkaKieHeartbeatPublisherAdapter adapter = new KafkaKieHeartbeatPublisherAdapter(
            provider, "plataforma-decisao.runtime.heartbeat.v1", 500
        );
        KieRuntimeHeartbeat hb = new KieRuntimeHeartbeat(
            "APACHE_KIE_DMN",
            new EngineKey("credito-scorecard-dmn"),
            "kie-credito-1",
            3,
            KieRuntimeTestFixtures.NOW.minusSeconds(30),
            KieRuntimeTestFixtures.NOW,
            "10.0.0.2",
            88.2,
            91L,
            KieRuntimeHeartbeat.LIFECYCLE_SHUTDOWN,
            "k8s-node-dmn",
            "prod"
        );

        adapter.publish(hb);

        ArgumentCaptor<ProducerRecord<String, String>> captor = ArgumentCaptor.forClass(ProducerRecord.class);
        verify(kafkaOps).send(captor.capture());
        ProducerRecord<String, String> record = captor.getValue();
        assertThat(record.topic()).isEqualTo("plataforma-decisao.runtime.heartbeat.v1");
        assertThat(record.key()).isEqualTo("APACHE_KIE_DMN:credito-scorecard-dmn:kie-credito-1");
        assertThat(new String(record.headers().lastHeader("engineType").value(), StandardCharsets.UTF_8))
            .isEqualTo("APACHE_KIE_DMN");

        JsonNode json = JsonMapper.builder().build().readTree(record.value());
        assertThat(json.path("source").asString()).isEqualTo("kie-engine-runtime");
        assertThat(json.path("payload").path("engineType").asString()).isEqualTo("APACHE_KIE_DMN");
        assertThat(json.path("payload").path("compilationTimeMs").asDouble()).isEqualTo(88.2);
        assertThat(json.path("payload").path("executionsLastMinute").asLong()).isEqualTo(91L);
        assertThat(json.path("payload").path("lifecycleState").asString()).isEqualTo("SHUTDOWN");
        assertThat(json.path("payload").path("nodeName").asString()).isEqualTo("k8s-node-dmn");
        assertThat(json.path("payload").path("podNamespace").asString()).isEqualTo("prod");
    }
}
