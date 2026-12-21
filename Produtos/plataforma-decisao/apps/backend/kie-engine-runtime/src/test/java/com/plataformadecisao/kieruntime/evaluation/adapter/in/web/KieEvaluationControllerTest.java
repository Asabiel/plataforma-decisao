package com.plataformadecisao.kieruntime.evaluation.adapter.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.kieruntime.evaluation.KieRuntimeTestFixtures;
import com.plataformadecisao.kieruntime.evaluation.domain.exception.KieEngineNotReadyException;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieDecisionOutcome;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieEvaluationOutcome;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieRuntimeIdentity;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieRuntimeState;
import com.plataformadecisao.kieruntime.evaluation.domain.port.in.EvaluateKieDmnUseCase;
import com.plataformadecisao.kieruntime.evaluation.domain.port.in.GetKieRuntimeInfoUseCase;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = KieEvaluationController.class)
@Import({KieEvaluationWebMapper.class, KieRuntimeGlobalExceptionHandler.class, CorrelationIdFilter.class, PayloadSizeLimitFilter.class})
class KieEvaluationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private EvaluateKieDmnUseCase evaluateUseCase;

    @MockitoBean
    private GetKieRuntimeInfoUseCase getInfoUseCase;

    @Test
    @DisplayName("CT-04: Deve retornar 200 OK na avaliação síncrona propagando X-Correlation-Id")
    void deveAvaliarComSucesso() throws Exception {
        KieEvaluationOutcome outcome = new KieEvaluationOutcome(
            new EngineKey(KieRuntimeTestFixtures.ENGINE_KEY),
            KieRuntimeIdentity.ENGINE_TYPE,
            2,
            "kie-1",
            KieRuntimeTestFixtures.MODEL_NAMESPACE,
            KieRuntimeTestFixtures.MODEL_NAME,
            false,
            0.482,
            Map.of("PontuacaoParcial", new BigDecimal("750"), "DecisaoFinal", "APROVADO"),
            List.of(new KieDecisionOutcome("_dec_final", "DecisaoFinal", "SUCCEEDED", "APROVADO", List.of())),
            List.of()
        );
        when(evaluateUseCase.evaluate(any())).thenReturn(outcome);

        mockMvc.perform(post("/api/v1/evaluate")
                .header(CorrelationIdFilter.HEADER_NAME, "corr-test-123")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"input":{"idade":30,"renda":7500},"decisionNames":["DecisaoFinal"]}
                    """))
            .andExpect(status().isOk())
            .andExpect(header().string(CorrelationIdFilter.HEADER_NAME, "corr-test-123"))
            .andExpect(jsonPath("$.engineKey").value(KieRuntimeTestFixtures.ENGINE_KEY))
            .andExpect(jsonPath("$.engineType").value("APACHE_KIE_DMN"))
            .andExpect(jsonPath("$.ruleVersion").value(2))
            .andExpect(jsonPath("$.instanceId").value("kie-1"))
            .andExpect(jsonPath("$.outputs.DecisaoFinal").value("APROVADO"))
            .andExpect(jsonPath("$.evaluationTimeMs").value(0.482));
    }

    @Test
    @DisplayName("CT-02: Deve retornar 503 ENGINE_NOT_READY quando snapshot ainda não carregou")
    void deveRetornar503QuandoNaoPronto() throws Exception {
        when(evaluateUseCase.evaluate(any())).thenThrow(new KieEngineNotReadyException(KieRuntimeTestFixtures.ENGINE_KEY));

        mockMvc.perform(post("/api/v1/evaluate")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"input":{"idade":30}}
                    """))
            .andExpect(status().isServiceUnavailable())
            .andExpect(header().string("Content-Type", MediaType.APPLICATION_PROBLEM_JSON_VALUE))
            .andExpect(jsonPath("$.code").value("ENGINE_NOT_READY"))
            .andExpect(jsonPath("$.correlationId").isNotEmpty());
    }

    @Test
    @DisplayName("CT-09: Deve retornar 400 VALIDATION_ERROR para input nulo, JSON inválido ou payload > 64 KB")
    void deveRetornar400EmErrosDeEntradaELimite() throws Exception {
        mockMvc.perform(post("/api/v1/evaluate")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
            .andExpect(jsonPath("$.errors[0].field").value("input"));

        mockMvc.perform(post("/api/v1/evaluate")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{malformed"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        String oversized = "{\"input\":{\"blob\":\"" + "x".repeat(PayloadSizeLimitFilter.MAX_PAYLOAD_BYTES + 100) + "\"}}";
        mockMvc.perform(post("/api/v1/evaluate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(oversized))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    @DisplayName("CT-02: Deve retornar 200 OK em GET /api/v1/runtime/info e 500 em exceção inesperada")
    void deveRetornarRuntimeInfoETratarErroInterno() throws Exception {
        KieRuntimeState state = new KieRuntimeState(
            new EngineKey(KieRuntimeTestFixtures.ENGINE_KEY),
            KieRuntimeIdentity.ENGINE_TYPE,
            "kie-1",
            true,
            2,
            "sha256",
            KieRuntimeTestFixtures.MODEL_NAMESPACE,
            KieRuntimeTestFixtures.MODEL_NAME,
            3,
            115.4,
            KieRuntimeTestFixtures.NOW,
            KieRuntimeTestFixtures.NOW
        );
        when(getInfoUseCase.getInfo()).thenReturn(state);

        mockMvc.perform(get("/api/v1/runtime/info"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.engineType").value("APACHE_KIE_DMN"))
            .andExpect(jsonPath("$.snapshotLoaded").value(true))
            .andExpect(jsonPath("$.activeVersion").value(2))
            .andExpect(jsonPath("$.decisionCount").value(3))
            .andExpect(jsonPath("$.compilationTimeMs").value(115.4));

        when(evaluateUseCase.evaluate(any())).thenThrow(new RuntimeException("boom"));
        mockMvc.perform(post("/api/v1/evaluate")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"input":{"idade":30}}
                    """))
            .andExpect(status().isInternalServerError())
            .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
    }
}
