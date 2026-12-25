package com.plataformadecisao.controlplane.analysis.adapter.out.kie;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.plataformadecisao.controlplane.kiedmn.domain.port.out.DmnModelValidatorPort;
import com.plataformadecisao.core.analysis.AnalysisFindingType;
import com.plataformadecisao.core.analysis.AnalysisSeverity;
import com.plataformadecisao.core.analysis.RuleAnalysisFinding;
import com.plataformadecisao.core.analysis.StaticAnalysisReport;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.kie.dmn.api.core.DMNMessage;

class KieDmnStaticAnalyzerAdapterTest {

    @Test
    @DisplayName("Deve validar anti-XXE antes de executar análise estática DMN")
    void deveInvocarValidadorAntesDaAnalise() {
        DmnModelValidatorPort validator = mock(DmnModelValidatorPort.class);
        KieDmnStaticAnalyzerAdapter adapter = new KieDmnStaticAnalyzerAdapter(validator);
        String dmn = """
            <definitions xmlns="https://www.omg.org/spec/DMN/20191111/MODEL/"
                         namespace="https://pd.local/test" name="Teste" id="defs_1">
              <inputData id="in_1" name="score">
                <variable name="score" typeRef="number"/>
              </inputData>
              <decision id="dec_1" name="Decisao">
                <variable name="Decisao" typeRef="string"/>
                <informationRequirement id="ir_1"><requiredInput href="#in_1"/></informationRequirement>
                <decisionTable id="dt_1" hitPolicy="FIRST">
                  <input id="dt_in_1"><inputExpression typeRef="number"><text>score</text></inputExpression></input>
                  <output id="dt_out_1" name="Decisao" typeRef="string"/>
                  <rule id="r_1">
                    <inputEntry id="ie_1"><text>&gt;= 700</text></inputEntry>
                    <outputEntry id="oe_1"><text>"APROVADO"</text></outputEntry>
                  </rule>
                </decisionTable>
              </decision>
            </definitions>
            """;

        StaticAnalysisReport report = adapter.analyze(dmn, 1, Instant.parse("2026-12-24T12:00:00Z"));
        verify(validator).validateAndExtractSummary(dmn);
        assertThat(report.engineType()).isEqualTo("APACHE_KIE_DMN");
        assertThat(report.draftVersion()).isEqualTo(1);
    }

    @Test
    @DisplayName("Deve mapear mensagens KIE (GAP, OVERLAP, MASKED) para tipos de finding da plataforma")
    void deveMapearMensagensKie() {
        DMNMessage gap = mock(DMNMessage.class);
        org.mockito.Mockito.when(gap.getText()).thenReturn("GAP detected for column score");
        org.mockito.Mockito.when(gap.getSeverity()).thenReturn(DMNMessage.Severity.WARN);
        org.mockito.Mockito.when(gap.getSourceId()).thenReturn("dt_1");

        RuleAnalysisFinding fGap = KieDmnStaticAnalyzerAdapter.mapMessage(gap);
        assertThat(fGap.findingType()).isEqualTo(AnalysisFindingType.GAP);
        assertThat(fGap.severity()).isEqualTo(AnalysisSeverity.WARNING);

        DMNMessage masked = mock(DMNMessage.class);
        org.mockito.Mockito.when(masked.getText()).thenReturn("Rule r2 is masked by r1");
        org.mockito.Mockito.when(masked.getSeverity()).thenReturn(DMNMessage.Severity.WARN);

        RuleAnalysisFinding fMasked = KieDmnStaticAnalyzerAdapter.mapMessage(masked);
        assertThat(fMasked.findingType()).isEqualTo(AnalysisFindingType.UNREACHABLE_RULE);
        assertThat(fMasked.severity()).isEqualTo(AnalysisSeverity.ERROR);

        DMNMessage overlap = mock(DMNMessage.class);
        org.mockito.Mockito.when(overlap.getText()).thenReturn("Overlap detected between r1 and r2");
        org.mockito.Mockito.when(overlap.getSeverity()).thenReturn(DMNMessage.Severity.ERROR);

        RuleAnalysisFinding fOverlap = KieDmnStaticAnalyzerAdapter.mapMessage(overlap);
        assertThat(fOverlap.findingType()).isEqualTo(AnalysisFindingType.OVERLAP);
        assertThat(fOverlap.severity()).isEqualTo(AnalysisSeverity.ERROR);
    }
}
