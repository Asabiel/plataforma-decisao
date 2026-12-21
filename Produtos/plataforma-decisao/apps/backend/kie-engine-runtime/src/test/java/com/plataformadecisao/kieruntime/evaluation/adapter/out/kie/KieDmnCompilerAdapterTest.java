package com.plataformadecisao.kieruntime.evaluation.adapter.out.kie;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.plataformadecisao.kieruntime.evaluation.KieRuntimeTestFixtures;
import com.plataformadecisao.kieruntime.evaluation.domain.exception.KieSnapshotCompilationException;
import com.plataformadecisao.kieruntime.evaluation.domain.exception.KieSnapshotSecurityException;
import com.plataformadecisao.kieruntime.evaluation.domain.model.CompiledKieSnapshot;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieDmnSnapshotCandidate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class KieDmnCompilerAdapterTest {

    private final KieDmnCompilerAdapter compiler = new KieDmnCompilerAdapter();

    @Test
    @DisplayName("CT-03: Deve pré-compilar modelo DMN válido e extrair metadados ordenados")
    void deveCompilarModeloDmnValido() {
        String xml = KieRuntimeTestFixtures.drdScorecardDmn(700);
        KieDmnSnapshotCandidate candidate = KieRuntimeTestFixtures.candidate("evt-1", KieRuntimeTestFixtures.ENGINE_KEY, 1, xml);

        CompiledKieSnapshot compiled = compiler.compile(candidate, KieRuntimeTestFixtures.NOW);

        assertThat(compiled).isInstanceOf(CompiledKieHandle.class);
        assertThat(compiled.metadata().engineKey().value()).isEqualTo(KieRuntimeTestFixtures.ENGINE_KEY);
        assertThat(compiled.metadata().engineType()).isEqualTo("APACHE_KIE_DMN");
        assertThat(compiled.metadata().versionNumber()).isEqualTo(1);
        assertThat(compiled.metadata().modelName()).isEqualTo(KieRuntimeTestFixtures.MODEL_NAME);
        assertThat(compiled.metadata().modelNamespace()).isEqualTo(KieRuntimeTestFixtures.MODEL_NAMESPACE);
        assertThat(compiled.metadata().decisionNames())
            .containsExactly("DataCalculada", "DecisaoFinal", "PontuacaoParcial");
        assertThat(compiled.metadata().compilationTimeMs()).isPositive();
    }

    @Test
    @DisplayName("CT-08: Deve bloquear XXE e XML acima de 512 KB (RN-014)")
    void deveBloquearXxeEPayloadAcimaDe512Kb() {
        KieDmnSnapshotCandidate xxe = KieRuntimeTestFixtures.candidate(
            "evt-xxe", KieRuntimeTestFixtures.ENGINE_KEY, 1, KieRuntimeTestFixtures.xxeDmn()
        );
        assertThatThrownBy(() -> compiler.compile(xxe, KieRuntimeTestFixtures.NOW))
            .isInstanceOf(KieSnapshotSecurityException.class);

        KieDmnSnapshotCandidate oversized = KieRuntimeTestFixtures.candidate(
            "evt-big", KieRuntimeTestFixtures.ENGINE_KEY, 1, KieRuntimeTestFixtures.oversizedDmn()
        );
        assertThatThrownBy(() -> compiler.compile(oversized, KieRuntimeTestFixtures.NOW))
            .isInstanceOf(KieSnapshotSecurityException.class);
    }

    @Test
    @DisplayName("CT-08: Deve rejeitar XML malformado, FEEL inválido e modelo sem decisões")
    void deveRejeitarModelosInvalidos() {
        KieDmnSnapshotCandidate malformed = KieRuntimeTestFixtures.candidate(
            "evt-mal", KieRuntimeTestFixtures.ENGINE_KEY, 1, "<definitions><broken></definitions>"
        );
        assertThatThrownBy(() -> compiler.compile(malformed, KieRuntimeTestFixtures.NOW))
            .isInstanceOf(KieSnapshotCompilationException.class);

        KieDmnSnapshotCandidate invalidFeel = KieRuntimeTestFixtures.candidate(
            "evt-feel", KieRuntimeTestFixtures.ENGINE_KEY, 1, KieRuntimeTestFixtures.invalidFeelDmn()
        );
        assertThatThrownBy(() -> compiler.compile(invalidFeel, KieRuntimeTestFixtures.NOW))
            .isInstanceOf(KieSnapshotCompilationException.class);

        KieDmnSnapshotCandidate noDecisions = KieRuntimeTestFixtures.candidate(
            "evt-empty", KieRuntimeTestFixtures.ENGINE_KEY, 1, KieRuntimeTestFixtures.dmnWithoutDecisions()
        );
        assertThatThrownBy(() -> compiler.compile(noDecisions, KieRuntimeTestFixtures.NOW))
            .isInstanceOf(KieSnapshotCompilationException.class);
    }
}
