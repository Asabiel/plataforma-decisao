package com.plataformadecisao.controlplane.regression.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.plataformadecisao.controlplane.regression.domain.exception.RegressionExceptions.InvalidScenarioException;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ScesimXmlParserTest {

    @Test
    @DisplayName("Deve importar cenários válidos GIVEN/EXPECT de arquivo .scesim")
    void deveImportarScesimValido() {
        String xml = """
            <ScenarioSimulationModel>
              <simulation>
                <scesimModelDescriptor>
                  <factMappings>
                    <FactMapping>
                      <factName>idade</factName>
                      <expressionName>idade</expressionName>
                      <type>GIVEN</type>
                    </FactMapping>
                    <FactMapping>
                      <factName>aprovado</factName>
                      <expressionName>aprovado</expressionName>
                      <type>EXPECT</type>
                    </FactMapping>
                  </factMappings>
                </scesimModelDescriptor>
                <scesimData>
                  <Scenario>
                    <factMappingValues>
                      <FactMappingValue><factName>Description</factName><rawValue>Maioridade OK</rawValue></FactMappingValue>
                      <FactMappingValue><factName>idade</factName><expressionName>idade</expressionName><rawValue>25</rawValue></FactMappingValue>
                      <FactMappingValue><factName>aprovado</factName><expressionName>aprovado</expressionName><rawValue>true</rawValue></FactMappingValue>
                    </factMappingValues>
                  </Scenario>
                </scesimData>
              </simulation>
            </ScenarioSimulationModel>
            """;

        List<ScesimXmlParser.ParsedScenario> scenarios = ScesimXmlParser.parse(xml);

        assertThat(scenarios).hasSize(1);
        ScesimXmlParser.ParsedScenario s = scenarios.getFirst();
        assertThat(s.name()).isEqualTo("Maioridade OK");
        assertThat(s.input()).containsEntry("idade", new BigDecimal("25"));
        assertThat(s.expectedOutput()).containsEntry("aprovado", true);
    }

    @Test
    @DisplayName("Deve rejeitar XML .scesim com DOCTYPE/ENTITY (anti-XXE RN-014)")
    void deveRejeitarXxe() {
        String malicious = """
            <?xml version="1.0"?>
            <!DOCTYPE foo [ <!ENTITY xxe SYSTEM "file:///etc/passwd"> ]>
            <ScenarioSimulationModel><Scenario/></ScenarioSimulationModel>
            """;

        assertThatThrownBy(() -> ScesimXmlParser.parse(malicious))
            .isInstanceOf(InvalidScenarioException.class)
            .extracting("code")
            .isEqualTo("DMN_SECURITY_VIOLATION");
    }

    @Test
    @DisplayName("Deve interpretar todos os tipos escalares, fallback de nome, campos vazios e nós aninhados")
    void deveInterpretarTiposEscalaresEFallbacks() {
        String xml = """
            <ScenarioSimulationModel>
              <simulation>
                <scesimModelDescriptor>
                  <factMappings>
                    <FactMapping><factName>flag</factName><expressionName>flag</expressionName><type>GIVEN</type></FactMapping>
                    <FactMapping><factName>tag</factName><expressionName>tag</expressionName><type>GIVEN</type></FactMapping>
                    <FactMapping><factName>plano</factName><type>GIVEN</type></FactMapping>
                    <FactMapping><factName>valor</factName><expressionName>valor</expressionName><type>EXPECT</type></FactMapping>
                    <FactMapping><factName>status</factName><expressionName>status</expressionName><type>EXPECT</type></FactMapping>
                  </factMappings>
                </scesimModelDescriptor>
                <scesimData>
                  <Scenario>
                    <factMappingValues>
                      <FactMappingValue><factName>flag</factName><expressionName>flag</expressionName><rawValue>false</rawValue></FactMappingValue>
                      <FactMappingValue><factName>tag</factName><expressionName>tag</expressionName><rawValue>"VIP"</rawValue></FactMappingValue>
                      <FactMappingValue><factName>plano</factName><rawValue>OURO</rawValue></FactMappingValue>
                      <FactMappingValue><factName>ignorado</factName><rawValue>   </rawValue></FactMappingValue>
                      <FactMappingValue><factName>valor</factName><expressionName>valor</expressionName><rawValue>-12.50</rawValue></FactMappingValue>
                      <FactMappingValue><factName>status</factName><expressionName>status</expressionName><rawValue>true</rawValue></FactMappingValue>
                    </factMappingValues>
                  </Scenario>
                </scesimData>
              </simulation>
            </ScenarioSimulationModel>
            """;

        List<ScesimXmlParser.ParsedScenario> list = ScesimXmlParser.parse(xml);
        assertThat(list).hasSize(1);
        ScesimXmlParser.ParsedScenario s = list.getFirst();
        assertThat(s.name()).isEqualTo("Cenário SCESIM #1");
        assertThat(s.input()).containsEntry("flag", Boolean.FALSE);
        assertThat(s.input()).containsEntry("tag", "VIP");
        assertThat(s.input()).containsEntry("plano", "OURO");
        assertThat(s.input()).doesNotContainKey("ignorado");
        assertThat(s.expectedOutput()).containsEntry("valor", new BigDecimal("-12.50"));
        assertThat(s.expectedOutput()).containsEntry("status", Boolean.TRUE);
    }

    @Test
    @DisplayName("Deve tratar nós aninhados <name>, ausência de <type> e campos sem chave")
    void deveTratarNosAninhadosETypeAusente() {
        String xml = """
            <ScenarioSimulationModel>
              <simulation>
                <scesimModelDescriptor>
                  <factMappings>
                    <FactMapping><factName><name>idade</name></factName><expressionName><name>idade</name></expressionName></FactMapping>
                  </factMappings>
                </scesimModelDescriptor>
                <scesimData>
                  <Scenario>
                    <factMappingValues>
                      <FactMappingValue><factName><name>idade</name></factName><expressionName><name>idade</name></expressionName><rawValue>30</rawValue></FactMappingValue>
                      <FactMappingValue><rawValue>ignored</rawValue></FactMappingValue>
                    </factMappingValues>
                  </Scenario>
                </scesimData>
              </simulation>
            </ScenarioSimulationModel>
            """;

        List<ScesimXmlParser.ParsedScenario> list = ScesimXmlParser.parse(xml);
        assertThat(list).hasSize(1);
        assertThat(list.getFirst().input()).containsEntry("idade", new BigDecimal("30"));
        assertThat(list.getFirst().input()).hasSize(1);

        assertThatThrownBy(() -> ScesimXmlParser.parse(null))
            .isInstanceOf(InvalidScenarioException.class)
            .extracting("code").isEqualTo("INVALID_SCESIM_FORMAT");
    }

    @Test
    @DisplayName("Deve rejeitar XML acima de 2 MB")
    void deveRejeitarArquivoAcimaDoLimite() {
        String huge = "<ScenarioSimulationModel>" + "a".repeat(ScesimXmlParser.MAX_BYTES + 10) + "</ScenarioSimulationModel>";
        assertThatThrownBy(() -> ScesimXmlParser.parse(huge))
            .isInstanceOf(InvalidScenarioException.class)
            .extracting("code").isEqualTo("SCENARIO_PAYLOAD_TOO_LARGE");
    }

    @Test
    @DisplayName("Deve rejeitar XML vazio, malformado ou sem Scenario")
    void deveRejeitarEntradasInvalidas() {
        assertThatThrownBy(() -> ScesimXmlParser.parse("   "))
            .isInstanceOf(InvalidScenarioException.class)
            .extracting("code").isEqualTo("INVALID_SCESIM_FORMAT");

        assertThatThrownBy(() -> ScesimXmlParser.parse("<ScenarioSimulationModel/>"))
            .isInstanceOf(InvalidScenarioException.class)
            .extracting("code").isEqualTo("INVALID_SCESIM_FORMAT");

        assertThatThrownBy(() -> ScesimXmlParser.parse("<broken>"))
            .isInstanceOf(InvalidScenarioException.class)
            .extracting("code").isEqualTo("INVALID_SCESIM_FORMAT");
    }
}
