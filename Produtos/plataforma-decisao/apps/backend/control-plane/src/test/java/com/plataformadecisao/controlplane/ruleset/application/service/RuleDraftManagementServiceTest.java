package com.plataformadecisao.controlplane.ruleset.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.plataformadecisao.controlplane.engine.domain.exception.EngineNotFoundException;
import com.plataformadecisao.controlplane.engine.domain.model.DecisionEngine;
import com.plataformadecisao.controlplane.engine.domain.port.out.EngineRepositoryPort;
import com.plataformadecisao.controlplane.ruleset.domain.exception.RuleDraftConcurrencyException;
import com.plataformadecisao.controlplane.ruleset.domain.exception.RuleDraftNotFoundException;
import com.plataformadecisao.controlplane.ruleset.domain.model.RuleDraft;
import com.plataformadecisao.controlplane.ruleset.domain.port.in.SaveRuleDraftUseCase.SaveRuleDraftCommand;
import com.plataformadecisao.controlplane.ruleset.domain.port.out.RuleDraftRepositoryPort;
import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.engine.FieldType;
import com.plataformadecisao.core.engine.InputFieldDefinition;
import com.plataformadecisao.core.engine.OutputFieldDefinition;
import com.plataformadecisao.core.rule.ConditionOperator;
import com.plataformadecisao.core.rule.DecisionRule;
import com.plataformadecisao.core.rule.DecisionTableDefinition;
import com.plataformadecisao.core.rule.HitPolicy;
import com.plataformadecisao.core.rule.InvalidRuleDefinitionException;
import com.plataformadecisao.core.rule.RuleCondition;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RuleDraftManagementServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-20T19:00:00Z");
    private static final EngineKey KEY = new EngineKey("elegibilidade-credito");
    private static final EngineContract CONTRACT = new EngineContract(
        List.of(new InputFieldDefinition("idade", FieldType.NUMBER, true, null)),
        List.of(new OutputFieldDefinition("aprovado", FieldType.BOOLEAN, null))
    );
    private static final DecisionEngine ENGINE = new DecisionEngine(
        "eng-1", KEY, "Elegibilidade", null, CONTRACT, null, 0L, NOW, NOW
    );

    @Mock
    private EngineRepositoryPort engineRepository;

    @Mock
    private RuleDraftRepositoryPort draftRepository;

    private RuleDraftManagementService service;

    @BeforeEach
    void setUp() {
        service = new RuleDraftManagementService(
            engineRepository,
            draftRepository,
            Clock.fixed(NOW, ZoneOffset.UTC),
            () -> "draft-id-1"
        );
    }

    @Test
    @DisplayName("CT-02 / CT-09: deve consultar rascunho existente ou lançar 404 para motor/rascunho ausente")
    void shouldGetDraftOrThrowNotFound() {
        when(engineRepository.existsByEngineKey(KEY)).thenReturn(false);
        assertThatThrownBy(() -> service.getByEngineKey("elegibilidade-credito"))
            .isInstanceOf(EngineNotFoundException.class);

        when(engineRepository.existsByEngineKey(KEY)).thenReturn(true);
        when(draftRepository.findByEngineKey(KEY)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getByEngineKey("elegibilidade-credito"))
            .isInstanceOf(RuleDraftNotFoundException.class);

        DecisionTableDefinition table = new DecisionTableDefinition(
            HitPolicy.FIRST,
            List.of(new DecisionRule("r1", 0, 0, null, true, List.of(), Map.of("aprovado", true))),
            Map.of()
        );
        RuleDraft expected = new RuleDraft("draft-id-1", KEY, table, null, 0L, "analista", NOW, NOW);
        when(draftRepository.findByEngineKey(KEY)).thenReturn(Optional.of(expected));

        RuleDraft found = service.getByEngineKey("elegibilidade-credito");
        assertThat(found).isEqualTo(expected);
    }

    @Test
    @DisplayName("CT-01 / CT-02 / CT-10: deve criar novo rascunho (version=null), atualizar existente e bloquear conflitos")
    void shouldCreateAndUpdateDraftWithOptimisticConcurrency() {
        DecisionTableDefinition rawTable = new DecisionTableDefinition(
            HitPolicy.PRIORITY,
            List.of(new DecisionRule(
                "r1", 5, 10, "Maioridade", true,
                List.of(new RuleCondition("idade", ConditionOperator.GREATER_OR_EQUAL, 18)),
                Map.of("aprovado", true)
            )),
            Map.of("aprovado", false)
        );

        when(engineRepository.findByEngineKey(KEY)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.save(new SaveRuleDraftCommand("elegibilidade-credito", rawTable, null, "ana")))
            .isInstanceOf(EngineNotFoundException.class);

        when(engineRepository.findByEngineKey(KEY)).thenReturn(Optional.of(ENGINE));
        when(draftRepository.findByEngineKey(KEY)).thenReturn(Optional.empty());

        // Tentar enviar version != null quando ainda não existe rascunho deve falhar com 409
        assertThatThrownBy(() -> service.save(new SaveRuleDraftCommand("elegibilidade-credito", rawTable, 0L, "ana")))
            .isInstanceOf(RuleDraftConcurrencyException.class);
        verify(draftRepository, never()).save(any());

        when(draftRepository.save(any(RuleDraft.class))).thenAnswer(inv -> {
            RuleDraft arg = inv.getArgument(0);
            return new RuleDraft(
                arg.id(), arg.engineKey(), arg.ruleDefinition(), arg.basedOnVersion(), 0L,
                arg.updatedBy(), arg.createdAt(), arg.updatedAt()
            );
        });

        RuleDraft created = service.save(new SaveRuleDraftCommand("elegibilidade-credito", rawTable, null, "ana"));
        assertThat(created.id()).isEqualTo("draft-id-1");
        assertThat(created.version()).isEqualTo(0L);
        assertThat(created.ruleDefinition().rules().get(0).order()).isEqualTo(0);
        assertThat(created.ruleDefinition().rules().get(0).conditions().get(0).value())
            .isEqualTo(BigDecimal.valueOf(18L));

        // Atualização subsequente com version = 0L
        when(draftRepository.findByEngineKey(KEY)).thenReturn(Optional.of(created));
        when(draftRepository.save(any(RuleDraft.class))).thenAnswer(inv -> {
            RuleDraft arg = inv.getArgument(0);
            return new RuleDraft(
                arg.id(), arg.engineKey(), arg.ruleDefinition(), arg.basedOnVersion(), 1L,
                arg.updatedBy(), arg.createdAt(), arg.updatedAt()
            );
        });

        RuleDraft updated = service.save(new SaveRuleDraftCommand("elegibilidade-credito", rawTable, 0L, "joao"));
        assertThat(updated.version()).isEqualTo(1L);
        assertThat(updated.updatedBy()).isEqualTo("joao");

        // Campo inexistente no contrato do motor (RN-003)
        DecisionTableDefinition badTable = new DecisionTableDefinition(
            HitPolicy.FIRST,
            List.of(new DecisionRule(
                "r-bad", 0, 0, null, true,
                List.of(new RuleCondition("renda", ConditionOperator.GREATER_THAN, 1000)),
                Map.of("aprovado", true)
            )),
            Map.of()
        );
        assertThatThrownBy(() -> service.save(new SaveRuleDraftCommand("elegibilidade-credito", badTable, 0L, "joao")))
            .isInstanceOf(InvalidRuleDefinitionException.class)
            .extracting("code")
            .isEqualTo(InvalidRuleDefinitionException.CODE_UNKNOWN_CONTRACT_FIELD);
    }
}
