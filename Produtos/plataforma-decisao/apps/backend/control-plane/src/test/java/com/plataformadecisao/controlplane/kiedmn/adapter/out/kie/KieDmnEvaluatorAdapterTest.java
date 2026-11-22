package com.plataformadecisao.controlplane.kiedmn.adapter.out.kie;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnPayloadTooLargeException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnSecurityViolationException;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnDraft;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnEvaluationResult;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class KieDmnEvaluatorAdapterTest {

    private static final String DRD_SCORECARD_DMN = """
        <?xml version="1.0" encoding="UTF-8"?>
        <dmn:definitions xmlns="https://www.omg.org/spec/DMN/20230324/MODEL/"
                         xmlns:dmn="https://www.omg.org/spec/DMN/20230324/MODEL/"
                         xmlns:feel="https://www.omg.org/spec/DMN/20230324/FEEL/"
                         id="_def_drd"
                         name="CreditoDrdScorecard"
                         namespace="https://plataforma-decisao.local/dmn/drd-scorecard"
                         expressionLanguage="https://www.omg.org/spec/DMN/20230324/FEEL/"
                         typeLanguage="https://www.omg.org/spec/DMN/20230324/FEEL/">
          <dmn:inputData id="_in_idade" name="idade">
            <dmn:variable id="_var_idade" name="idade" typeRef="number"/>
          </dmn:inputData>
          <dmn:inputData id="_in_renda" name="renda">
            <dmn:variable id="_var_renda" name="renda" typeRef="number"/>
          </dmn:inputData>
          <dmn:inputData id="_in_data" name="dataReferencia">
            <dmn:variable id="_var_data" name="dataReferencia" typeRef="string"/>
          </dmn:inputData>

          <dmn:decision id="_dec_score" name="PontuacaoParcial">
            <dmn:variable id="_var_score" name="PontuacaoParcial" typeRef="number"/>
            <dmn:informationRequirement id="_ir_1"><dmn:requiredInput href="#_in_idade"/></dmn:informationRequirement>
            <dmn:informationRequirement id="_ir_2"><dmn:requiredInput href="#_in_renda"/></dmn:informationRequirement>
            <dmn:decisionTable id="_dt_score" hitPolicy="COLLECT" aggregation="SUM" outputLabel="PontuacaoParcial">
              <dmn:input id="_c_idade">
                <dmn:inputExpression id="_ie_idade" typeRef="number"><dmn:text>idade</dmn:text></dmn:inputExpression>
              </dmn:input>
              <dmn:input id="_c_renda">
                <dmn:inputExpression id="_ie_renda" typeRef="number"><dmn:text>renda</dmn:text></dmn:inputExpression>
              </dmn:input>
              <dmn:output id="_o_pts" typeRef="number"/>
              <dmn:rule id="_rs1">
                <dmn:inputEntry id="_ie1"><dmn:text>&gt;= 25</dmn:text></dmn:inputEntry>
                <dmn:inputEntry id="_ie2"><dmn:text>-</dmn:text></dmn:inputEntry>
                <dmn:outputEntry id="_oe1"><dmn:text>400</dmn:text></dmn:outputEntry>
              </dmn:rule>
              <dmn:rule id="_rs2">
                <dmn:inputEntry id="_ie3"><dmn:text>-</dmn:text></dmn:inputEntry>
                <dmn:inputEntry id="_ie4"><dmn:text>&gt;= 5000</dmn:text></dmn:inputEntry>
                <dmn:outputEntry id="_oe2"><dmn:text>350</dmn:text></dmn:outputEntry>
              </dmn:rule>
            </dmn:decisionTable>
          </dmn:decision>

          <dmn:decision id="_dec_final" name="DecisaoFinal">
            <dmn:variable id="_var_final" name="DecisaoFinal" typeRef="string"/>
            <dmn:informationRequirement id="_ir_dep"><dmn:requiredDecision href="#_dec_score"/></dmn:informationRequirement>
            <dmn:literalExpression id="_le_final" typeRef="string">
              <dmn:text>if PontuacaoParcial &gt;= 700 then "APROVADO" else "REVISAR"</dmn:text>
            </dmn:literalExpression>
          </dmn:decision>

          <dmn:decision id="_dec_data" name="DataCalculada">
            <dmn:variable id="_var_dt" name="DataCalculada" typeRef="date"/>
            <dmn:informationRequirement id="_ir_dt"><dmn:requiredInput href="#_in_data"/></dmn:informationRequirement>
            <dmn:literalExpression id="_le_dt" typeRef="date">
              <dmn:text>date(dataReferencia)</dmn:text>
            </dmn:literalExpression>
          </dmn:decision>
        </dmn:definitions>
        """;

    private final KieDmnEvaluatorAdapter adapter = new KieDmnEvaluatorAdapter(new KieDmnModelValidatorAdapter());

    @Test
    @DisplayName("CT-01 / CT-05: Deve avaliar DRD encadeado com COLLECT SUM, converter temporais FEEL e serializar com Jackson 3")
    void deveAvaliarDrdScorecardCollectSumESerializarJackson3() {
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("idade", 30);
        input.put("renda", 7500.50);
        input.put("dataReferencia", "2026-11-22");
        input.put("metadadoExtra", Map.of("canal", "PORTAL", "itens", List.of(1, 2)));

        KieDmnEvaluationResult result = adapter.evaluate(DRD_SCORECARD_DMN, input, List.of());

        assertThat(result.hasErrors()).isFalse();
        assertThat(result.modelNamespace()).isEqualTo("https://plataforma-decisao.local/dmn/drd-scorecard");
        assertThat(result.modelName()).isEqualTo("CreditoDrdScorecard");
        assertThat(result.durationMicros()).isPositive();
        assertThat(result.decisions()).hasSize(3);
        assertThat(result.outputs().get("PontuacaoParcial")).isEqualTo(new BigDecimal("750"));
        assertThat(result.outputs().get("DecisaoFinal")).isEqualTo("APROVADO");
        assertThat(result.outputs().get("DataCalculada")).isEqualTo("2026-11-22");

        // Garante compatibilidade integral da saída com Jackson 3 (Spring Boot 4.2)
        String json = new ObjectMapper().writeValueAsString(result);
        assertThat(json).contains("\"DecisaoFinal\":\"APROVADO\"").contains("\"2026-11-22\"");
    }

    @Test
    @DisplayName("CT-02 / CT-03: Deve filtrar por decisionNames e expor diagnósticos FEEL quando decisão inexistente ou erro ocorrer")
    void deveFiltrarDecisoesEExporMensagensFeel() {
        KieDmnEvaluationResult partial = adapter.evaluate(
            DRD_SCORECARD_DMN,
            Map.of("idade", 20, "renda", 6000, "dataReferencia", "2026-11-22"),
            List.of("PontuacaoParcial")
        );
        assertThat(partial.hasErrors()).isFalse();
        assertThat(partial.outputs()).containsOnlyKeys("PontuacaoParcial");
        assertThat(partial.outputs().get("PontuacaoParcial")).isEqualTo(new BigDecimal("350"));

        // Decisão inexistente gera diagnóstico estruturado FEEL/KIE com hasErrors = true
        KieDmnEvaluationResult unknownDecision = adapter.evaluate(
            DRD_SCORECARD_DMN,
            Map.of("idade", 20, "renda", 6000),
            List.of("DecisaoInexistente")
        );
        assertThat(unknownDecision.hasErrors()).isTrue();
        assertThat(unknownDecision.messages()).isNotEmpty();
        assertThat(unknownDecision.messages().getFirst().text()).isNotBlank();
    }

    @Test
    @DisplayName("CT-07: Deve aplicar bloqueio anti-XXE e limite 512 KB antes de avaliar o modelo")
    void deveBloquearXxeEPayloadAcima512Kb() {
        String xxeXml = "<?xml version=\"1.0\"?><!DOCTYPE x [<!ENTITY xxe SYSTEM \"file:///etc/passwd\">]><definitions/>";
        assertThatThrownBy(() -> adapter.evaluate(xxeXml, Map.of(), List.of()))
            .isInstanceOf(KieDmnSecurityViolationException.class);

        String oversized = "<definitions>" + "X".repeat(KieDmnDraft.MAX_XML_BYTES + 1) + "</definitions>";
        assertThatThrownBy(() -> adapter.evaluate(oversized, Map.of(), List.of()))
            .isInstanceOf(KieDmnPayloadTooLargeException.class);
    }
}
