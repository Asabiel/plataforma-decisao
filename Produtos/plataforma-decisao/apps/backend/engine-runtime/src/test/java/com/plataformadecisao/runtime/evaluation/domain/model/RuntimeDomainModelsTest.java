package com.plataformadecisao.runtime.evaluation.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.rule.DecisionTableDefinition;
import com.plataformadecisao.runtime.evaluation.RuntimeTestFixtures;
import com.plataformadecisao.runtime.evaluation.domain.exception.EngineSnapshotNotLoadedException;
import com.plataformadecisao.runtime.evaluation.domain.exception.SnapshotIntegrityException;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RuntimeDomainModelsTest {

    @Test
    void shouldValidateActiveAndIncomingSnapshotInvariants() {
        EngineKey key = new EngineKey("elegibilidade-credito");
        EngineContract contract = RuntimeTestFixtures.creditContract();
        DecisionTableDefinition table = RuntimeTestFixtures.creditDecisionTable(700, new BigDecimal("10000"));

        ActiveRuleSnapshot active = new ActiveRuleSnapshot(
            key, 1, contract, table, "  abc123  ", RuntimeTestFixtures.FIXED_PUBLISHED_AT, RuntimeTestFixtures.FIXED_LOADED_AT
        );
        assertThat(active.checksumSha256()).isEqualTo("abc123");

        assertThatThrownBy(() -> new ActiveRuleSnapshot(
            key, 0, contract, table, "abc", RuntimeTestFixtures.FIXED_PUBLISHED_AT, RuntimeTestFixtures.FIXED_LOADED_AT
        )).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ActiveRuleSnapshot(
            key, 1, contract, table, "  ", RuntimeTestFixtures.FIXED_PUBLISHED_AT, RuntimeTestFixtures.FIXED_LOADED_AT
        )).isInstanceOf(IllegalArgumentException.class);

        IncomingRuleSnapshot incoming = new IncomingRuleSnapshot(
            "   ", key, 2, contract, table, "  def456 ", RuntimeTestFixtures.FIXED_PUBLISHED_AT
        );
        assertThat(incoming.eventId()).isNull();
        assertThat(incoming.checksumSha256()).isEqualTo("def456");

        assertThatThrownBy(() -> new IncomingRuleSnapshot(
            "evt-1", key, 0, contract, table, "abc", RuntimeTestFixtures.FIXED_PUBLISHED_AT
        )).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new IncomingRuleSnapshot(
            "evt-1", key, 1, contract, table, null, RuntimeTestFixtures.FIXED_PUBLISHED_AT
        )).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldDefensivelyCopyOutcomeAndValidateRuntimeStateAndExceptions() {
        Map<String, Object> mutableOutput = new HashMap<>();
        mutableOutput.put("aprovado", true);

        RuntimeEvaluationOutcome outcome = new RuntimeEvaluationOutcome(
            new EngineKey("elegibilidade-credito"), 3, true, false, "regra-vip", mutableOutput, 0.45, "credito-1"
        );
        mutableOutput.put("extra", "mutated");

        assertThat(outcome.output()).containsExactlyEntriesOf(Map.of("aprovado", true));
        assertThatThrownBy(() -> new RuntimeEvaluationOutcome(
            new EngineKey("elegibilidade-credito"), 3, true, false, null, Map.of(), 0.1, "  "
        )).isInstanceOf(IllegalArgumentException.class);

        RuntimeState state = new RuntimeState(
            new EngineKey("elegibilidade-credito"), "credito-1", true, 3, "sha",
            RuntimeTestFixtures.FIXED_LOADED_AT, RuntimeTestFixtures.FIXED_STARTED_AT
        );
        assertThat(state.snapshotLoaded()).isTrue();
        assertThatThrownBy(() -> new RuntimeState(
            new EngineKey("elegibilidade-credito"), "", false, null, null, null, RuntimeTestFixtures.FIXED_STARTED_AT
        )).isInstanceOf(IllegalArgumentException.class);

        EngineSnapshotNotLoadedException notReady = new EngineSnapshotNotLoadedException("elegibilidade-credito");
        assertThat(notReady.getCode()).isEqualTo("ENGINE_NOT_READY");
        assertThat(notReady.getMessage()).contains("elegibilidade-credito");

        SnapshotIntegrityException integrity = new SnapshotIntegrityException("elegibilidade-credito", 4, "exp", "act");
        assertThat(integrity.getCode()).isEqualTo("SNAPSHOT_INTEGRITY_ERROR");
        assertThat(integrity.getMessage()).contains("exp").contains("act");
    }
}
