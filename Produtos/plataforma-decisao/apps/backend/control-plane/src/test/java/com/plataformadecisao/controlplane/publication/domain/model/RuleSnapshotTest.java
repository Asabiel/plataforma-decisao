package com.plataformadecisao.controlplane.publication.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.plataformadecisao.controlplane.engine.domain.exception.InvalidEngineMetadataException;
import com.plataformadecisao.controlplane.publication.domain.port.in.ListPublishedVersionsUseCase.ListPublishedVersionsQuery;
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
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class RuleSnapshotTest {

    private static final Instant T0 = Instant.parse("2026-11-20T19:00:00Z");
    private static final String SHA = "a".repeat(64);

    static EngineContract contract() {
        return new EngineContract(
            List.of(new InputFieldDefinition("score", FieldType.NUMBER, true, "Score")),
            List.of(new OutputFieldDefinition("aprovado", FieldType.BOOLEAN, "Aprovado"))
        );
    }

    static DecisionTableDefinition decisionTable(boolean secondEnabled) {
        return new DecisionTableDefinition(
            HitPolicy.PRIORITY,
            List.of(
                new DecisionRule(
                    "r1",
                    0,
                    100,
                    "Regra 1",
                    true,
                    List.of(new RuleCondition("score", ConditionOperator.GREATER_OR_EQUAL, 700)),
                    Map.of("aprovado", true)
                ),
                new DecisionRule(
                    "r2",
                    1,
                    10,
                    "Regra 2",
                    secondEnabled,
                    List.of(new RuleCondition("score", ConditionOperator.LESS_THAN, 500)),
                    Map.of("aprovado", false)
                )
            ),
            Map.of("aprovado", false)
        );
    }

    @Test
    @DisplayName("Deve construir snapshot imutável, calcular resumo e preservar eventId nas transições do outbox")
    void shouldBuildImmutableSnapshotAndTransitionOutboxDispatch() {
        PublicationDispatch pending = PublicationDispatch.pending("evt-1");
        assertThat(pending.status()).isEqualTo(PublicationDispatchStatus.PENDING);
        assertThat(pending.attempts()).isZero();

        PublicationDispatch retry1 = pending.markAttemptFailed(T0.plusSeconds(1), "Broker offline", 2);
        assertThat(retry1.status()).isEqualTo(PublicationDispatchStatus.PENDING);
        assertThat(retry1.attempts()).isEqualTo(1);
        assertThat(retry1.lastError()).isEqualTo("Broker offline");

        PublicationDispatch failed = retry1.markAttemptFailed(T0.plusSeconds(5), "x".repeat(1200), 2);
        assertThat(failed.status()).isEqualTo(PublicationDispatchStatus.FAILED);
        assertThat(failed.attempts()).isEqualTo(2);
        assertThat(failed.lastError()).hasSize(1000);

        PublicationDispatch sent = retry1.markSent(T0.plusSeconds(6));
        assertThat(sent.status()).isEqualTo(PublicationDispatchStatus.SENT);
        assertThat(sent.attempts()).isEqualTo(2);
        assertThat(sent.publishedToKafkaAt()).isEqualTo(T0.plusSeconds(6));
        assertThat(sent.lastError()).isNull();

        RuleSnapshot snapshot = new RuleSnapshot(
            "snap-1",
            new EngineKey("credito-pf"),
            3,
            contract(),
            decisionTable(false),
            SHA,
            "  Notas de release  ",
            pending,
            "analista.pf",
            T0
        );
        RuleSnapshot updated = snapshot.withPublicationDispatch(sent);
        assertThat(updated.publicationDispatch()).isEqualTo(sent);
        assertThat(snapshot.publicationDispatch()).isEqualTo(pending);

        RuleVersionSummary summary = updated.toSummary();
        assertThat(summary.versionNumber()).isEqualTo(3);
        assertThat(summary.ruleCount()).isEqualTo(2);
        assertThat(summary.activeRuleCount()).isEqualTo(1);
        assertThat(summary.publicationStatus()).isEqualTo(PublicationDispatchStatus.SENT);
        assertThat(summary.releaseNotes()).isEqualTo("Notas de release");
    }

    @Test
    @DisplayName("Deve rejeitar argumentos inválidos nos modelos e queries do domínio")
    void shouldValidateModelAndQueryBoundaries() {
        PublicationDispatch dispatch = PublicationDispatch.pending("evt-1");

        assertThatThrownBy(() -> new PublicationDispatch(" ", PublicationDispatchStatus.PENDING, 0, null, null, null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PublicationDispatch("e", PublicationDispatchStatus.PENDING, -1, null, null, null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> dispatch.markAttemptFailed(T0, "err", 0))
            .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> new RuleSnapshot(
            "",
            new EngineKey("credito-pf"),
            1,
            contract(),
            decisionTable(true),
            SHA,
            null,
            dispatch,
            null,
            T0
        )).isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> new RuleSnapshot(
            "snap-1",
            new EngineKey("credito-pf"),
            0,
            contract(),
            decisionTable(true),
            SHA,
            null,
            dispatch,
            null,
            T0
        )).isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> new RuleSnapshot(
            "snap-1",
            new EngineKey("credito-pf"),
            1,
            contract(),
            decisionTable(true),
            " ",
            null,
            dispatch,
            null,
            T0
        )).isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> new RuleSnapshot(
            "snap-1",
            new EngineKey("credito-pf"),
            1,
            contract(),
            decisionTable(true),
            SHA,
            "x".repeat(501),
            dispatch,
            null,
            T0
        )).isInstanceOf(InvalidEngineMetadataException.class);

        assertThatThrownBy(() -> new PublishRuleCommand("credito-pf", null, null, null, null, null))
            .isInstanceOf(InvalidEngineMetadataException.class);
        assertThatThrownBy(() -> new PublishRuleCommand("credito-pf", -1L, null, null, null, null))
            .isInstanceOf(InvalidEngineMetadataException.class);
        assertThatThrownBy(() -> new PublishRuleCommand("credito-pf", 0L, "x".repeat(501), null, null, null))
            .isInstanceOf(InvalidEngineMetadataException.class);
        assertThatThrownBy(() -> new PublishRuleCommand("credito-pf", 0L, null, "k".repeat(129), null, null))
            .isInstanceOf(InvalidEngineMetadataException.class);

        PublishRuleCommand normalized = new PublishRuleCommand("credito-pf", 0L, "   ", " ", " ", " ");
        assertThat(normalized.releaseNotes()).isNull();
        assertThat(normalized.idempotencyKey()).isNull();
        assertThat(normalized.actorId()).isNull();
        assertThat(normalized.correlationId()).isNull();

        assertThatThrownBy(() -> new ListPublishedVersionsQuery("credito-pf", -1, 10))
            .isInstanceOf(InvalidEngineMetadataException.class);
        assertThatThrownBy(() -> new ListPublishedVersionsQuery("credito-pf", 0, 0))
            .isInstanceOf(InvalidEngineMetadataException.class);
        assertThatThrownBy(() -> new ListPublishedVersionsQuery("credito-pf", 0, 101))
            .isInstanceOf(InvalidEngineMetadataException.class);

        assertThatThrownBy(() -> new IdempotencyRecord("", "hash", "snap", 1, T0))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new IdempotencyRecord("id", "", "snap", 1, T0))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new IdempotencyRecord("id", "hash", "", 1, T0))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new IdempotencyRecord("id", "hash", "snap", 0, T0))
            .isInstanceOf(IllegalArgumentException.class);

        PublishedVersionsPage emptyPage = new PublishedVersionsPage(null, 0, 20, 0, 0);
        assertThat(emptyPage.items()).isEmpty();
    }
}
