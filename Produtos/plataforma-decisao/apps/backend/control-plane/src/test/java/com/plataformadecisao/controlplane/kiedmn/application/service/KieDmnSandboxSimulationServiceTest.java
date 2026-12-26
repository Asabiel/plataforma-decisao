package com.plataformadecisao.controlplane.kiedmn.application.service;

import static com.plataformadecisao.controlplane.kiedmn.KieEngineFixtures.KIE_ENGINE_KEY;
import static com.plataformadecisao.controlplane.kiedmn.KieEngineFixtures.NAMESPACE;
import static com.plataformadecisao.controlplane.kiedmn.KieEngineFixtures.NOW;
import static com.plataformadecisao.controlplane.kiedmn.KieEngineFixtures.persistedKieEngine;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence.MongoKiePublishedSnapshotReaderAdapter;

import com.plataformadecisao.controlplane.kiedmn.domain.exception.InvalidKieEngineMetadataException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnDraftNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnPublishedSnapshotNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnDecisionResult;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnDraft;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnEvaluationResult;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnModelSummary;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnSimulationCommand;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnSimulationOutcome;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieSimulationTarget;
import com.plataformadecisao.controlplane.kiedmn.domain.model.PublishedKieDmnSnapshot;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnDraftRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnEvaluatorPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnSnapshotRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieEngineRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KiePublishedSnapshotReaderPort;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class KieDmnSandboxSimulationServiceTest {

    @Mock
    private KieEngineRepositoryPort engineRepository;

    @Mock
    private KieDmnDraftRepositoryPort draftRepository;

    @Mock
    private KiePublishedSnapshotReaderPort snapshotReader;

    @Mock
    private KieDmnEvaluatorPort evaluatorPort;

    @InjectMocks
    private KieDmnSandboxSimulationService service;

    private static KieDmnDraft sampleDraft() {
        return new KieDmnDraft(
            "draft-1",
            KIE_ENGINE_KEY,
            "<definitions/>",
            new KieDmnModelSummary(NAMESPACE, "CreditoPF", List.of("Classificacao"), List.of("score")),
            14,
            null,
            0L,
            "ana",
            NOW,
            NOW
        );
    }

    private static KieDmnEvaluationResult sampleEval() {
        return new KieDmnEvaluationResult(
            NAMESPACE,
            "CreditoPF",
            List.of(new KieDmnDecisionResult("_d1", "Classificacao", "SUCCEEDED", "APROVADO", List.of())),
            Map.of("Classificacao", "APROVADO"),
            List.of(),
            false,
            1250L
        );
    }

    @Test
    @DisplayName("CT-01 / CT-02: Deve assumir DRAFT por padrão, avaliar rascunho existente e não modificar dados")
    void deveSimularDraftQuandoTargetNuloOuDraft() {
        KieDmnDraft draft = sampleDraft();
        KieDmnEvaluationResult eval = sampleEval();
        when(engineRepository.findByEngineKey(KIE_ENGINE_KEY)).thenReturn(Optional.of(persistedKieEngine()));
        when(draftRepository.findByEngineKey(KIE_ENGINE_KEY)).thenReturn(Optional.of(draft));
        when(evaluatorPort.evaluate("<definitions/>", Map.of("score", 800), List.of("Classificacao")))
            .thenReturn(eval);

        KieDmnSimulationOutcome outcome = service.simulate(new KieDmnSimulationCommand(
            KIE_ENGINE_KEY.value(),
            null,
            99,
            Map.of("score", 800),
            List.of(" Classificacao ", " ", "Classificacao")
        ));

        assertThat(outcome.engineKey()).isEqualTo(KIE_ENGINE_KEY.value());
        assertThat(outcome.target()).isEqualTo(KieSimulationTarget.DRAFT);
        assertThat(outcome.ruleVersion()).isNull();
        assertThat(outcome.evaluationResult()).isEqualTo(eval);
        verifyNoInteractions(snapshotReader);
    }

    @Test
    @DisplayName("CT-04: Deve lançar KieEngineNotFoundException e KieDmnDraftNotFoundException quando ausentes")
    void deveRejeitarMotorOuRascunhoAusente() {
        assertThatThrownBy(() -> service.simulate(null)).isInstanceOf(NullPointerException.class);

        when(engineRepository.findByEngineKey(KIE_ENGINE_KEY)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.simulate(
            new KieDmnSimulationCommand(KIE_ENGINE_KEY.value(), KieSimulationTarget.DRAFT, null, Map.of(), List.of())
        )).isInstanceOf(KieEngineNotFoundException.class);
        verifyNoInteractions(draftRepository, evaluatorPort);

        when(engineRepository.findByEngineKey(KIE_ENGINE_KEY)).thenReturn(Optional.of(persistedKieEngine()));
        when(draftRepository.findByEngineKey(KIE_ENGINE_KEY)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.simulate(
            new KieDmnSimulationCommand(KIE_ENGINE_KEY.value(), KieSimulationTarget.DRAFT, null, Map.of(), List.of())
        )).isInstanceOf(KieDmnDraftNotFoundException.class);
        verifyNoInteractions(evaluatorPort);
    }

    @Test
    @DisplayName("CT-05: Deve simular PUBLISHED (latest e versão específica) e validar versionNumber > 0 e ausente")
    void deveSimularPublishedEValidarErros() {
        when(engineRepository.findByEngineKey(KIE_ENGINE_KEY)).thenReturn(Optional.of(persistedKieEngine()));

        // versionNumber <= 0 rejeitado antes de buscar snapshot
        assertThatThrownBy(() -> service.simulate(
            new KieDmnSimulationCommand(KIE_ENGINE_KEY.value(), KieSimulationTarget.PUBLISHED, 0, Map.of(), List.of())
        )).isInstanceOf(InvalidKieEngineMetadataException.class);
        assertThatThrownBy(() -> service.simulate(
            new KieDmnSimulationCommand(KIE_ENGINE_KEY.value(), KieSimulationTarget.PUBLISHED, -2, Map.of(), List.of())
        )).isInstanceOf(InvalidKieEngineMetadataException.class);
        verifyNoInteractions(snapshotReader);

        KieDmnSnapshotRepositoryPort emptySnapshotRepo = mock(KieDmnSnapshotRepositoryPort.class);
        when(emptySnapshotRepo.findLatestByEngineKey(KIE_ENGINE_KEY)).thenReturn(Optional.empty());
        when(emptySnapshotRepo.findByEngineKeyAndVersion(KIE_ENGINE_KEY, 1)).thenReturn(Optional.empty());
        MongoKiePublishedSnapshotReaderAdapter mongoSnapshotReader = new MongoKiePublishedSnapshotReaderAdapter(emptySnapshotRepo);
        assertThat(mongoSnapshotReader.findLatestByEngineKey(KIE_ENGINE_KEY)).isEmpty();
        assertThat(mongoSnapshotReader.findByEngineKeyAndVersion(KIE_ENGINE_KEY, 1)).isEmpty();

        // Sem versão publicada (latest e específica) -> KieDmnPublishedSnapshotNotFoundException
        when(snapshotReader.findLatestByEngineKey(KIE_ENGINE_KEY)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.simulate(
            new KieDmnSimulationCommand(KIE_ENGINE_KEY.value(), KieSimulationTarget.PUBLISHED, null, Map.of(), List.of())
        )).isInstanceOf(KieDmnPublishedSnapshotNotFoundException.class)
            .hasMessageContaining("não possui versão publicada");

        when(snapshotReader.findByEngineKeyAndVersion(KIE_ENGINE_KEY, 4)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.simulate(
            new KieDmnSimulationCommand(KIE_ENGINE_KEY.value(), KieSimulationTarget.PUBLISHED, 4, Map.of(), List.of())
        )).isInstanceOf(KieDmnPublishedSnapshotNotFoundException.class)
            .hasMessageContaining("versão publicada 4");

        // Snapshot latest encontrado -> avalia corretamente
        KieDmnEvaluationResult evalLatest = sampleEval();
        when(snapshotReader.findLatestByEngineKey(KIE_ENGINE_KEY))
            .thenReturn(Optional.of(new PublishedKieDmnSnapshot(KIE_ENGINE_KEY.value(), 2, "<dmn-v2/>")));
        when(evaluatorPort.evaluate("<dmn-v2/>", Map.of(), List.of())).thenReturn(evalLatest);

        KieDmnSimulationOutcome latestOutcome = service.simulate(
            new KieDmnSimulationCommand(KIE_ENGINE_KEY.value(), KieSimulationTarget.PUBLISHED, null, null, null)
        );
        assertThat(latestOutcome.target()).isEqualTo(KieSimulationTarget.PUBLISHED);
        assertThat(latestOutcome.ruleVersion()).isEqualTo(2);

        // Snapshot versão específica encontrada
        when(snapshotReader.findByEngineKeyAndVersion(KIE_ENGINE_KEY, 1))
            .thenReturn(Optional.of(new PublishedKieDmnSnapshot(KIE_ENGINE_KEY.value(), 1, "<dmn-v1/>")));
        when(evaluatorPort.evaluate("<dmn-v1/>", Map.of("score", 500), List.of())).thenReturn(evalLatest);

        KieDmnSimulationOutcome v1Outcome = service.simulate(
            new KieDmnSimulationCommand(KIE_ENGINE_KEY.value(), KieSimulationTarget.PUBLISHED, 1, Map.of("score", 500), List.of())
        );
        assertThat(v1Outcome.ruleVersion()).isEqualTo(1);
        verify(evaluatorPort).evaluate("<dmn-v1/>", Map.of("score", 500), List.of());
    }

    @Test
    @DisplayName("US-028 CA-05: Deve pré-executar modelos ML e propagar appliedModels no Sandbox DMN")
    void deveExecutarModelosMlNoSandboxDmn() {
        var info = new com.plataformadecisao.core.ml.AppliedModelInfo(
            "score-pmml", 1, com.plataformadecisao.core.ml.MlModelFormat.PMML, 3L, Map.of("score", 777), false
        );
        when(engineRepository.findByEngineKey(KIE_ENGINE_KEY)).thenReturn(Optional.of(persistedKieEngine()));
        when(draftRepository.findByEngineKey(KIE_ENGINE_KEY)).thenReturn(Optional.of(sampleDraft()));
        when(evaluatorPort.evaluate("<definitions/>", Map.of("score", 777), List.of())).thenReturn(sampleEval());

        var mlPort = new com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieSandboxMlExecutorPort() {
            @Override
            public KieSandboxMlExecutionResult executeKieBindings(String engineKey, Map<String, Object> input) {
                return new KieSandboxMlExecutionResult(Map.of("score", 777), List.of(info));
            }
        };
        KieDmnSandboxSimulationService withMl = new KieDmnSandboxSimulationService(
            engineRepository, draftRepository, snapshotReader, evaluatorPort, mlPort
        );
        KieDmnSimulationOutcome outcome = withMl.simulate(
            new KieDmnSimulationCommand(KIE_ENGINE_KEY.value(), KieSimulationTarget.DRAFT, null, Map.of("score", 100), List.of())
        );
        assertThat(outcome.appliedModels()).containsExactly(info);
    }
}
