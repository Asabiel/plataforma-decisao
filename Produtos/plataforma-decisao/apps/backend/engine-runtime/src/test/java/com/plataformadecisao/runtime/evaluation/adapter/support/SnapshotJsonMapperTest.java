package com.plataformadecisao.runtime.evaluation.adapter.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.plataformadecisao.core.publication.RuleSnapshotChecksum;
import com.plataformadecisao.core.rule.DecisionTableDefinition;
import com.plataformadecisao.runtime.evaluation.RuntimeTestFixtures;
import com.plataformadecisao.runtime.evaluation.adapter.in.messaging.SnapshotDeserializationException;
import com.plataformadecisao.runtime.evaluation.domain.model.IncomingRuleSnapshot;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class SnapshotJsonMapperTest {

    private final SnapshotJsonMapper mapper = new SnapshotJsonMapper();

    @Test
    void shouldDeserializeHttpLatestSnapshotPreservingBigDecimalPrecisionAndChecksum() {
        String json = RuntimeTestFixtures.httpLatestSnapshotJson(
            "elegibilidade-credito",
            3,
            700,
            new BigDecimal("15000.75")
        );

        IncomingRuleSnapshot snapshot = mapper.fromHttpSnapshotJson(json);

        assertThat(snapshot.eventId()).isNull();
        assertThat(snapshot.engineKey().value()).isEqualTo("elegibilidade-credito");
        assertThat(snapshot.versionNumber()).isEqualTo(3);
        DecisionTableDefinition table = (DecisionTableDefinition) snapshot.ruleDefinition();
        assertThat(table.rules().getFirst().outputs().get("limiteAprovado")).isInstanceOf(BigDecimal.class);
        assertThat((BigDecimal) table.rules().getFirst().outputs().get("limiteAprovado"))
            .isEqualByComparingTo("15000.75");
        assertThat(RuleSnapshotChecksum.computeSha256(snapshot.contract(), snapshot.ruleDefinition()))
            .isEqualTo(snapshot.checksumSha256());
    }

    @Test
    void shouldDeserializeKafkaEnvelopeUsingFallbackEventIdAndPublishedAt() {
        String json = RuntimeTestFixtures.kafkaPublishedEnvelopeJson(
            null,
            "elegibilidade-credito",
            4,
            720,
            new BigDecimal("22000.50"),
            null
        );

        IncomingRuleSnapshot snapshot = mapper.fromKafkaEnvelopeJson(json);

        assertThat(snapshot.eventId()).isEqualTo("snap-elegibilidade-credito-v4");
        assertThat(snapshot.engineKey().value()).isEqualTo("elegibilidade-credito");
        assertThat(snapshot.versionNumber()).isEqualTo(4);
        assertThat(snapshot.publishedAt()).isEqualTo(RuntimeTestFixtures.FIXED_PUBLISHED_AT);
        assertThat(RuleSnapshotChecksum.computeSha256(snapshot.contract(), snapshot.ruleDefinition()))
            .isEqualTo(snapshot.checksumSha256());
    }

    @Test
    void shouldThrowSnapshotDeserializationExceptionForInvalidOrUnsupportedPayloads() {
        assertThatThrownBy(() -> mapper.fromHttpSnapshotJson("{malformed"))
            .isInstanceOf(SnapshotDeserializationException.class);
        assertThatThrownBy(() -> mapper.fromHttpSnapshotJson("{\"engineKey\":\"elegibilidade-credito\"}"))
            .isInstanceOf(SnapshotDeserializationException.class);
        assertThatThrownBy(() -> mapper.fromKafkaEnvelopeJson("{\"eventId\":\"1\"}"))
            .isInstanceOf(SnapshotDeserializationException.class);

        String unsupportedRuleType = RuntimeTestFixtures.httpLatestSnapshotJson(
            "elegibilidade-credito", 1, 700, new BigDecimal("5000")
        ).replace("\"DECISION_TABLE\"", "\"GROOVY_SCRIPT\"");
        assertThatThrownBy(() -> mapper.fromHttpSnapshotJson(unsupportedRuleType))
            .isInstanceOf(SnapshotDeserializationException.class);
    }
}
