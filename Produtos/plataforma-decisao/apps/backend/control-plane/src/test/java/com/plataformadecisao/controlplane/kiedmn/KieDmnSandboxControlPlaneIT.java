package com.plataformadecisao.controlplane.kiedmn;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence.SpringDataKieDmnDraftRepository;
import com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence.SpringDataKieEngineRepository;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mongodb.MongoDBContainer;
import tools.jackson.databind.ObjectMapper;

/**
 * Integração ponta a ponta do Sandbox DMN read-only ({@code /api/v1/kie-engines/{key}/simulate}) com MongoDB 8 — US-011.
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
        "app.topology.consumer.auto-startup=false",
        "app.audit.consumer.auto-startup=false", "app.analytics.consumer.auto-startup=false",
        "app.experiment.shadow-consumer.auto-startup=false"
    }
)
@AutoConfigureMockMvc
@Testcontainers
class KieDmnSandboxControlPlaneIT {

    @Container
    @ServiceConnection
    static MongoDBContainer mongoDBContainer = new MongoDBContainer("mongo:8");

    private static final String DRD_DMN_XML = """
        <?xml version="1.0" encoding="UTF-8"?>
        <dmn:definitions xmlns="https://www.omg.org/spec/DMN/20230324/MODEL/"
                         xmlns:dmn="https://www.omg.org/spec/DMN/20230324/MODEL/"
                         xmlns:feel="https://www.omg.org/spec/DMN/20230324/FEEL/"
                         id="_def_it"
                         name="CreditoSandboxIT"
                         namespace="https://plataforma-decisao.local/dmn/sandbox-it"
                         expressionLanguage="https://www.omg.org/spec/DMN/20230324/FEEL/"
                         typeLanguage="https://www.omg.org/spec/DMN/20230324/FEEL/">
          <dmn:inputData id="_in_score" name="score">
            <dmn:variable id="_var_score" name="score" typeRef="number"/>
          </dmn:inputData>
          <dmn:decision id="_dec_faixa" name="FaixaRisco">
            <dmn:variable id="_var_faixa" name="FaixaRisco" typeRef="number"/>
            <dmn:informationRequirement id="_ir_1"><dmn:requiredInput href="#_in_score"/></dmn:informationRequirement>
            <dmn:decisionTable id="_dt_faixa" hitPolicy="COLLECT" aggregation="SUM" outputLabel="FaixaRisco">
              <dmn:input id="_c_s">
                <dmn:inputExpression id="_ie_s" typeRef="number"><dmn:text>score</dmn:text></dmn:inputExpression>
              </dmn:input>
              <dmn:output id="_o_f" typeRef="number"/>
              <dmn:rule id="_rf1">
                <dmn:inputEntry id="_if1"><dmn:text>&gt;= 700</dmn:text></dmn:inputEntry>
                <dmn:outputEntry id="_of1"><dmn:text>600</dmn:text></dmn:outputEntry>
              </dmn:rule>
              <dmn:rule id="_rf2">
                <dmn:inputEntry id="_if2"><dmn:text>&gt;= 500</dmn:text></dmn:inputEntry>
                <dmn:outputEntry id="_of2"><dmn:text>150</dmn:text></dmn:outputEntry>
              </dmn:rule>
            </dmn:decisionTable>
          </dmn:decision>
          <dmn:decision id="_dec_res" name="Classificacao">
            <dmn:variable id="_var_res" name="Classificacao" typeRef="string"/>
            <dmn:informationRequirement id="_ir_dep"><dmn:requiredDecision href="#_dec_faixa"/></dmn:informationRequirement>
            <dmn:literalExpression id="_le_res" typeRef="string">
              <dmn:text>if FaixaRisco &gt;= 700 then "APROVADO" else "REPROVADO"</dmn:text>
            </dmn:literalExpression>
          </dmn:decision>
        </dmn:definitions>
        """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private SpringDataKieEngineRepository engineRepository;

    @Autowired
    private SpringDataKieDmnDraftRepository draftRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void cleanDb() {
        draftRepository.deleteAll();
        engineRepository.deleteAll();
    }

    @Test
    @DisplayName("CT-01..CT-05: Deve simular DRD + COLLECT SUM contra rascunho MongoDB sem efeitos colaterais e tratar 404 PUBLISHED")
    void deveExecutarSandboxDmnReadOnlyPontaAPonta() throws Exception {
        // 1. Cadastra motor DMN sem rascunho -> simulate retorna 404 KIE_DRAFT_NOT_FOUND
        mockMvc.perform(post("/api/v1/kie-engines")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "engineKey": "sandbox-it-dmn",
                      "name": "Motor Sandbox IT",
                      "modelNamespace": "https://plataforma-decisao.local/dmn/sandbox-it",
                      "modelName": "CreditoSandboxIT"
                    }
                    """))
            .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/kie-engines/sandbox-it-dmn/simulate")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "target": "DRAFT", "input": { "score": 780 } }
                    """))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("KIE_DRAFT_NOT_FOUND"));

        // 2. Salva rascunho DMN válido (versão 0)
        String saveBody = objectMapper.writeValueAsString(Map.of("dmnXml", DRD_DMN_XML));
        mockMvc.perform(put("/api/v1/kie-engines/sandbox-it-dmn/draft")
                .contentType(MediaType.APPLICATION_JSON)
                .content(saveBody))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.version").value(0));

        // 3. Simula todas as decisões do DRD em DRAFT
        mockMvc.perform(post("/api/v1/kie-engines/sandbox-it-dmn/simulate")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "target": "DRAFT", "input": { "score": 780 } }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.engineKey").value("sandbox-it-dmn"))
            .andExpect(jsonPath("$.target").value("DRAFT"))
            .andExpect(jsonPath("$.ruleVersion").value(nullValue()))
            .andExpect(jsonPath("$.hasErrors").value(false))
            .andExpect(jsonPath("$.outputs.FaixaRisco").value(750))
            .andExpect(jsonPath("$.outputs.Classificacao").value("APROVADO"))
            .andExpect(jsonPath("$.decisions", hasSize(2)));

        // 4. Seleção parcial por decisionNames
        mockMvc.perform(post("/api/v1/kie-engines/sandbox-it-dmn/simulate")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "target": "DRAFT",
                      "input": { "score": 550 },
                      "decisionNames": ["FaixaRisco"]
                    }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.outputs.FaixaRisco").value(150))
            .andExpect(jsonPath("$.outputs.Classificacao").doesNotExist());

        // 5. PUBLISHED sem versão publicada retorna 404 KIE_SNAPSHOT_NOT_FOUND e versão rascunho permanece intacta (v0)
        mockMvc.perform(post("/api/v1/kie-engines/sandbox-it-dmn/simulate")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "target": "PUBLISHED", "input": { "score": 780 } }
                    """))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("KIE_SNAPSHOT_NOT_FOUND"));

        mockMvc.perform(get("/api/v1/kie-engines/sandbox-it-dmn/draft"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.version").value(0));

        // 6. Segregação total: área nativa /api/v1/engines não enxerga sandbox-it-dmn (RN-013)
        mockMvc.perform(get("/api/v1/engines/sandbox-it-dmn"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("ENGINE_NOT_FOUND"));

        assertThat(draftRepository.findByEngineKey("sandbox-it-dmn")).isPresent();
    }
}
