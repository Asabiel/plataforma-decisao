package com.plataformadecisao.controlplane.ruleset.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.plataformadecisao.controlplane.ruleset.domain.exception.RuleDraftConcurrencyException;
import com.plataformadecisao.controlplane.ruleset.domain.exception.RuleDraftNotFoundException;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.rule.DecisionRule;
import com.plataformadecisao.core.rule.DecisionTableDefinition;
import com.plataformadecisao.core.rule.HitPolicy;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class RuleDraftTest {

    private static final Instant T0 = Instant.parse("2026-11-20T18:00:00Z");
    private static final Instant T1 = Instant.parse("2026-11-20T18:10:00Z");
    private static final EngineKey KEY = new EngineKey("elegibilidade-credito");
    private static final DecisionTableDefinition TABLE = new DecisionTableDefinition(
        HitPolicy.PRIORITY,
        List.of(new DecisionRule("r1", 0, 10, null, true, List.of(), Map.of("aprovado", true))),
        Map.of("aprovado", false)
    );

    @Test
    @DisplayName("CT-01 / CT-02: deve criar e atualizar RuleDraft com normalização de updatedBy e controle otimista")
    void shouldCreateAndUpdateRuleDraft() {
        RuleDraft created = RuleDraft.createNew("  draft-1  ", KEY, TABLE, "  analista.credito  ", T0);
        assertThat(created.id()).isEqualTo("draft-1");
        assertThat(created.engineKey()).isEqualTo(KEY);
        assertThat(created.version()).isNull();
        assertThat(created.basedOnVersion()).isNull();
        assertThat(created.updatedBy()).isEqualTo("analista.credito");
        assertThat(created.createdAt()).isEqualTo(T0);
        assertThat(created.updatedAt()).isEqualTo(T0);

        RuleDraft persisted = new RuleDraft(
            created.id(),
            KEY,
            TABLE,
            1,
            0L,
            "   ",
            T0,
            T0
        );
        assertThat(persisted.updatedBy()).isNull();

        DecisionTableDefinition newTable = new DecisionTableDefinition(
            HitPolicy.FIRST,
            TABLE.rules(),
            Map.of()
        );
        RuleDraft updated = persisted.update(newTable, 0L, null, T1);
        assertThat(updated.ruleDefinition()).isEqualTo(newTable);
        assertThat(updated.basedOnVersion()).isEqualTo(1);
        assertThat(updated.version()).isEqualTo(0L);
        assertThat(updated.updatedBy()).isNull();
        assertThat(updated.createdAt()).isEqualTo(T0);
        assertThat(updated.updatedAt()).isEqualTo(T1);
    }

    @Test
    @DisplayName("CT-10: deve rejeitar parâmetros inválidos e divergência de versão otimista")
    void shouldRejectInvalidArgumentsAndVersionMismatch() {
        assertThatThrownBy(() -> RuleDraft.createNew(" ", KEY, TABLE, null, T0))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> RuleDraft.createNew(null, KEY, TABLE, null, T0))
            .isInstanceOf(IllegalArgumentException.class);

        RuleDraft unversioned = RuleDraft.createNew("d1", KEY, TABLE, null, T0);
        assertThatThrownBy(() -> unversioned.update(TABLE, 0L, null, T1))
            .isInstanceOf(RuleDraftConcurrencyException.class);

        RuleDraft versioned = new RuleDraft("d1", KEY, TABLE, null, 2L, null, T0, T0);
        assertThatThrownBy(() -> versioned.update(TABLE, null, null, T1))
            .isInstanceOf(RuleDraftConcurrencyException.class);
        assertThatThrownBy(() -> versioned.update(TABLE, 1L, null, T1))
            .isInstanceOf(RuleDraftConcurrencyException.class)
            .extracting("code")
            .isEqualTo(RuleDraftConcurrencyException.ERROR_CODE);

        RuleDraftNotFoundException notFound = new RuleDraftNotFoundException("elegibilidade-credito");
        assertThat(notFound.getCode()).isEqualTo(RuleDraftNotFoundException.ERROR_CODE);
        assertThat(notFound.getMessage()).contains("elegibilidade-credito");
    }
}
