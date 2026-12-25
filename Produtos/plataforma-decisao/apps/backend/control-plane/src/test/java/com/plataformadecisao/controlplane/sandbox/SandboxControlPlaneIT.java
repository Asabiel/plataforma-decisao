package com.plataformadecisao.controlplane.sandbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.plataformadecisao.controlplane.engine.adapter.out.persistence.SpringDataEngineRepository;
import com.plataformadecisao.controlplane.ruleset.adapter.out.persistence.SpringDataRuleDraftRepository;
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

/**
 * Integração ponta a ponta do endpoint Sandbox no Control Plane com MongoDB 8 real — US-003.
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
class SandboxControlPlaneIT {

    @Container
    @ServiceConnection
    static MongoDBContainer mongoDBContainer = new MongoDBContainer("mongo:8");

    private static final String CREATE_ENGINE_JSON = """
        {
          "engineKey": "elegibilidade-sandbox",
          "name": "Elegibilidade Sandbox",
          "description": "Motor Sandbox IT",
          "inputFields": [
            { "name": "idade", "type": "NUMBER", "required": true },
            { "name": "rendaMensal", "type": "NUMBER", "required": true },
            { "name": "clienteVip", "type": "BOOLEAN", "required": false }
          ],
          "outputFields": [
            { "name": "aprovado", "type": "BOOLEAN" },
            { "name": "limiteSugerido", "type": "NUMBER" },
            { "name": "motivo", "type": "STRING" }
          ]
        }
        """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private SpringDataEngineRepository engineRepository;

    @Autowired
    private SpringDataRuleDraftRepository draftRepository;

    @BeforeEach
    void cleanDatabase() {
        draftRepository.deleteAll();
        engineRepository.deleteAll();
    }

    @Test
    @DisplayName("CT-01 -> CT-02 -> CT-05 -> CT-06: deve simular com BigDecimal exato, fallback/RN-009 e modo estritamente read-only")
    void shouldSimulateDraftWithoutSideEffectsAndSupportBigDecimalAndFallback() throws Exception {
        mockMvc.perform(post("/api/v1/engines")
                .contentType(MediaType.APPLICATION_JSON)
                .content(CREATE_ENGINE_JSON))
            .andExpect(status().isCreated());

        // 404 DRAFT_NOT_FOUND antes de criar rascunho
        mockMvc.perform(post("/api/v1/engines/elegibilidade-sandbox/simulate")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "target": "DRAFT",
                      "input": { "idade": 21, "rendaMensal": 3000.50 }
                    }
                    """))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("DRAFT_NOT_FOUND"));

        // Salva rascunho v0 com comparação BigDecimal (3000.5) e fallback
        mockMvc.perform(put("/api/v1/engines/elegibilidade-sandbox/draft")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "ruleType": "DECISION_TABLE",
                      "hitPolicy": "PRIORITY",
                      "rules": [
                        {
                          "id": "regra-vip",
                          "priority": 100,
                          "description": "VIP exato",
                          "enabled": true,
                          "conditions": [
                            { "field": "idade", "operator": "GREATER_OR_EQUAL", "value": 21 },
                            { "field": "rendaMensal", "operator": "EQUALS", "value": 3000.5 }
                          ],
                          "outputs": { "aprovado": true, "limiteSugerido": 15000.00, "motivo": "VIP" }
                        },
                        {
                          "id": "regra-padrao",
                          "priority": 1,
                          "description": "Fallback",
                          "enabled": true,
                          "conditions": [],
                          "outputs": { "aprovado": false, "limiteSugerido": 0, "motivo": "FALLBACK" }
                        }
                      ],
                      "defaultOutput": { "aprovado": false, "limiteSugerido": 0, "motivo": "SEM_REGRA" },
                      "version": null
                    }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.version").value(0));

        // Simulação matching com 3000.50 (BigDecimal compareTo) e campo extra ignorado (CT-02 / CT-07)
        mockMvc.perform(post("/api/v1/engines/elegibilidade-sandbox/simulate")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "target": "DRAFT",
                      "input": { "idade": 21, "rendaMensal": 3000.50, "campoExtra": "ignorar" }
                    }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.matched").value(true))
            .andExpect(jsonPath("$.fallbackApplied").value(false))
            .andExpect(jsonPath("$.appliedRuleId").value("regra-vip"))
            .andExpect(jsonPath("$.output.motivo").value("VIP"))
            .andExpect(jsonPath("$.evaluationTimeMs").isNumber());

        // Simulação caindo no fallback
        mockMvc.perform(post("/api/v1/engines/elegibilidade-sandbox/simulate")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "target": "DRAFT",
                      "input": { "idade": 19, "rendaMensal": 1500 }
                    }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.matched").value(true))
            .andExpect(jsonPath("$.fallbackApplied").value(true))
            .andExpect(jsonPath("$.appliedRuleId").value("regra-padrao"))
            .andExpect(jsonPath("$.output.motivo").value("FALLBACK"));

        // CT-06: versão do rascunho permanece intacta em 0 após simulações
        mockMvc.perform(get("/api/v1/engines/elegibilidade-sandbox/draft"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.version").value(0));
        assertThat(draftRepository.count()).isEqualTo(1L);
    }

    @Test
    @DisplayName("CT-05 / CT-07 / CT-08: deve retornar defaultOutput sem fallback, validar tipos de entrada e SNAPSHOT_NOT_FOUND")
    void shouldValidateEvaluationInputAndHandleNoMatchAndMissingSnapshot() throws Exception {
        mockMvc.perform(post("/api/v1/engines")
                .contentType(MediaType.APPLICATION_JSON)
                .content(CREATE_ENGINE_JSON))
            .andExpect(status().isCreated());

        // Tabela com apenas regra não satisfeita e defaultOutput (RN-009)
        mockMvc.perform(put("/api/v1/engines/elegibilidade-sandbox/draft")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "ruleType": "DECISION_TABLE",
                      "hitPolicy": "FIRST",
                      "rules": [
                        {
                          "id": "regra-opcional",
                          "priority": 10,
                          "enabled": true,
                          "conditions": [
                            { "field": "clienteVip", "operator": "NOT_EQUALS", "value": true }
                          ],
                          "outputs": { "aprovado": true, "motivo": "NAO_VIP" }
                        }
                      ],
                      "defaultOutput": { "aprovado": false, "limiteSugerido": 0, "motivo": "SEM_REGRA_APLICAVEL" },
                      "version": null
                    }
                    """))
            .andExpect(status().isOk());

        // Omitindo campo opcional clienteVip -> condição NOT_EQUALS avalia false -> RN-009 defaultOutput
        mockMvc.perform(post("/api/v1/engines/elegibilidade-sandbox/simulate")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "target": "DRAFT",
                      "input": { "idade": 30, "rendaMensal": 5000 }
                    }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.matched").value(false))
            .andExpect(jsonPath("$.fallbackApplied").value(false))
            .andExpect(jsonPath("$.output.motivo").value("SEM_REGRA_APLICAVEL"));

        // Payload inválido: string para NUMBER -> 422 INVALID_EVALUATION_INPUT
        mockMvc.perform(post("/api/v1/engines/elegibilidade-sandbox/simulate")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "target": "DRAFT",
                      "input": { "idade": "28", "rendaMensal": 5000 }
                    }
                    """))
            .andExpect(status().is(422))
            .andExpect(jsonPath("$.code").value("INVALID_EVALUATION_INPUT"))
            .andExpect(jsonPath("$.errors[0].field").value("idade"));

        // target = PUBLISHED ainda sem versão publicada -> 404 SNAPSHOT_NOT_FOUND
        mockMvc.perform(post("/api/v1/engines/elegibilidade-sandbox/simulate")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "target": "PUBLISHED",
                      "input": { "idade": 30, "rendaMensal": 5000 }
                    }
                    """))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("SNAPSHOT_NOT_FOUND"));
    }
}
