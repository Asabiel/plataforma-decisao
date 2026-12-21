package com.plataformadecisao.controlplane.kiedmn.adapter.out.messaging;

import static com.plataformadecisao.controlplane.kiedmn.KieEngineFixtures.KIE_ENGINE_KEY;
import static com.plataformadecisao.controlplane.kiedmn.KieEngineFixtures.MODEL_NAME;
import static com.plataformadecisao.controlplane.kiedmn.KieEngineFixtures.NAMESPACE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnModelSummary;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnSnapshot;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KiePublicationDispatch;
import com.plataformadecisao.core.publication.DmnSnapshotChecksum;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class KafkaKieDmnPublishedEventPublisherAdapterTest {

    private static final Instant NOW = Instant.parse("2026-11-22T22:50:00Z");
    private static final String XML = "<definitions name=\"CreditoPF\"><decision name=\"Classificacao\"/></definitions>";

    @Test
    @DisplayName("CT-01: deve publicar envelope Kafka no tópico DMN dedicado com partition key e headers UTF-8")
    @SuppressWarnings("unchecked")
    void devePublicarEnvelopeNoTopicoDmn() {
        KafkaTemplate<String, String> kafkaTemplate = mock(KafkaTemplate.class);
        JsonMapper jsonMapper = JsonMapper.builder().build();
        var adapter = new KafkaKieDmnPublishedEventPublisherAdapter(
            kafkaTemplate,
            jsonMapper,
            "plataforma-decisao.kie.rules.published.v1",
            5
        );

        ArgumentCaptor<ProducerRecord<String, String>> captor = ArgumentCaptor.forClass(ProducerRecord.class);
        when(kafkaTemplate.send(captor.capture()))
            .thenReturn(CompletableFuture.completedFuture(mock(SendResult.class)));

        KieDmnSnapshot snapshot = new KieDmnSnapshot(
            "snap-1",
            KIE_ENGINE_KEY,
            3,
            XML,
            new KieDmnModelSummary(NAMESPACE, MODEL_NAME, List.of("Classificacao"), List.of("score")),
            XML.length(),
            DmnSnapshotChecksum.computeSha256(XML),
            "Notas v3",
            KiePublicationDispatch.pending("evt-99"),
            "ana",
            NOW
        );

        adapter.publish(snapshot, "corr-123");

        ProducerRecord<String, String> sent = captor.getValue();
        assertThat(sent.topic()).isEqualTo("plataforma-decisao.kie.rules.published.v1");
        assertThat(sent.key()).isEqualTo("credito-dmn");
        assertThat(header(sent, "eventId")).isEqualTo("evt-99");
        assertThat(header(sent, "eventType")).isEqualTo("plataforma-decisao.kie.rules.published");
        assertThat(header(sent, "correlationId")).isEqualTo("corr-123");
        assertThat(header(sent, "engineKey")).isEqualTo("credito-dmn");
        assertThat(header(sent, "engineType")).isEqualTo("APACHE_KIE_DMN");
        assertThat(header(sent, "contentType")).isEqualTo("application/json");

        JsonNode root = jsonMapper.readTree(sent.value());
        assertThat(root.path("eventVersion").asText()).isEqualTo("1.0");
        assertThat(root.path("aggregateId").asText()).isEqualTo("credito-dmn");
        assertThat(root.path("payload").path("versionNumber").asInt()).isEqualTo(3);
        assertThat(root.path("payload").path("dmnXml").asText()).isEqualTo(XML);
        assertThat(root.path("payload").path("engineType").asText()).isEqualTo("APACHE_KIE_DMN");
    }

    @Test
    @DisplayName("CT-05: deve encapsular falhas síncronas de envio em IllegalStateException")
    @SuppressWarnings("unchecked")
    void deveEncapsularFalhaDeEnvio() {
        KafkaTemplate<String, String> kafkaTemplate = mock(KafkaTemplate.class);
        var adapter = new KafkaKieDmnPublishedEventPublisherAdapter(
            kafkaTemplate,
            JsonMapper.builder().build(),
            "plataforma-decisao.kie.rules.published.v1",
            5
        );
        CompletableFuture<SendResult<String, String>> failed = new CompletableFuture<>();
        failed.completeExceptionally(new RuntimeException("Kafka broker down"));
        when(kafkaTemplate.send(any(ProducerRecord.class))).thenReturn(failed);

        KieDmnSnapshot snapshot = new KieDmnSnapshot(
            "snap-1",
            KIE_ENGINE_KEY,
            1,
            XML,
            new KieDmnModelSummary(NAMESPACE, MODEL_NAME, List.of("Classificacao"), List.of()),
            XML.length(),
            DmnSnapshotChecksum.computeSha256(XML),
            null,
            KiePublicationDispatch.pending("evt-1"),
            null,
            NOW
        );

        assertThatThrownBy(() -> adapter.publish(snapshot, " "))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("credito-dmn");
    }

    private static String header(ProducerRecord<String, String> record, String key) {
        return new String(record.headers().lastHeader(key).value(), StandardCharsets.UTF_8);
    }
}
