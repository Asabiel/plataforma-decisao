package com.plataformadecisao.controlplane.kiedmn.adapter.in.web;

import static com.plataformadecisao.controlplane.kiedmn.KieEngineFixtures.KIE_ENGINE_KEY;
import static com.plataformadecisao.controlplane.kiedmn.KieEngineFixtures.NAMESPACE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.plataformadecisao.controlplane.kiedmn.domain.exception.InvalidKieEngineMetadataException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnDraftNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnPublishedSnapshotNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnSecurityViolationException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnDecisionResult;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnEvaluationResult;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnMessage;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnSimulationCommand;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnSimulationOutcome;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieSimulationTarget;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.SimulateKieDmnUseCase;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import com.plataformadecisao.controlplane.governance.config.PermissiveLocalSecurityConfig;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@WebMvcTest(KieDmnSandboxController.class)
@Import({KieDmnSandboxWebMapper.class, PermissiveLocalSecurityConfig.class})
class KieDmnSandboxControllerTest {

    private static final String URL = "/api/v1/kie-engines/credito-dmn/simulate";
    private static final String PROBLEM_JSON = "application/problem+json";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SimulateKieDmnUseCase simulateUseCase;

    private static ResultActions expectProblem(ResultActions actions, int status, String code) throws Exception {
        return actions.andExpect(status().is(status))
            .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(status))
            .andExpect(jsonPath("$.code").value(code))
            .andExpect(jsonPath("$.type").value(containsString("https://api.plataforma-decisao.local/errors/")))
            .andExpect(jsonPath("$.correlationId").value(notNullValue()))
            .andExpect(jsonPath("$.timestamp").value(notNullValue()));
    }

    @Test
    @DisplayName("CT-01 / CT-02: Deve simular rascunho DMN retornando outputs, decisões do DRD e mensagens FEEL")
    void deveRetornar200ComDecisoesDrdEMensagens() throws Exception {
        KieDmnEvaluationResult eval = new KieDmnEvaluationResult(
            NAMESPACE,
            "CreditoPF",
            List.of(
                new KieDmnDecisionResult("_d1", "PontuacaoParcial", "SUCCEEDED", new BigDecimal("750"), List.of()),
                new KieDmnDecisionResult("_d2", "Classificacao", "SUCCEEDED", "APROVADO", List.of("Regra 1 aplicada"))
            ),
            Map.of("PontuacaoParcial", new BigDecimal("750"), "Classificacao", "APROVADO"),
            List.of(new KieDmnMessage("INFO", "FEEL_EVAL", "_d2", "Avaliado com sucesso")),
            false,
            2450L
        );
        when(simulateUseCase.simulate(any())).thenReturn(
            new KieDmnSimulationOutcome(KIE_ENGINE_KEY.value(), KieSimulationTarget.DRAFT, null, eval)
        );

        mockMvc.perform(post(URL)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "target": "DRAFT",
                      "input": { "idade": 30, "renda": 7500 },
                      "decisionNames": ["PontuacaoParcial", "Classificacao"]
                    }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.engineKey").value("credito-dmn"))
            .andExpect(jsonPath("$.target").value("DRAFT"))
            .andExpect(jsonPath("$.ruleVersion").value(nullValue()))
            .andExpect(jsonPath("$.modelNamespace").value(NAMESPACE))
            .andExpect(jsonPath("$.modelName").value("CreditoPF"))
            .andExpect(jsonPath("$.hasErrors").value(false))
            .andExpect(jsonPath("$.evaluationTimeMs").value(2.45))
            .andExpect(jsonPath("$.outputs.Classificacao").value("APROVADO"))
            .andExpect(jsonPath("$.decisions", hasSize(2)))
            .andExpect(jsonPath("$.decisions[0].decisionName").value("PontuacaoParcial"))
            .andExpect(jsonPath("$.messages", hasSize(1)));

        ArgumentCaptor<KieDmnSimulationCommand> captor = ArgumentCaptor.forClass(KieDmnSimulationCommand.class);
        org.mockito.Mockito.verify(simulateUseCase).simulate(captor.capture());
        assertThat(captor.getValue().engineKey()).isEqualTo("credito-dmn");
        assertThat(captor.getValue().decisionNames()).containsExactly("PontuacaoParcial", "Classificacao");
    }

    @Test
    @DisplayName("CT-04 / CT-05 / CT-07: Deve mapear 404 (motor, rascunho, snapshot), 400 validação e anti-XXE em ProblemDetail")
    void deveMapearErrosProblemDetail() throws Exception {
        // Bean Validation input nulo -> 400 VALIDATION_ERROR
        expectProblem(
            mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content("{\"target\":\"DRAFT\"}")),
            400,
            "VALIDATION_ERROR"
        );

        doThrow(new KieEngineNotFoundException("ausente")).when(simulateUseCase).simulate(any());
        expectProblem(
            mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content("{\"input\":{}}")),
            404,
            "KIE_ENGINE_NOT_FOUND"
        );

        doThrow(new KieDmnDraftNotFoundException("credito-dmn")).when(simulateUseCase).simulate(any());
        expectProblem(
            mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content("{\"input\":{}}")),
            404,
            "KIE_DRAFT_NOT_FOUND"
        );

        doThrow(new KieDmnPublishedSnapshotNotFoundException("credito-dmn", null)).when(simulateUseCase).simulate(any());
        expectProblem(
            mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON)
                .content("{\"target\":\"PUBLISHED\",\"input\":{}}")),
            404,
            "KIE_SNAPSHOT_NOT_FOUND"
        );

        doThrow(new InvalidKieEngineMetadataException("versionNumber", "versionNumber deve ser maior que zero."))
            .when(simulateUseCase).simulate(any());
        expectProblem(
            mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON)
                .content("{\"target\":\"PUBLISHED\",\"versionNumber\":0,\"input\":{}}")),
            400,
            "INVALID_KIE_ENGINE_METADATA"
        );

        doThrow(new KieDmnSecurityViolationException("XXE bloqueado.")).when(simulateUseCase).simulate(any());
        expectProblem(
            mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content("{\"input\":{}}")),
            400,
            "DMN_SECURITY_VIOLATION"
        );
    }
}
