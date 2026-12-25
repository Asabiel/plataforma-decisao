package com.plataformadecisao.controlplane.kiedmn;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence.KieDmnDraftDocument;
import com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence.SpringDataKieDmnDraftRepository;
import com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence.SpringDataKieEngineRepository;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnDraft;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.IndexInfo;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mongodb.MongoDBContainer;
import tools.jackson.databind.ObjectMapper;

/**
 * Integração ponta a ponta dos rascunhos DMN seguros ({@code kie_drafts}) com MongoDB 8 real — US-010.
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
class KieDmnDraftControlPlaneIT {

    @Container
    @ServiceConnection
    static MongoDBContainer mongoDBContainer = new MongoDBContainer("mongo:8");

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

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private SpringDataKieEngineRepository engineRepository;

    @Autowired
    private SpringDataKieDmnDraftRepository draftRepository;

    @Autowired
    private MongoTemplate mongoTemplate;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void cleanCollections() {
        draftRepository.deleteAll();
        engineRepository.deleteAll();
    }

    @Test
    @DisplayName("Deve criar índices obrigatórios na coleção kie_drafts")
    void deveCriarIndicesKieDrafts() {
        List<IndexInfo> indexes = mongoTemplate.indexOps(KieDmnDraftDocument.class).getIndexInfo();
        Map<String, IndexInfo> byName = indexes.stream()
            .collect(Collectors.toMap(IndexInfo::getName, index -> index));

        assertThat(byName).containsKeys("idx_kie_drafts_tenant_engine_key_unique", "idx_kie_drafts_updated_at_desc");
        assertThat(byName.get("idx_kie_drafts_tenant_engine_key_unique").isUnique()).isTrue();
    }

    @Test
    @DisplayName("CT-01..CT-06: ciclo completo de rascunho DMN, proteção XXE/512 KB, INVALID_DMN_MODEL e 409 mantendo rascunho anterior")
    void deveGerenciarRascunhoComSegurancaEConcorrencia() throws Exception {
        mockMvc.perform(post("/api/v1/kie-engines")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {
                  "engineKey": "credito-dmn",
                  "name": "Avaliação de Crédito DMN",
                  "modelNamespace": "https://plataforma-decisao.local/dmn/credito-dmn",
                  "modelName": "CreditoPF"
                }
                """))
            .andExpect(status().isCreated());

        String draftUrl = "/api/v1/kie-engines/credito-dmn/draft";

        // CT-01: inicialmente vazio (404 KIE_DRAFT_NOT_FOUND)
        mockMvc.perform(get(draftUrl))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("KIE_DRAFT_NOT_FOUND"));

        // CT-02: cria v0 válido com resumo extraído
        String createBody = objectMapper.writeValueAsString(Map.of("dmnXml", VALID_DMN));
        mockMvc.perform(put(draftUrl).contentType(MediaType.APPLICATION_JSON).header("X-Actor-Id", "ana").content(createBody))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.version").value(0))
            .andExpect(jsonPath("$.updatedBy").value("ana"))
            .andExpect(jsonPath("$.modelSummary.modelName").value("CreditoPF"))
            .andExpect(jsonPath("$.modelSummary.decisionNames[0]").value("Classificacao"))
            .andExpect(jsonPath("$.modelSummary.inputDataNames[0]").value("score"));

        // CT-06: atualiza v0 -> v1
        String updatedXml = VALID_DMN.replace("700", "750");
        String updateBody = objectMapper.writeValueAsString(Map.of("dmnXml", updatedXml, "version", 0));
        mockMvc.perform(put(draftUrl).contentType(MediaType.APPLICATION_JSON).content(updateBody))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.version").value(1));

        // Concorrência com versão obsoleta 0 -> 409
        mockMvc.perform(put(draftUrl).contentType(MediaType.APPLICATION_JSON).content(updateBody))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("KIE_DRAFT_CONCURRENCY_CONFLICT"));

        // CT-03: rejeição XXE
        String xxeXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <!DOCTYPE dmn [ <!ENTITY xxe SYSTEM "file:///etc/passwd"> ]>
            <dmn:definitions xmlns="https://www.omg.org/spec/DMN/20230324/MODEL/"
                             xmlns:dmn="https://www.omg.org/spec/DMN/20230324/MODEL/"
                             id="_d1" name="XXE" namespace="https://plataforma-decisao.local/dmn/xxe"/>
            """;
        mockMvc.perform(put(draftUrl)
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(Map.of("dmnXml", xxeXml, "version", 1))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("DMN_SECURITY_VIOLATION"));

        // CT-04: rejeição > 512 KB
        String oversizeXml = "<dmn:definitions>" + "x".repeat(KieDmnDraft.MAX_XML_BYTES) + "</dmn:definitions>";
        mockMvc.perform(put(draftUrl)
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(Map.of("dmnXml", oversizeXml, "version", 1))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("DMN_PAYLOAD_TOO_LARGE"));

        // CT-05: rejeição DMN inválido sem decisões -> preserva v1 intacta
        String noDecisionsXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <dmn:definitions xmlns="https://www.omg.org/spec/DMN/20230324/MODEL/"
                             xmlns:dmn="https://www.omg.org/spec/DMN/20230324/MODEL/"
                             id="_def_vazio" name="Vazio" namespace="https://plataforma-decisao.local/dmn/vazio"/>
            """;
        mockMvc.perform(put(draftUrl)
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(Map.of("dmnXml", noDecisionsXml, "version", 1))))
            .andExpect(status().isUnprocessableContent())
            .andExpect(jsonPath("$.code").value("INVALID_DMN_MODEL"));

        // Garante que v1 não foi corrompida
        mockMvc.perform(get(draftUrl))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.version").value(1))
            .andExpect(jsonPath("$.dmnXml").value(updatedXml));
    }
}
