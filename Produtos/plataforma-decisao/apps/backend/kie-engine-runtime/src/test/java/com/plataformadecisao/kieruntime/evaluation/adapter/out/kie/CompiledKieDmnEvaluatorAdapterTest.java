package com.plataformadecisao.kieruntime.evaluation.adapter.out.kie;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.plataformadecisao.kieruntime.evaluation.KieRuntimeTestFixtures;
import com.plataformadecisao.kieruntime.evaluation.domain.model.CompiledKieSnapshot;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieEvaluationResult;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class CompiledKieDmnEvaluatorAdapterTest {

    private final KieDmnCompilerAdapter compiler = new KieDmnCompilerAdapter();
    private final CompiledKieDmnEvaluatorAdapter evaluator = new CompiledKieDmnEvaluatorAdapter();

    @Test
    @DisplayName("CT-04: Deve avaliar DRD pré-compilado com COLLECT SUM, BigDecimal e serialização Jackson 3")
    void deveAvaliarDrdPreCompiladoESerializarJackson3() {
        CompiledKieSnapshot compiled = compiler.compile(
            KieRuntimeTestFixtures.candidate("evt-1", KieRuntimeTestFixtures.ENGINE_KEY, 1, KieRuntimeTestFixtures.drdScorecardDmn(700)),
            KieRuntimeTestFixtures.NOW
        );

        Map<String, Object> input = new LinkedHashMap<>();
        input.put("idade", 30);
        input.put("renda", 7500.50);
        input.put("dataReferencia", "2026-12-21");
        input.put("meta", Map.of("canal", "PORTAL", "itens", List.of(1, 2)));

        KieEvaluationResult result = evaluator.evaluate(compiled, input, List.of());

        assertThat(result.hasErrors()).isFalse();
        assertThat(result.durationMicros()).isPositive();
        assertThat(result.outputs().get("PontuacaoParcial")).isEqualTo(new BigDecimal("750"));
        assertThat(result.outputs().get("DecisaoFinal")).isEqualTo("APROVADO");
        assertThat(result.outputs().get("DataCalculada")).isEqualTo("2026-12-21");

        String json = new ObjectMapper().writeValueAsString(result);
        assertThat(json).contains("\"DecisaoFinal\":\"APROVADO\"").contains("\"2026-12-21\"");
    }

    @Test
    @DisplayName("CT-04: Deve suportar filtro decisionNames e expor diagnóstico em decisão inexistente")
    void deveFiltrarDecisoesEExporErroFeel() {
        CompiledKieSnapshot compiled = compiler.compile(
            KieRuntimeTestFixtures.candidate("evt-1", KieRuntimeTestFixtures.ENGINE_KEY, 1, KieRuntimeTestFixtures.drdScorecardDmn(700)),
            KieRuntimeTestFixtures.NOW
        );

        KieEvaluationResult partial = evaluator.evaluate(
            compiled,
            Map.of("idade", 20, "renda", 6000, "dataReferencia", "2026-12-21"),
            List.of("PontuacaoParcial")
        );
        assertThat(partial.hasErrors()).isFalse();
        assertThat(partial.outputs()).containsOnlyKeys("PontuacaoParcial");
        assertThat(partial.outputs().get("PontuacaoParcial")).isEqualTo(new BigDecimal("350"));

        KieEvaluationResult unknown = evaluator.evaluate(
            compiled,
            Map.of("idade", 20, "renda", 6000),
            List.of("DecisaoInexistente")
        );
        assertThat(unknown.hasErrors()).isTrue();
        assertThat(unknown.messages()).isNotEmpty();
    }

    @Test
    void deveRejeitarSnapshotIncompativel() {
        CompiledKieSnapshot foreign = () -> null;
        assertThatThrownBy(() -> evaluator.evaluate(foreign, Map.of(), List.of()))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
