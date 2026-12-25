package com.plataformadecisao.controlplane.ruleset.adapter.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.plataformadecisao.controlplane.engine.adapter.in.web.CorrelationIdFilter;
import com.plataformadecisao.controlplane.engine.adapter.in.web.GlobalExceptionHandler;
import com.plataformadecisao.controlplane.ruleset.domain.exception.RuleDraftConcurrencyException;
import com.plataformadecisao.controlplane.ruleset.domain.exception.RuleDraftNotFoundException;
import com.plataformadecisao.controlplane.ruleset.domain.model.RuleDraft;
import com.plataformadecisao.controlplane.ruleset.domain.port.in.GetRuleDraftUseCase;
import com.plataformadecisao.controlplane.ruleset.domain.port.in.SaveRuleDraftUseCase;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.rule.ConditionOperator;
import com.plataformadecisao.core.rule.DecisionRule;
import com.plataformadecisao.core.rule.DecisionTableDefinition;
import com.plataformadecisao.core.rule.HitPolicy;
import com.plataformadecisao.core.rule.InvalidRuleDefinitionException;
import com.plataformadecisao.core.rule.RuleCondition;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = RuleDraftController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import({RuleDraftWebMapper.class, GlobalExceptionHandler.class, CorrelationIdFilter.class})
class RuleDraftControllerTest {

    private static final Instant NOW = Instant.parse("2026-11-20T19:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private GetRuleDraftUseCase getRuleDraftUseCase;

    @MockitoBean
    private SaveRuleDraftUseCase saveRuleDraftUseCase;

    private static RuleDraft sampleDraft() {
        DecisionTableDefinition table = new DecisionTableDefinition(
            HitPolicy.PRIORITY,
            List.of(new DecisionRule(
                "regra-vip",
                0,
                100,
                "Aprovação VIP",
                true,
                List.of(new RuleCondition("idade", ConditionOperator.GREATER_OR_EQUAL, BigDecimal.valueOf(21))),
                Map.of("aprovado", true)
            )),
            Map.of("aprovado", false)
        );
        return new RuleDraft(
            "draft-1",
            new EngineKey("elegibilidade-credito"),
            table,
            null,
            0L,
            "analista.credito",
            NOW,
            NOW
        );
    }

    @Test
    @DisplayName("CT-01 / CT-02: deve consultar e salvar rascunho de Tabela de Decisão retornando 200 OK")
    void shouldGetAndSaveRuleDraft() throws Exception {
        RuleDraft draft = sampleDraft();
        when(getRuleDraftUseCase.getByEngineKey("elegibilidade-credito")).thenReturn(draft);
        when(saveRuleDraftUseCase.save(any())).thenReturn(draft);

        mockMvc.perform(get("/api/v1/engines/elegibilidade-credito/draft"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.engineKey").value("elegibilidade-credito"))
            .andExpect(jsonPath("$.ruleType").value("DECISION_TABLE"))
            .andExpect(jsonPath("$.hitPolicy").value("PRIORITY"))
            .andExpect(jsonPath("$.rules[0].id").value("regra-vip"))
            .andExpect(jsonPath("$.version").value(0));

        String body = """
            {
              "ruleType": "DECISION_TABLE",
              "hitPolicy": "PRIORITY",
              "rules": [
                {
                  "id": "regra-vip",
                  "priority": 100,
                  "description": "Aprovação VIP",
                  "enabled": true,
                  "conditions": [
                    { "field": "idade", "operator": "GREATER_OR_EQUAL", "value": 21 }
                  ],
                  "outputs": { "aprovado": true }
                }
              ],
              "defaultOutput": { "aprovado": false },
              "version": null
            }
            """;

        mockMvc.perform(put("/api/v1/engines/elegibilidade-credito/draft")
                .header("X-Actor-Id", "analista.credito")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.updatedBy").value("analista.credito"))
            .andExpect(jsonPath("$.version").value(0));
    }

    @Test
    @DisplayName("CT-03 / CT-04 / CT-09 / CT-10: deve traduzir DRAFT_NOT_FOUND (404), OPTIMISTIC_LOCK_CONFLICT (409) e violações de regra (422)")
    void shouldTranslateDomainExceptionsToProblemDetail() throws Exception {
        when(getRuleDraftUseCase.getByEngineKey("elegibilidade-credito"))
            .thenThrow(new RuleDraftNotFoundException("elegibilidade-credito"));

        mockMvc.perform(get("/api/v1/engines/elegibilidade-credito/draft"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("DRAFT_NOT_FOUND"));

        String validBody = """
            {
              "ruleType": "DECISION_TABLE",
              "hitPolicy": "FIRST",
              "rules": [
                {
                  "id": "r1",
                  "priority": 0,
                  "conditions": [],
                  "outputs": { "aprovado": true }
                }
              ],
              "version": 0
            }
            """;

        doThrow(new RuleDraftConcurrencyException("elegibilidade-credito"))
            .when(saveRuleDraftUseCase).save(any());

        mockMvc.perform(put("/api/v1/engines/elegibilidade-credito/draft")
                .contentType(MediaType.APPLICATION_JSON)
                .content(validBody))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("OPTIMISTIC_LOCK_CONFLICT"));

        doThrow(InvalidRuleDefinitionException.unknownContractField(
            "rules.conditions.field",
            "Campo inexistente (RN-003)."
        )).when(saveRuleDraftUseCase).save(any());

        mockMvc.perform(put("/api/v1/engines/elegibilidade-credito/draft")
                .contentType(MediaType.APPLICATION_JSON)
                .content(validBody))
            .andExpect(status().isUnprocessableContent())
            .andExpect(jsonPath("$.code").value("RN-003"))
            .andExpect(jsonPath("$.errors[0].field").value("rules.conditions.field"));

        // ruleType inválido no mapper
        String unsupportedRuleTypeBody = """
            {
              "ruleType": "CEL_SCRIPT",
              "hitPolicy": "FIRST",
              "rules": []
            }
            """;

        mockMvc.perform(put("/api/v1/engines/elegibilidade-credito/draft")
                .contentType(MediaType.APPLICATION_JSON)
                .content(unsupportedRuleTypeBody))
            .andExpect(status().isUnprocessableContent())
            .andExpect(jsonPath("$.code").value("INVALID_RULE_DEFINITION"))
            .andExpect(jsonPath("$.errors[0].field").value("ruleType"));
    }
}
