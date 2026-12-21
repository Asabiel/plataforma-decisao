package com.plataformadecisao.kieruntime.evaluation.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.kieruntime.evaluation.KieRuntimeTestFixtures;
import com.plataformadecisao.kieruntime.evaluation.domain.exception.KieEngineNotReadyException;
import com.plataformadecisao.kieruntime.evaluation.domain.exception.KieSnapshotCompilationException;
import com.plataformadecisao.kieruntime.evaluation.domain.exception.KieSnapshotIntegrityException;
import com.plataformadecisao.kieruntime.evaluation.domain.exception.KieSnapshotSecurityException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class KieRuntimeDomainModelsTest {

    private static final EngineKey KEY = new EngineKey(KieRuntimeTestFixtures.ENGINE_KEY);

    @Test
    void deveValidarInvariantesDeKieDmnSnapshotCandidate() {
        KieDmnSnapshotCandidate candidate = new KieDmnSnapshotCandidate(
            "   ",
            KEY,
            1,
            "<definitions/>",
            "  abc123  ",
            KieRuntimeTestFixtures.NOW
        );
        assertThat(candidate.eventId()).isNull();
        assertThat(candidate.checksumSha256()).isEqualTo("abc123");

        assertThatThrownBy(() -> new KieDmnSnapshotCandidate("e1", null, 1, "<d/>", "abc", KieRuntimeTestFixtures.NOW))
            .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new KieDmnSnapshotCandidate("e1", KEY, 0, "<d/>", "abc", KieRuntimeTestFixtures.NOW))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new KieDmnSnapshotCandidate("e1", KEY, 1, "  ", "abc", KieRuntimeTestFixtures.NOW))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new KieDmnSnapshotCandidate("e1", KEY, 1, null, "abc", KieRuntimeTestFixtures.NOW))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new KieDmnSnapshotCandidate("e1", KEY, 1, "<d/>", " ", KieRuntimeTestFixtures.NOW))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new KieDmnSnapshotCandidate("e1", KEY, 1, "<d/>", null, KieRuntimeTestFixtures.NOW))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void deveValidarInvariantesECopiasDefensivasDeMetadata() {
        List<String> mutable = new ArrayList<>(List.of("A", "B"));
        CompiledKieSnapshotMetadata meta = new CompiledKieSnapshotMetadata(
            KEY,
            " ",
            2,
            "sha256",
            "urn:ns",
            "Modelo",
            mutable,
            0.0,
            KieRuntimeTestFixtures.NOW
        );
        mutable.add("C");

        assertThat(meta.engineType()).isEqualTo("APACHE_KIE_DMN");
        assertThat(meta.decisionNames()).containsExactly("A", "B");

        CompiledKieSnapshotMetadata nullDecisions = new CompiledKieSnapshotMetadata(
            KEY, null, 1, "sha256", "urn:ns", "Modelo", null, 12.5, KieRuntimeTestFixtures.NOW
        );
        assertThat(nullDecisions.engineType()).isEqualTo("APACHE_KIE_DMN");
        assertThat(nullDecisions.decisionNames()).isEmpty();

        assertThatThrownBy(() -> new CompiledKieSnapshotMetadata(
            KEY, "APACHE_KIE_DMN", 0, "sha", "urn:ns", "M", List.of(), 1.0, KieRuntimeTestFixtures.NOW
        )).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CompiledKieSnapshotMetadata(
            KEY, "APACHE_KIE_DMN", 1, "", "urn:ns", "M", List.of(), 1.0, KieRuntimeTestFixtures.NOW
        )).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CompiledKieSnapshotMetadata(
            KEY, "APACHE_KIE_DMN", 1, "sha", "", "M", List.of(), 1.0, KieRuntimeTestFixtures.NOW
        )).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CompiledKieSnapshotMetadata(
            KEY, "APACHE_KIE_DMN", 1, "sha", "urn:ns", " ", List.of(), 1.0, KieRuntimeTestFixtures.NOW
        )).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CompiledKieSnapshotMetadata(
            KEY, "APACHE_KIE_DMN", 1, "sha", "urn:ns", "M", List.of(), -0.01, KieRuntimeTestFixtures.NOW
        )).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void deveNormalizarKieEvaluationCommandEObjetosDeResultado() {
        KieEvaluationCommand normalized = new KieEvaluationCommand(
            Map.of("k", 1),
            Arrays.asList("  DecisaoA ", null, "", "   ", "DecisaoB")
        );
        assertThat(normalized.decisionNames()).containsExactly("DecisaoA", "DecisaoB");
        assertThat(new KieEvaluationCommand(Map.of(), null).decisionNames()).isEmpty();
        assertThat(new KieEvaluationCommand(Map.of(), List.of()).decisionNames()).isEmpty();
        assertThatThrownBy(() -> new KieEvaluationCommand(null, List.of()))
            .isInstanceOf(NullPointerException.class);

        KieDecisionOutcome decision = new KieDecisionOutcome("d1", "Dec", "SUCCEEDED", 42, null);
        assertThat(decision.messages()).isEmpty();

        Map<String, Object> outputs = new HashMap<>();
        outputs.put("k", "v");
        KieEvaluationResult evalResult = new KieEvaluationResult("ns", "M", false, 100L, outputs, null, null);
        outputs.put("k2", "v2");
        assertThat(evalResult.outputs()).containsOnlyKeys("k");
        assertThat(evalResult.decisions()).isEmpty();
        assertThat(evalResult.messages()).isEmpty();

        KieEvaluationResult emptyResult = new KieEvaluationResult("ns", "M", false, 10L, null, List.of(decision), List.of());
        assertThat(emptyResult.outputs()).isEmpty();

        KieEvaluationOutcome outcome = new KieEvaluationOutcome(
            KEY, "", 1, "rep-1", "ns", "M", false, 0.5, null, null, null
        );
        assertThat(outcome.engineType()).isEqualTo("APACHE_KIE_DMN");
        assertThat(outcome.outputs()).isEmpty();
        assertThat(outcome.decisions()).isEmpty();
        assertThat(outcome.messages()).isEmpty();

        KieRuntimeState state = new KieRuntimeState(
            KEY, null, "rep-1", false, null, null, null, null, null, null, null, KieRuntimeTestFixtures.NOW
        );
        assertThat(state.engineType()).isEqualTo("APACHE_KIE_DMN");
        assertThatThrownBy(() -> new KieRuntimeState(
            KEY, "APACHE_KIE_DMN", " ", false, null, null, null, null, null, null, null, KieRuntimeTestFixtures.NOW
        )).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void deveExporCodigosSemanticosEDiagnosticosDasExcecoes() {
        KieEngineNotReadyException notReady = new KieEngineNotReadyException("credito-scorecard-dmn");
        assertThat(notReady.getCode()).isEqualTo("ENGINE_NOT_READY");
        assertThat(notReady.getMessage()).contains("credito-scorecard-dmn");

        KieSnapshotIntegrityException integrity = new KieSnapshotIntegrityException("credito-scorecard-dmn", 2, "aaa", "bbb");
        assertThat(integrity.getCode()).isEqualTo("SNAPSHOT_INTEGRITY_ERROR");
        assertThat(integrity.getMessage()).contains("aaa").contains("bbb");

        KieSnapshotSecurityException security = new KieSnapshotSecurityException("XXE detectado");
        assertThat(security.getCode()).isEqualTo("DMN_SECURITY_VIOLATION");

        KieSnapshotCompilationException compilation = new KieSnapshotCompilationException("Erro FEEL", List.of("Linha 1"));
        assertThat(compilation.getCode()).isEqualTo("INVALID_DMN_MODEL");
        assertThat(compilation.getDiagnostics()).containsExactly("Linha 1");

        assertThat(new KieSnapshotCompilationException("Erro", null).getDiagnostics()).isEmpty();
    }
}
