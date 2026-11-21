package com.plataformadecisao.controlplane.publication.adapter.out.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.plataformadecisao.controlplane.publication.domain.model.PublicationDispatch;
import com.plataformadecisao.controlplane.publication.domain.model.RuleSnapshot;
import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.engine.FieldType;
import com.plataformadecisao.core.engine.InputFieldDefinition;
import com.plataformadecisao.core.engine.OutputFieldDefinition;
import com.plataformadecisao.core.rule.ConditionOperator;
import com.plataformadecisao.core.rule.DecisionRule;
import com.plataformadecisao.core.rule.DecisionTableDefinition;
import com.plataformadecisao.core.rule.HitPolicy;
import com.plataformadecisao.core.rule.RuleCondition;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.header.Header;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class KafkaRulePublishedEventPublisherAdapterTest {

    private static final Instant NOW = Instant.parse("2026-11-20T19:00:00Z");

    private static RuleSnapshot snapshot() {
        return new RuleSnapshot(
            "snap-v3",
            new EngineKey("elegibilidade-credito"),
            3,
            new EngineContract(
                List.of(new InputFieldDefinition("scoreCredito", FieldType.NUMBER, true, "Score 0-1000")),
                List.of(new OutputFieldDefinition("aprovado", FieldType.BOOLEAN, "Aprovado"))
            ),
            new DecisionTableDefinition(
                HitPolicy.PRIORITY,
                List.of(new DecisionRule(
                    "regra-vip",
                    0,
                    100,
                    "Score alto",
                    true,
                    List.of(new RuleCondition("scoreCredito", ConditionOperator.GREATER_OR_EQUAL, new BigDecimal("750"))),
                    Map.of("aprovado", true)
                )),
                Map.of("aprovado", false)
            ),
            "d".repeat(64),
            "Ajuste score",
            PublicationDispatch.pending("evt-uuid-3"),
            "analista.credito",
            NOW
        );
    }

    @Test
    @DisplayName("RN-007: deve enviar ProducerRecord com partition key engineKey, headers UTF-8 e envelope JSON completo")
    @SuppressWarnings("unchecked")
    void shouldPublishEnvelopeWithPartitionKeyAndHeaders() throws Exception {
        KafkaTemplate<String, String> kafkaTemplate = mock(KafkaTemplate.class);
        JsonMapper jsonMapper = JsonMapper.builder().build();
        KafkaRulePublishedEventPublisherAdapter adapter = new KafkaRulePublishedEventPublisherAdapter(
            kafkaTemplate,
            jsonMapper,
            "plataforma-decisao.rules.published.v1",
            5
        );
        CompletableFuture<SendResult<String, String>> completed = CompletableFuture.completedFuture(null);
        when(kafkaTemplate.send(any(ProducerRecord.class))).thenReturn(completed);

        adapter.publish(snapshot(), "corr-123");

        ArgumentCaptor<ProducerRecord<String, String>> recordCaptor = ArgumentCaptor.forClass(ProducerRecord.class);
        verify(kafkaTemplate).send(recordCaptor.capture());

        ProducerRecord<String, String> sent = recordCaptor.getValue();
        assertThat(sent.topic()).isEqualTo("plataforma-decisao.rules.published.v1");
        assertThat(sent.key()).isEqualTo("elegibilidade-credito");
        assertThat(headerValue(sent, "eventId")).isEqualTo("evt-uuid-3");
        assertThat(headerValue(sent, "eventType")).isEqualTo("plataforma-decisao.rules.published");
        assertThat(headerValue(sent, "correlationId")).isEqualTo("corr-123");
        assertThat(headerValue(sent, "engineKey")).isEqualTo("elegibilidade-credito");
        assertThat(headerValue(sent, "contentType")).isEqualTo("application/json");

        JsonNode root = jsonMapper.readTree(sent.value());
        assertThat(root.path("eventId").asText()).isEqualTo("evt-uuid-3");
        assertThat(root.path("eventVersion").asText()).isEqualTo("1.0");
        assertThat(root.path("source").asText()).isEqualTo("control-plane");
        assertThat(root.path("aggregateId").asText()).isEqualTo("elegibilidade-credito");
        assertThat(root.path("payload").path("snapshotId").asText()).isEqualTo("snap-v3");
        assertThat(root.path("payload").path("versionNumber").asInt()).isEqualTo(3);
        assertThat(root.path("payload").path("checksumSha256").asText()).isEqualTo("d".repeat(64));
        assertThat(root.path("payload").path("contractSnapshot").path("inputFields").get(0).path("name").asText())
            .isEqualTo("scoreCredito");
        assertThat(root.path("payload").path("ruleDefinition").path("hitPolicy").asText()).isEqualTo("PRIORITY");
    }

    @Test
    @DisplayName("Deve propagar falha síncrona do broker Kafka para acionamento do Embedded Outbox")
    @SuppressWarnings("unchecked")
    void shouldThrowIllegalStateOnBrokerFailure() {
        KafkaTemplate<String, String> kafkaTemplate = mock(KafkaTemplate.class);
        JsonMapper jsonMapper = JsonMapper.builder().build();
        KafkaRulePublishedEventPublisherAdapter adapter = new KafkaRulePublishedEventPublisherAdapter(
            kafkaTemplate,
            jsonMapper,
            "plataforma-decisao.rules.published.v1",
            1
        );
        CompletableFuture<SendResult<String, String>> failed = new CompletableFuture<>();
        failed.completeExceptionally(new RuntimeException("Broker down"));
        when(kafkaTemplate.send(any(ProducerRecord.class))).thenReturn(failed);

        assertThatThrownBy(() -> adapter.publish(snapshot(), null))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Falha ao publicar evento no Kafka");
    }

    private static String headerValue(ProducerRecord<String, String> record, String key) {
        Header header = record.headers().lastHeader(key);
        assertThat(header).isNotNull();
        return new String(header.value(), StandardCharsets.UTF_8);
    }
}
