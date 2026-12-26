package com.plataformadecisao.controlplane.sandbox.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.plataformadecisao.controlplane.engine.domain.exception.EngineNotFoundException;
import com.plataformadecisao.controlplane.engine.domain.model.DecisionEngine;
import com.plataformadecisao.controlplane.engine.domain.port.out.EngineRepositoryPort;
import com.plataformadecisao.controlplane.ruleset.domain.exception.RuleDraftNotFoundException;
import com.plataformadecisao.controlplane.ruleset.domain.model.RuleDraft;
import com.plataformadecisao.controlplane.ruleset.domain.port.out.RuleDraftRepositoryPort;
import com.plataformadecisao.controlplane.sandbox.domain.exception.PublishedSnapshotNotFoundException;
import com.plataformadecisao.controlplane.sandbox.domain.model.PublishedRuleSnapshot;
import com.plataformadecisao.controlplane.sandbox.domain.model.SimulationCommand;
import com.plataformadecisao.controlplane.sandbox.domain.model.SimulationOutcome;
import com.plataformadecisao.controlplane.sandbox.domain.model.SimulationTarget;
import com.plataformadecisao.controlplane.sandbox.domain.port.out.PublishedSnapshotReaderPort;
import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.engine.FieldType;
import com.plataformadecisao.core.engine.InputFieldDefinition;
import com.plataformadecisao.core.engine.InvalidEngineKeyException;
import com.plataformadecisao.core.engine.OutputFieldDefinition;
import com.plataformadecisao.core.evaluation.DecisionTableEvaluator;
import com.plataformadecisao.core.rule.ConditionOperator;
import com.plataformadecisao.core.rule.DecisionRule;
import com.plataformadecisao.core.rule.DecisionTableDefinition;
import com.plataformadecisao.core.rule.HitPolicy;
import com.plataformadecisao.core.rule.InvalidRuleDefinitionException;
import com.plataformadecisao.core.rule.RuleCondition;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SandboxSimulationServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-20T20:00:00Z");

    @Mock
    private EngineRepositoryPort engineRepository;

    @Mock
    private RuleDraftRepositoryPort draftRepository;

    @Mock
    private PublishedSnapshotReaderPort snapshotReader;

    private SandboxSimulationService service;

    @BeforeEach
    void setUp() {
        service = new SandboxSimulationService(
            engineRepository,
            draftRepository,
            snapshotReader,
            new DecisionTableEvaluator()
        );
    }

    private static DecisionEngine sampleEngine() {
        EngineContract contract = new EngineContract(
            List.of(new InputFieldDefinition("idade", FieldType.NUMBER, true, null)),
            List.of(new OutputFieldDefinition("aprovado", FieldType.BOOLEAN, null))
        );
        return DecisionEngine.createNew(
            "eng-1",
            new EngineKey("elegibilidade-credito"),
            "Elegibilidade",
            null,
            contract,
            NOW
        );
    }

    private static DecisionTableDefinition validTable() {
        return new DecisionTableDefinition(
            HitPolicy.PRIORITY,
            List.of(new DecisionRule(
                "regra-vip",
                0,
                100,
                "Maior de idade",
                true,
                List.of(new RuleCondition("idade", ConditionOperator.GREATER_OR_EQUAL, BigDecimal.valueOf(21))),
                Map.of("aprovado", true)
            )),
            Map.of("aprovado", false)
        );
    }

    @Test
    void deveSimularContraRascunhoQuandoTargetForDraftOuOmitidoSemEscrita() {
        DecisionEngine engine = sampleEngine();
        RuleDraft draft = new RuleDraft(
            "d-1",
            engine.engineKey(),
            validTable(),
            null,
            2L,
            "analista",
            NOW,
            NOW
        );

        when(engineRepository.findByEngineKey(engine.engineKey())).thenReturn(Optional.of(engine));
        when(draftRepository.findByEngineKey(engine.engineKey())).thenReturn(Optional.of(draft));

        SimulationOutcome outcome = service.simulate(
            new SimulationCommand("elegibilidade-credito", null, null, Map.of("idade", 25))
        );

        assertThat(outcome.engineKey()).isEqualTo("elegibilidade-credito");
        assertThat(outcome.target()).isEqualTo(SimulationTarget.DRAFT);
        assertThat(outcome.ruleVersion()).isNull();
        assertThat(outcome.evaluationResult().matched()).isTrue();
        assertThat(outcome.evaluationResult().appliedRuleId()).isEqualTo("regra-vip");

        verify(engineRepository, never()).save(any());
        verify(draftRepository, never()).save(any());
    }

    @Test
    void deveSimularContraSnapshotPublicadoQuandoDisponivelERejeitarVersaoInvalida() {
        DecisionEngine engine = sampleEngine();
        PublishedRuleSnapshot snapshotLatest = new PublishedRuleSnapshot(
            engine.engineKey(),
            3,
            engine.contract(),
            validTable()
        );
        PublishedRuleSnapshot snapshotV1 = new PublishedRuleSnapshot(
            engine.engineKey(),
            1,
            engine.contract(),
            validTable()
        );

        when(engineRepository.findByEngineKey(engine.engineKey())).thenReturn(Optional.of(engine));
        when(snapshotReader.findLatestByEngineKey(engine.engineKey())).thenReturn(Optional.of(snapshotLatest));
        when(snapshotReader.findByEngineKeyAndVersion(eq(engine.engineKey()), eq(1)))
            .thenReturn(Optional.of(snapshotV1));

        SimulationOutcome latestOutcome = service.simulate(
            new SimulationCommand("elegibilidade-credito", SimulationTarget.PUBLISHED, null, Map.of("idade", 25))
        );
        assertThat(latestOutcome.target()).isEqualTo(SimulationTarget.PUBLISHED);
        assertThat(latestOutcome.ruleVersion()).isEqualTo(3);
        assertThat(latestOutcome.evaluationResult().matched()).isTrue();

        SimulationOutcome v1Outcome = service.simulate(
            new SimulationCommand("elegibilidade-credito", SimulationTarget.PUBLISHED, 1, Map.of("idade", 15))
        );
        assertThat(v1Outcome.ruleVersion()).isEqualTo(1);
        assertThat(v1Outcome.evaluationResult().matched()).isFalse();

        assertThatThrownBy(() -> new PublishedRuleSnapshot(engine.engineKey(), 0, engine.contract(), validTable()))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void deveLancarExcecoesDeDominioParaChaveInvalidaMotorRascunhoSnapshotAusenteERascunhoIncompativel() {
        assertThatThrownBy(() -> service.simulate(
            new SimulationCommand("Chave_Invalida", SimulationTarget.DRAFT, null, Map.of("idade", 25))
        )).isInstanceOf(InvalidEngineKeyException.class);

        EngineKey key = new EngineKey("elegibilidade-credito");
        when(engineRepository.findByEngineKey(key)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.simulate(
            new SimulationCommand("elegibilidade-credito", SimulationTarget.DRAFT, null, Map.of("idade", 25))
        )).isInstanceOf(EngineNotFoundException.class);

        DecisionEngine engine = sampleEngine();
        when(engineRepository.findByEngineKey(key)).thenReturn(Optional.of(engine));
        when(draftRepository.findByEngineKey(key)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.simulate(
            new SimulationCommand("elegibilidade-credito", SimulationTarget.DRAFT, null, Map.of("idade", 25))
        )).isInstanceOf(RuleDraftNotFoundException.class);

        when(snapshotReader.findLatestByEngineKey(key)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.simulate(
            new SimulationCommand("elegibilidade-credito", SimulationTarget.PUBLISHED, null, Map.of("idade", 25))
        ))
            .isInstanceOf(PublishedSnapshotNotFoundException.class)
            .satisfies(ex -> assertThat(((PublishedSnapshotNotFoundException) ex).getCode())
                .isEqualTo("SNAPSHOT_NOT_FOUND"));

        when(snapshotReader.findByEngineKeyAndVersion(key, 99)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.simulate(
            new SimulationCommand("elegibilidade-credito", SimulationTarget.PUBLISHED, 99, Map.of("idade", 25))
        ))
            .isInstanceOf(PublishedSnapshotNotFoundException.class)
            .hasMessageContaining("99");

        // Rascunho referenciando campo removido -> RN-003
        DecisionTableDefinition staleDraftTable = new DecisionTableDefinition(
            HitPolicy.PRIORITY,
            List.of(new DecisionRule(
                "regra-stale",
                0,
                10,
                null,
                true,
                List.of(new RuleCondition("campoInexistente", ConditionOperator.EQUALS, "X")),
                Map.of("aprovado", true)
            )),
            Map.of()
        );
        when(draftRepository.findByEngineKey(key)).thenReturn(Optional.of(
            new RuleDraft("d-stale", key, staleDraftTable, null, 0L, null, NOW, NOW)
        ));
        assertThatThrownBy(() -> service.simulate(
            new SimulationCommand("elegibilidade-credito", SimulationTarget.DRAFT, null, Map.of("idade", 25))
        )).isInstanceOf(InvalidRuleDefinitionException.class);
    }

    @Test
    void deveExecutarModelosMlVinculadosERetornarAppliedModelsNoSandbox() {
        DecisionEngine engine = sampleEngine();
        RuleDraft draft = new RuleDraft("d-ml", engine.engineKey(), validTable(), null, 0L, "analista", NOW, NOW);
        when(engineRepository.findByEngineKey(engine.engineKey())).thenReturn(Optional.of(engine));
        when(draftRepository.findByEngineKey(engine.engineKey())).thenReturn(Optional.of(draft));

        var info = new com.plataformadecisao.core.ml.AppliedModelInfo(
            "risk-onnx", 1, com.plataformadecisao.core.ml.MlModelFormat.ONNX, 2L, Map.of("prob", 0.8), false
        );
        var mlPort = new com.plataformadecisao.controlplane.sandbox.domain.port.out.SandboxMlExecutorPort() {
            @Override
            public SandboxMlExecutionResult executeBindings(String engineKey, Map<String, Object> input) {
                return new SandboxMlExecutionResult(Map.of("idade", 30), List.of(info));
            }
        };
        SandboxSimulationService withMl = new SandboxSimulationService(
            engineRepository, draftRepository, snapshotReader, new DecisionTableEvaluator(), mlPort
        );
        SimulationOutcome outcome = withMl.simulate(
            new SimulationCommand(engine.engineKey().value(), SimulationTarget.DRAFT, null, Map.of("idade", 15))
        );
        assertThat(outcome.evaluationResult().output().get("aprovado")).isEqualTo(true);
        assertThat(outcome.appliedModels()).containsExactly(info);
    }
}
