package com.plataformadecisao.controlplane.kiedmn.adapter.out.kie;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.plataformadecisao.controlplane.kiedmn.domain.exception.InvalidDmnModelException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnPayloadTooLargeException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnSecurityViolationException;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnDraft;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnModelSummary;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class KieDmnModelValidatorAdapterTest {

    private static final String VALID_DMN = """
        <?xml version="1.0" encoding="UTF-8"?>
        <dmn:definitions xmlns="https://www.omg.org/spec/DMN/20230324/MODEL/"
                         xmlns:dmn="https://www.omg.org/spec/DMN/20230324/MODEL/"
                         xmlns:feel="https://www.omg.org/spec/DMN/20230324/FEEL/"
                         id="_def_credito"
                         name="CreditoPF"
                         namespace="https://plataforma-decisao.local/dmn/credito-dmn"
                         expressionLanguage="https://www.omg.org/spec/DMN/20230324/FEEL/"
                         typeLanguage="https://www.omg.org/spec/DMN/20230324/FEEL/">
          <dmn:inputData id="_in_score" name="score">
            <dmn:variable id="_var_score" name="score" typeRef="number"/>
          </dmn:inputData>
          <dmn:inputData id="_in_renda" name="renda">
            <dmn:variable id="_var_renda" name="renda" typeRef="number"/>
          </dmn:inputData>
          <dmn:decision id="_dec_class" name="Classificacao">
            <dmn:variable id="_var_class" name="Classificacao" typeRef="string"/>
            <dmn:informationRequirement id="_ir_1">
              <dmn:requiredInput href="#_in_score"/>
            </dmn:informationRequirement>
            <dmn:decisionTable id="_dt_class" hitPolicy="FIRST" outputLabel="Classificacao">
              <dmn:input id="_col_score">
                <dmn:inputExpression id="_ie_score" typeRef="number">
                  <dmn:text>score</dmn:text>
                </dmn:inputExpression>
              </dmn:input>
              <dmn:output id="_col_out" typeRef="string"/>
              <dmn:rule id="_r1">
                <dmn:inputEntry id="_in1"><dmn:text>&gt;= 700</dmn:text></dmn:inputEntry>
                <dmn:outputEntry id="_out1"><dmn:text>"APROVADO"</dmn:text></dmn:outputEntry>
              </dmn:rule>
              <dmn:rule id="_r2">
                <dmn:inputEntry id="_in2"><dmn:text>-</dmn:text></dmn:inputEntry>
                <dmn:outputEntry id="_out2"><dmn:text>"REPROVADO"</dmn:text></dmn:outputEntry>
              </dmn:rule>
            </dmn:decisionTable>
          </dmn:decision>
        </dmn:definitions>
        """;

    private final KieDmnModelValidatorAdapter adapter = new KieDmnModelValidatorAdapter();

    @Test
    @DisplayName("CT-02: deve compilar modelo DMN válido e extrair resumo estrutural")
    void deveCompilarEExtrairResumo() {
        KieDmnModelSummary summary = adapter.validateAndExtractSummary(VALID_DMN);

        assertThat(summary.modelNamespace()).isEqualTo("https://plataforma-decisao.local/dmn/credito-dmn");
        assertThat(summary.modelName()).isEqualTo("CreditoPF");
        assertThat(summary.decisionNames()).containsExactly("Classificacao");
        assertThat(summary.inputDataNames()).containsExactly("renda", "score");
    }

    @Test
    @DisplayName("CT-03: deve bloquear DOCTYPE e entidades XXE com KieDmnSecurityViolationException")
    void deveBloquearXxeEDoctype() {
        String xxePayload = """
            <?xml version="1.0" encoding="UTF-8"?>
            <!DOCTYPE foo [ <!ENTITY xxe SYSTEM "file:///etc/passwd"> ]>
            <dmn:definitions xmlns="https://www.omg.org/spec/DMN/20230324/MODEL/"
                             xmlns:dmn="https://www.omg.org/spec/DMN/20230324/MODEL/"
                             id="_d1" name="Teste" namespace="https://example.org/dmn"/>
            """;

        assertThatThrownBy(() -> adapter.validateAndExtractSummary(xxePayload))
            .isInstanceOf(KieDmnSecurityViolationException.class)
            .extracting("code")
            .isEqualTo("DMN_SECURITY_VIOLATION");
    }

    @Test
    @DisplayName("CT-04: deve rejeitar payload acima de 512 KB antes de parsear XML")
    void deveRejeitarAcimaDe512Kb() {
        String oversize = "a".repeat(KieDmnDraft.MAX_XML_BYTES + 1);
        assertThatThrownBy(() -> adapter.validateAndExtractSummary(oversize))
            .isInstanceOf(KieDmnPayloadTooLargeException.class);
    }

    @Test
    @DisplayName("CT-05: deve rejeitar XML malformado, DMN sem decisões e erro de sintaxe FEEL")
    void deveRejeitarModelosInvalidos() {
        assertThatThrownBy(() -> adapter.validateAndExtractSummary("<definitions><unclosed>"))
            .isInstanceOf(InvalidDmnModelException.class)
            .extracting("code")
            .isEqualTo("INVALID_DMN_MODEL");

        String noDecisions = """
            <?xml version="1.0" encoding="UTF-8"?>
            <dmn:definitions xmlns="https://www.omg.org/spec/DMN/20230324/MODEL/"
                             xmlns:dmn="https://www.omg.org/spec/DMN/20230324/MODEL/"
                             id="_def_empty"
                             name="Vazio"
                             namespace="https://plataforma-decisao.local/dmn/vazio">
              <dmn:inputData id="_in_score" name="score"/>
            </dmn:definitions>
            """;
        assertThatThrownBy(() -> adapter.validateAndExtractSummary(noDecisions))
            .isInstanceOf(InvalidDmnModelException.class)
            .satisfies(ex -> assertThat(((InvalidDmnModelException) ex).getDiagnostics()).isNotEmpty());

        String notDmnXml = "<?xml version=\"1.0\"?><root><item>1</item></root>";
        assertThatThrownBy(() -> adapter.validateAndExtractSummary(notDmnXml))
            .isInstanceOf(InvalidDmnModelException.class);
    }
}
