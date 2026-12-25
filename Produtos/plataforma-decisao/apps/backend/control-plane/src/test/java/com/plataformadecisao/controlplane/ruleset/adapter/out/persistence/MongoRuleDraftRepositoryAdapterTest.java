package com.plataformadecisao.controlplane.ruleset.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.plataformadecisao.controlplane.ruleset.domain.exception.RuleDraftConcurrencyException;
import com.plataformadecisao.controlplane.ruleset.domain.model.RuleDraft;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.rule.ConditionOperator;
import com.plataformadecisao.core.rule.DecisionRule;
import com.plataformadecisao.core.rule.DecisionTableDefinition;
import com.plataformadecisao.core.rule.HitPolicy;
import com.plataformadecisao.core.rule.RuleCondition;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.bson.types.Decimal128;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;

@ExtendWith(MockitoExtension.class)
class MongoRuleDraftRepositoryAdapterTest {

    private static final Instant NOW = Instant.parse("2026-11-20T19:00:00Z");
    private static final EngineKey KEY = new EngineKey("elegibilidade-credito");

    @Mock
    private SpringDataRuleDraftRepository repository;

    private RuleDraftPersistenceMapper mapper;
    private MongoRuleDraftRepositoryAdapter adapter;

    @BeforeEach
    void setUp() {
        mapper = new RuleDraftPersistenceMapper();
        adapter = new MongoRuleDraftRepositoryAdapter(repository, mapper);
    }

    @Test
    @DisplayName("CT-01: deve mapear BigDecimal <-> Decimal128 e persistir RuleDraft")
    void shouldMapAndPersistRuleDraftWithDecimal128Precision() {
        DecisionTableDefinition table = new DecisionTableDefinition(
            HitPolicy.PRIORITY,
            List.of(new DecisionRule(
                "r1", 0, 100, "Desc", true,
                List.of(
                    new RuleCondition("rendaMensal", ConditionOperator.GREATER_THAN, new BigDecimal("3500.75")),
                    new RuleCondition("faixas", ConditionOperator.IN, List.of(new BigDecimal("10.50"), new BigDecimal("20.25")))
                ),
                Map.of("limiteSugerido", new BigDecimal("15000.00"))
            )),
            Map.of("limiteSugerido", new BigDecimal("0.00"))
        );
        RuleDraft draft = new RuleDraft("d1", KEY, table, 1, 0L, "analista", NOW, NOW);

        RuleDraftDocument document = mapper.toDocument(draft);
        assertThat(document.getRules().get(0).conditions().get(0).value())
            .isInstanceOf(Decimal128.class);
        assertThat(document.getRules().get(0).outputs().get("limiteSugerido"))
            .isInstanceOf(Decimal128.class);
        assertThat(document.getDefaultOutput().get("limiteSugerido"))
            .isInstanceOf(Decimal128.class);

        when(repository.save(any(RuleDraftDocument.class))).thenReturn(document);
        when(repository.findByTenantIdAndEngineKey("default", "elegibilidade-credito")).thenReturn(Optional.of(document));

        RuleDraft saved = adapter.save(draft);
        assertThat(saved.ruleDefinition().rules().get(0).conditions().get(0).value())
            .isEqualTo(new BigDecimal("3500.75"));
        assertThat(saved.ruleDefinition().rules().get(0).outputs().get("limiteSugerido"))
            .isEqualTo(new BigDecimal("15000.00"));
        assertThat(saved.ruleDefinition().defaultOutput().get("limiteSugerido"))
            .isEqualTo(new BigDecimal("0.00"));

        assertThat(adapter.findByEngineKey(KEY)).contains(saved);
    }

    @Test
    @DisplayName("CT-10: deve traduzir DuplicateKeyException e OptimisticLockingFailureException em RuleDraftConcurrencyException")
    void shouldTranslateMongoConcurrencyExceptions() {
        DecisionTableDefinition table = new DecisionTableDefinition(
            HitPolicy.FIRST,
            List.of(new DecisionRule("r1", 0, 0, null, true, List.of(), Map.of("aprovado", true))),
            Map.of()
        );
        RuleDraft draft = RuleDraft.createNew("d1", KEY, table, null, NOW);

        when(repository.save(any(RuleDraftDocument.class))).thenThrow(new DuplicateKeyException("dup"));
        assertThatThrownBy(() -> adapter.save(draft))
            .isInstanceOf(RuleDraftConcurrencyException.class);

        when(repository.save(any(RuleDraftDocument.class)))
            .thenThrow(new OptimisticLockingFailureException("lock"));
        assertThatThrownBy(() -> adapter.save(draft))
            .isInstanceOf(RuleDraftConcurrencyException.class);
    }
}
