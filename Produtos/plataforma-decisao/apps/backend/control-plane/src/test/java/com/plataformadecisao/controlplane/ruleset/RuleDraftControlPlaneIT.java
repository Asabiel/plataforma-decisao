package com.plataformadecisao.controlplane.ruleset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.plataformadecisao.controlplane.engine.adapter.out.persistence.SpringDataEngineRepository;
import com.plataformadecisao.controlplane.ruleset.adapter.out.persistence.RuleDraftDocument;
import com.plataformadecisao.controlplane.ruleset.adapter.out.persistence.SpringDataRuleDraftRepository;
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

/**
 * Integração ponta a ponta do gerenciamento de rascunhos (DRAFT) de Tabela de Decisão com MongoDB 8 real — US-002.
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
class RuleDraftControlPlaneIT {

    @Container
    @ServiceConnection
    static MongoDBContainer mongoDBContainer = new MongoDBContainer("mongo:8");

    private static final String CREATE_ENGINE_JSON = """
        {
          "engineKey": "elegibilidade-credito",
          "name": "Elegibilidade de Crédito",
          "description": "Motor PF",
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

    @Autowired
    private MongoTemplate mongoTemplate;

    @BeforeEach
    void cleanDatabase() {
        draftRepository.deleteAll();
        engineRepository.deleteAll();
    }

    @Test
    @DisplayName("Deve criar índices obrigatórios na coleção rule_drafts")
    void shouldCreateRequiredDraftIndexes() {
        List<IndexInfo> indexes = mongoTemplate.indexOps(RuleDraftDocument.class).getIndexInfo();
        Map<String, IndexInfo> byName = indexes.stream()
            .collect(Collectors.toMap(IndexInfo::getName, idx -> idx));

        assertThat(byName).containsKeys(
            "idx_rule_drafts_tenant_engine_key_unique",
            "idx_rule_drafts_updated_at_desc"
        );
        assertThat(byName.get("idx_rule_drafts_tenant_engine_key_unique").isUnique()).isTrue();
    }

    @Test
    @DisplayName("CT-01 -> CT-02 -> CT-07 -> CT-10: deve criar, reordenar e proteger rascunho contra conflitos e alterações incompatíveis de contrato (RN-011)")
    void shouldCompleteDraftLifecycleAndEnforceContractCompatibility() throws Exception {
        // 1. Cadastra motor (US-001)
        mockMvc.perform(post("/api/v1/engines")
                .contentType(MediaType.APPLICATION_JSON)
                .content(CREATE_ENGINE_JSON))
            .andExpect(status().isCreated());

        // 2. GET sem rascunho retorna 404 DRAFT_NOT_FOUND (CT-09)
        mockMvc.perform(get("/api/v1/engines/elegibilidade-credito/draft"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("DRAFT_NOT_FOUND"));

        // 3. Cria primeiro rascunho (CT-01)
        String initialDraftJson = """
            {
              "ruleType": "DECISION_TABLE",
              "hitPolicy": "PRIORITY",
              "rules": [
                {
                  "id": "regra-vip",
                  "priority": 100,
                  "description": "Cliente VIP com renda",
                  "enabled": true,
                  "conditions": [
                    { "field": "idade", "operator": "GREATER_OR_EQUAL", "value": 21 },
                    { "field": "rendaMensal", "operator": "GREATER_THAN", "value": 3000.50 },
                    { "field": "clienteVip", "operator": "EQUALS", "value": true }
                  ],
                  "outputs": {
                    "aprovado": true,
                    "limiteSugerido": 15000.75,
                    "motivo": "APROVADO_VIP"
                  }
                },
                {
                  "id": "regra-fallback",
                  "priority": 0,
                  "description": "Fallback padrão",
                  "enabled": true,
                  "conditions": [],
                  "outputs": {
                    "aprovado": false,
                    "limiteSugerido": 0,
                    "motivo": "NAO_ELEGIVEL"
                  }
                }
              ],
              "defaultOutput": {
                "aprovado": false,
                "limiteSugerido": 0,
                "motivo": "SEM_REGRA_APLICAVEL"
              },
              "version": null
            }
            """;

        mockMvc.perform(put("/api/v1/engines/elegibilidade-credito/draft")
                .header("X-Actor-Id", "analista.credito")
                .contentType(MediaType.APPLICATION_JSON)
                .content(initialDraftJson))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.version").value(0))
            .andExpect(jsonPath("$.rules[0].order").value(0))
            .andExpect(jsonPath("$.rules[1].order").value(1))
            .andExpect(jsonPath("$.rules[0].outputs.limiteSugerido").value(15000.75));

        // 4. Reordena linhas para HitPolicy FIRST enviando version=0 (CT-02)
        String reorderedDraftJson = """
            {
              "ruleType": "DECISION_TABLE",
              "hitPolicy": "FIRST",
              "rules": [
                {
                  "id": "regra-fallback",
                  "priority": 0,
                  "description": "Fallback movido",
                  "enabled": true,
                  "conditions": [],
                  "outputs": { "aprovado": false }
                },
                {
                  "id": "regra-vip",
                  "priority": 100,
                  "description": "Cliente VIP",
                  "enabled": true,
                  "conditions": [
                    { "field": "rendaMensal", "operator": "GREATER_THAN", "value": 3000.50 }
                  ],
                  "outputs": { "aprovado": true }
                }
              ],
              "defaultOutput": { "aprovado": false },
              "version": 0
            }
            """;

        mockMvc.perform(put("/api/v1/engines/elegibilidade-credito/draft")
                .contentType(MediaType.APPLICATION_JSON)
                .content(reorderedDraftJson))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.version").value(1))
            .andExpect(jsonPath("$.hitPolicy").value("FIRST"))
            .andExpect(jsonPath("$.rules[0].id").value("regra-fallback"))
            .andExpect(jsonPath("$.rules[0].order").value(0))
            .andExpect(jsonPath("$.rules[1].id").value("regra-vip"))
            .andExpect(jsonPath("$.rules[1].order").value(1));

        // 5. Tentativa concorrente com version=0 obsoleta falha com 409 OPTIMISTIC_LOCK_CONFLICT (CT-10)
        mockMvc.perform(put("/api/v1/engines/elegibilidade-credito/draft")
                .contentType(MediaType.APPLICATION_JSON)
                .content(reorderedDraftJson))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("OPTIMISTIC_LOCK_CONFLICT"));

        // 6. Tentar remover campo 'rendaMensal' do contrato do motor com rascunho ativo bloqueia com 409 RN-011 (CT-07)
        String incompatibleContractUpdate = """
            {
              "name": "Elegibilidade de Crédito",
              "description": "Motor PF",
              "inputFields": [
                { "name": "idade", "type": "NUMBER", "required": true }
              ],
              "outputFields": [
                { "name": "aprovado", "type": "BOOLEAN" }
              ],
              "version": 0
            }
            """;

        mockMvc.perform(put("/api/v1/engines/elegibilidade-credito")
                .contentType(MediaType.APPLICATION_JSON)
                .content(incompatibleContractUpdate))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("RN-011"))
            .andExpect(jsonPath("$.errors[0].field").value("inputFields.rendaMensal"));

        // 7. Evolução compatível do contrato (mantém 'rendaMensal' e 'aprovado', adiciona 'canalOrigem') retorna 200 OK (CT-07)
        String compatibleContractUpdate = """
            {
              "name": "Elegibilidade de Crédito v2",
              "description": "Motor PF",
              "inputFields": [
                { "name": "idade", "type": "NUMBER", "required": true },
                { "name": "rendaMensal", "type": "NUMBER", "required": true },
                { "name": "canalOrigem", "type": "STRING", "required": false }
              ],
              "outputFields": [
                { "name": "aprovado", "type": "BOOLEAN" }
              ],
              "version": 0
            }
            """;

        mockMvc.perform(put("/api/v1/engines/elegibilidade-credito")
                .contentType(MediaType.APPLICATION_JSON)
                .content(compatibleContractUpdate))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.version").value(1));
    }
}
