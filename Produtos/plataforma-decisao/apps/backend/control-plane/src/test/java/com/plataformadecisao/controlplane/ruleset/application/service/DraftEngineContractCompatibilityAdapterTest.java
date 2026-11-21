package com.plataformadecisao.controlplane.ruleset.application.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.plataformadecisao.controlplane.engine.domain.exception.IncompatibleContractChangeException;
import com.plataformadecisao.controlplane.ruleset.domain.model.RuleDraft;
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
import com.plataformadecisao.core.rule.RuleCondition;
import java.time.Instant;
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
class DraftEngineContractCompatibilityAdapterTest {

    private static final Instant NOW = Instant.parse("2026-11-20T19:00:00Z");
    private static final EngineKey KEY = new EngineKey("elegibilidade-credito");
    private static final EngineContract CURRENT_CONTRACT = new EngineContract(
        List.of(
            new InputFieldDefinition("idade", FieldType.NUMBER, true, null),
            new InputFieldDefinition("rendaMensal", FieldType.NUMBER, true, null),
            new InputFieldDefinition("campoNaoUsado", FieldType.STRING, false, null)
        ),
        List.of(
            new OutputFieldDefinition("aprovado", FieldType.BOOLEAN, null),
            new OutputFieldDefinition("motivo", FieldType.STRING, null),
            new OutputFieldDefinition("saidaNaoUsada", FieldType.STRING, null)
        )
    );

    private static final DecisionTableDefinition ACTIVE_TABLE = new DecisionTableDefinition(
        HitPolicy.PRIORITY,
        List.of(new DecisionRule(
            "r1", 0, 10, null, true,
            List.of(
                new RuleCondition("idade", ConditionOperator.GREATER_OR_EQUAL, 18),
                new RuleCondition("rendaMensal", ConditionOperator.GREATER_THAN, 3000)
            ),
            Map.of("aprovado", true)
        )),
        Map.of("motivo", "PADRAO")
    );

    @Mock
    private RuleDraftRepositoryPort draftRepository;

    private DraftEngineContractCompatibilityAdapter adapter;

    @BeforeEach
    void setUp() {
        adapter = new DraftEngineContractCompatibilityAdapter(draftRepository);
    }

    @Test
    @DisplayName("CT-07: deve permitir atualização de contrato quando não houver rascunho ativo ou evolução for compatível")
    void shouldAllowCompatibleContractEvolution() {
        when(draftRepository.findByEngineKey(KEY)).thenReturn(Optional.empty());
        EngineContract minimalContract = new EngineContract(
            List.of(new InputFieldDefinition("novoCampo", FieldType.STRING, true, null)),
            List.of(new OutputFieldDefinition("novaSaida", FieldType.BOOLEAN, null))
        );

        assertThatCode(() -> adapter.ensureCompatibleWithActiveDraft(KEY, CURRENT_CONTRACT, minimalContract))
            .doesNotThrowAnyException();

        RuleDraft draft = new RuleDraft("d1", KEY, ACTIVE_TABLE, null, 0L, null, NOW, NOW);
        when(draftRepository.findByEngineKey(KEY)).thenReturn(Optional.of(draft));

        // Remover campos não usados no rascunho e adicionar novos campos deve ser permitido
        EngineContract compatibleProposed = new EngineContract(
            List.of(
                new InputFieldDefinition("idade", FieldType.NUMBER, true, null),
                new InputFieldDefinition("rendaMensal", FieldType.NUMBER, true, null),
                new InputFieldDefinition("canalOrigem", FieldType.STRING, false, null)
            ),
            List.of(
                new OutputFieldDefinition("aprovado", FieldType.BOOLEAN, null),
                new OutputFieldDefinition("motivo", FieldType.STRING, null)
            )
        );

        assertThatCode(() -> adapter.ensureCompatibleWithActiveDraft(KEY, CURRENT_CONTRACT, compatibleProposed))
            .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("CT-07: deve bloquear remoção ou mudança de FieldType de entrada ou saída usados no rascunho ativo (RN-011)")
    void shouldBlockIncompatibleContractChanges() {
        RuleDraft draft = new RuleDraft("d1", KEY, ACTIVE_TABLE, null, 0L, null, NOW, NOW);
        when(draftRepository.findByEngineKey(KEY)).thenReturn(Optional.of(draft));

        // Remove rendaMensal, muda tipo de idade, remove motivo e muda tipo de aprovado
        EngineContract brokenProposed = new EngineContract(
            List.of(new InputFieldDefinition("idade", FieldType.STRING, true, null)),
            List.of(new OutputFieldDefinition("aprovado", FieldType.STRING, null))
        );

        assertThatThrownBy(() -> adapter.ensureCompatibleWithActiveDraft(KEY, CURRENT_CONTRACT, brokenProposed))
            .isInstanceOf(IncompatibleContractChangeException.class)
            .satisfies(ex -> {
                IncompatibleContractChangeException conflict = (IncompatibleContractChangeException) ex;
                org.assertj.core.api.Assertions.assertThat(conflict.getCode()).isEqualTo("RN-011");
                org.assertj.core.api.Assertions.assertThat(conflict.getViolations())
                    .extracting(IncompatibleContractChangeException.Violation::field)
                    .containsExactly(
                        "inputFields.idade",
                        "inputFields.rendaMensal",
                        "outputFields.aprovado",
                        "outputFields.motivo"
                    );
            });
    }
}
