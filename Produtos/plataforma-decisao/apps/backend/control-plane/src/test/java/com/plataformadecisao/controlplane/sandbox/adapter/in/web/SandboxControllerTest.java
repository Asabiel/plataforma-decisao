package com.plataformadecisao.controlplane.sandbox.adapter.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.plataformadecisao.controlplane.engine.adapter.in.web.CorrelationIdFilter;
import com.plataformadecisao.controlplane.engine.adapter.in.web.GlobalExceptionHandler;
import com.plataformadecisao.controlplane.engine.domain.exception.EngineNotFoundException;
import com.plataformadecisao.controlplane.ruleset.domain.exception.RuleDraftNotFoundException;
import com.plataformadecisao.controlplane.sandbox.domain.exception.PublishedSnapshotNotFoundException;
import com.plataformadecisao.controlplane.sandbox.domain.model.SimulationOutcome;
import com.plataformadecisao.controlplane.sandbox.domain.model.SimulationTarget;
import com.plataformadecisao.controlplane.sandbox.domain.port.in.SimulateRuleUseCase;
import com.plataformadecisao.core.engine.InvalidEngineKeyException;
import com.plataformadecisao.core.evaluation.ConditionEvaluationTrace;
import com.plataformadecisao.core.evaluation.EvaluationResult;
import com.plataformadecisao.core.evaluation.InputViolation;
import com.plataformadecisao.core.evaluation.InvalidEvaluationInputException;
import com.plataformadecisao.core.evaluation.RuleEvaluationStatus;
import com.plataformadecisao.core.evaluation.RuleEvaluationTrace;
import com.plataformadecisao.core.rule.ConditionOperator;
import java.math.BigDecimal;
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

@WebMvcTest(controllers = SandboxController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import({SandboxWebMapper.class, GlobalExceptionHandler.class, CorrelationIdFilter.class})
class SandboxControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SimulateRuleUseCase simulateRuleUseCase;

    @Test
    @DisplayName("CT-01: deve simular execução no Sandbox retornando 200 OK e rastro completo")
    void shouldSimulateAndReturn200() throws Exception {
        EvaluationResult evalResult = new EvaluationResult(
            true,
            false,
            "regra-vip",
            "Aprovação VIP",
            Map.of("aprovado", true, "limiteSugerido", new BigDecimal("15000.00")),
            List.of(new RuleEvaluationTrace(
                "regra-vip",
                0,
                100,
                "Aprovação VIP",
                RuleEvaluationStatus.MATCHED,
                false,
                List.of(new ConditionEvaluationTrace(
                    "idade",
                    ConditionOperator.GREATER_OR_EQUAL,
                    21,
                    28,
                    true
                ))
            )),
            1420L
        );

        when(simulateRuleUseCase.simulate(any())).thenReturn(
            new SimulationOutcome("elegibilidade-credito", SimulationTarget.DRAFT, null, evalResult)
        );

        mockMvc.perform(post("/api/v1/engines/elegibilidade-credito/simulate")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "target": "DRAFT",
                      "versionNumber": null,
                      "input": { "idade": 28 }
                    }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.engineKey").value("elegibilidade-credito"))
            .andExpect(jsonPath("$.target").value("DRAFT"))
            .andExpect(jsonPath("$.matched").value(true))
            .andExpect(jsonPath("$.fallbackApplied").value(false))
            .andExpect(jsonPath("$.appliedRuleId").value("regra-vip"))
            .andExpect(jsonPath("$.output.aprovado").value(true))
            .andExpect(jsonPath("$.output.limiteSugerido").value(15000.0))
            .andExpect(jsonPath("$.evaluatedRules[0].status").value("MATCHED"))
            .andExpect(jsonPath("$.evaluatedRules[0].conditionResults[0].satisfied").value(true))
            .andExpect(jsonPath("$.evaluationTimeMs").value(1.42));
    }

    @Test
    @DisplayName("CT-07 / CT-08: deve mapear ProblemDetail para erros 400, 404 e 422 no Sandbox")
    void shouldMapSandboxErrorsAsProblemDetail() throws Exception {
        // 400 input nulo
        mockMvc.perform(post("/api/v1/engines/elegibilidade-credito/simulate")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "target": "DRAFT" }
                    """))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        // 404 ENGINE_NOT_FOUND
        doThrow(new EngineNotFoundException("motor-fantasma")).when(simulateRuleUseCase).simulate(any());
        mockMvc.perform(post("/api/v1/engines/motor-fantasma/simulate")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "target": "DRAFT", "input": {} }
                    """))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("ENGINE_NOT_FOUND"));

        // 404 DRAFT_NOT_FOUND
        doThrow(new RuleDraftNotFoundException("elegibilidade-credito")).when(simulateRuleUseCase).simulate(any());
        mockMvc.perform(post("/api/v1/engines/elegibilidade-credito/simulate")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "target": "DRAFT", "input": {} }
                    """))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("DRAFT_NOT_FOUND"));

        // 404 SNAPSHOT_NOT_FOUND
        doThrow(new PublishedSnapshotNotFoundException("elegibilidade-credito", null))
            .when(simulateRuleUseCase).simulate(any());
        mockMvc.perform(post("/api/v1/engines/elegibilidade-credito/simulate")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "target": "PUBLISHED", "input": {} }
                    """))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("SNAPSHOT_NOT_FOUND"));

        // 422 INVALID_EVALUATION_INPUT
        doThrow(new InvalidEvaluationInputException(
            "Payload inválido.",
            List.of(new InputViolation("idade", "O campo obrigatório 'idade' está ausente."))
        )).when(simulateRuleUseCase).simulate(any());
        mockMvc.perform(post("/api/v1/engines/elegibilidade-credito/simulate")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "target": "DRAFT", "input": {} }
                    """))
            .andExpect(status().is(422))
            .andExpect(jsonPath("$.code").value("INVALID_EVALUATION_INPUT"))
            .andExpect(jsonPath("$.errors[0].field").value("idade"));

        // 422 RN-001
        doThrow(new InvalidEngineKeyException("chave inválida")).when(simulateRuleUseCase).simulate(any());
        mockMvc.perform(post("/api/v1/engines/Motor_Invalido/simulate")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "target": "DRAFT", "input": {} }
                    """))
            .andExpect(status().is(422))
            .andExpect(jsonPath("$.code").value("RN-001"));
    }
}
