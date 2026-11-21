package com.plataformadecisao.runtime.evaluation.adapter.in.web;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.evaluation.InputViolation;
import com.plataformadecisao.core.evaluation.InvalidEvaluationInputException;
import com.plataformadecisao.runtime.evaluation.RuntimeTestFixtures;
import com.plataformadecisao.runtime.evaluation.domain.exception.EngineSnapshotNotLoadedException;
import com.plataformadecisao.runtime.evaluation.domain.model.RuntimeEvaluationOutcome;
import com.plataformadecisao.runtime.evaluation.domain.model.RuntimeState;
import com.plataformadecisao.runtime.evaluation.domain.port.in.EvaluateDecisionUseCase;
import com.plataformadecisao.runtime.evaluation.domain.port.in.GetRuntimeStateUseCase;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(EvaluationController.class)
@Import({EvaluationWebMapper.class, RuntimeExceptionHandler.class, CorrelationIdFilter.class})
class EvaluationControllerTest {

    private static final String PROBLEM_JSON = "application/problem+json";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private EvaluateDecisionUseCase evaluateDecisionUseCase;

    @MockitoBean
    private GetRuntimeStateUseCase getRuntimeStateUseCase;

    @Test
    void shouldEvaluateDecisionAndPropagateCorrelationId() throws Exception {
        when(evaluateDecisionUseCase.evaluate(anyMap())).thenReturn(new RuntimeEvaluationOutcome(
            new EngineKey("elegibilidade-credito"),
            3,
            true,
            false,
            "regra-vip",
            Map.of("aprovado", true, "limiteAprovado", new BigDecimal("15000.00")),
            0.312,
            "credito-1"
        ));

        mockMvc.perform(post("/api/v1/evaluate")
                .header(CorrelationIdFilter.HEADER_NAME, "trace-e2e-123")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "input": {
                        "score": 760,
                        "rendaMensal": 5200.50
                      }
                    }
                    """))
            .andExpect(status().isOk())
            .andExpect(header().string(CorrelationIdFilter.HEADER_NAME, "trace-e2e-123"))
            .andExpect(jsonPath("$.engineKey").value("elegibilidade-credito"))
            .andExpect(jsonPath("$.ruleVersion").value(3))
            .andExpect(jsonPath("$.matched").value(true))
            .andExpect(jsonPath("$.fallbackApplied").value(false))
            .andExpect(jsonPath("$.appliedRuleId").value("regra-vip"))
            .andExpect(jsonPath("$.output.aprovado").value(true))
            .andExpect(jsonPath("$.output.limiteAprovado").value(15000.00))
            .andExpect(jsonPath("$.evaluationTimeMs").value(0.312))
            .andExpect(jsonPath("$.instanceId").value("credito-1"));

        verify(evaluateDecisionUseCase).evaluate(anyMap());
    }

    @Test
    void shouldReturn503ProblemDetailWhenSnapshotIsNotLoadedAndGenerateCorrelationId() throws Exception {
        when(evaluateDecisionUseCase.evaluate(anyMap()))
            .thenThrow(new EngineSnapshotNotLoadedException("elegibilidade-credito"));

        mockMvc.perform(post("/api/v1/evaluate")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"input\":{\"score\":700}}"))
            .andExpect(status().isServiceUnavailable())
            .andExpect(header().string(CorrelationIdFilter.HEADER_NAME, notNullValue()))
            .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
            .andExpect(jsonPath("$.code").value("ENGINE_NOT_READY"))
            .andExpect(jsonPath("$.type").value(RuntimeExceptionHandler.ERROR_TYPE_BASE + "engine-not-ready"))
            .andExpect(jsonPath("$.correlationId", notNullValue()))
            .andExpect(jsonPath("$.timestamp", notNullValue()));
    }

    @Test
    void shouldReturn422ProblemDetailWhenEvaluationInputViolatesContract() throws Exception {
        when(evaluateDecisionUseCase.evaluate(anyMap()))
            .thenThrow(new InvalidEvaluationInputException(
                "Campos obrigatórios ausentes.",
                List.of(new InputViolation("score", "Campo obrigatório 'score' não informado."))
            ));

        mockMvc.perform(post("/api/v1/evaluate")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"input\":{}}"))
            .andExpect(status().isUnprocessableContent())
            .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
            .andExpect(jsonPath("$.code").value("INVALID_EVALUATION_INPUT"))
            .andExpect(jsonPath("$.errors", hasSize(1)))
            .andExpect(jsonPath("$.errors[0].field").value("score"));
    }

    @Test
    void shouldReturn400ValidationErrorForMissingInputMalformedJsonOrOversizedPayload() throws Exception {
        mockMvc.perform(post("/api/v1/evaluate")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
            .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
            .andExpect(jsonPath("$.errors", hasSize(1)))
            .andExpect(jsonPath("$.errors[0].field").value("input"));

        mockMvc.perform(post("/api/v1/evaluate")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{malformed-json"))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
            .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        String oversizedBody = "{\"input\":{\"blob\":\"" + "a".repeat(66_000) + "\"}}";
        mockMvc.perform(post("/api/v1/evaluate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(oversizedBody))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
            .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        verifyNoInteractions(evaluateDecisionUseCase);
    }

    @Test
    void shouldReturnRuntimeInfoForLoadedAndUnloadedStates() throws Exception {
        when(getRuntimeStateUseCase.getState()).thenReturn(new RuntimeState(
            new EngineKey("elegibilidade-credito"),
            "credito-1",
            true,
            3,
            "sha256-hex",
            RuntimeTestFixtures.FIXED_LOADED_AT,
            RuntimeTestFixtures.FIXED_STARTED_AT
        ));

        mockMvc.perform(get("/api/v1/runtime/info"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.engineKey").value("elegibilidade-credito"))
            .andExpect(jsonPath("$.instanceId").value("credito-1"))
            .andExpect(jsonPath("$.snapshotLoaded").value(true))
            .andExpect(jsonPath("$.activeVersion").value(3))
            .andExpect(jsonPath("$.checksumSha256").value("sha256-hex"))
            .andExpect(jsonPath("$.loadedAt").value(RuntimeTestFixtures.FIXED_LOADED_AT.toString()))
            .andExpect(jsonPath("$.startedAt").value(RuntimeTestFixtures.FIXED_STARTED_AT.toString()));
    }
}
