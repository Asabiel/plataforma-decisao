package com.plataformadecisao.controlplane.kiedmn.adapter.in.web;

import static com.plataformadecisao.controlplane.kiedmn.KieEngineFixtures.KIE_ENGINE_KEY;
import static com.plataformadecisao.controlplane.kiedmn.KieEngineFixtures.NAMESPACE;
import static com.plataformadecisao.controlplane.kiedmn.KieEngineFixtures.NOW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.plataformadecisao.controlplane.kiedmn.domain.exception.InvalidDmnModelException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnDraftConcurrencyException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnDraftNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnPayloadTooLargeException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnSecurityViolationException;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnDraft;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnModelSummary;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.GetKieDmnDraftUseCase;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.SaveKieDmnDraftUseCase;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.SaveKieDmnDraftUseCase.SaveKieDmnDraftCommand;
import java.util.List;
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

@WebMvcTest(KieDmnDraftController.class)
@Import({KieDmnDraftWebMapper.class, PermissiveLocalSecurityConfig.class})
class KieDmnDraftControllerTest {

    private static final String URL = "/api/v1/kie-engines/credito-dmn/draft";
    private static final String PROBLEM_JSON = "application/problem+json";

    private static final KieDmnDraft SAMPLE_DRAFT = new KieDmnDraft(
        "draft-1",
        KIE_ENGINE_KEY,
        "<definitions/>",
        new KieDmnModelSummary(NAMESPACE, "CreditoPF", List.of("Classificacao"), List.of("score")),
        14,
        null,
        0L,
        "portal-analyst",
        NOW,
        NOW
    );

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private GetKieDmnDraftUseCase getUseCase;

    @MockitoBean
    private SaveKieDmnDraftUseCase saveUseCase;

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
    @DisplayName("CT-01: GET retorna rascunho DMN (200) ou 404 KIE_DRAFT_NOT_FOUND")
    void deveConsultarRascunhoOuRetornar404() throws Exception {
        when(getUseCase.getByEngineKey(KIE_ENGINE_KEY)).thenReturn(SAMPLE_DRAFT);

        mockMvc.perform(get(URL))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.engineKey").value("credito-dmn"))
            .andExpect(jsonPath("$.dmnXml").value("<definitions/>"))
            .andExpect(jsonPath("$.modelSummary.decisionNames", hasSize(1)))
            .andExpect(jsonPath("$.modelSummary.decisionNames[0]").value("Classificacao"))
            .andExpect(jsonPath("$.version").value(0));

        when(getUseCase.getByEngineKey(KIE_ENGINE_KEY)).thenThrow(new KieDmnDraftNotFoundException("credito-dmn"));
        expectProblem(mockMvc.perform(get(URL)), 404, "KIE_DRAFT_NOT_FOUND");
    }

    @Test
    @DisplayName("CT-02 / CT-06: PUT salva rascunho DMN com X-Actor-Id padrão ou explícito")
    void deveSalvarRascunho() throws Exception {
        when(saveUseCase.save(any())).thenReturn(SAMPLE_DRAFT);

        String body = """
            {
              "dmnXml": "<definitions/>",
              "version": null
            }
            """;

        mockMvc.perform(put(URL).contentType(MediaType.APPLICATION_JSON).header("X-Actor-Id", "  ana.regra  ").content(body))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.engineKey").value("credito-dmn"))
            .andExpect(jsonPath("$.xmlSizeBytes").value(14));

        ArgumentCaptor<SaveKieDmnDraftCommand> captor = ArgumentCaptor.forClass(SaveKieDmnDraftCommand.class);
        verify(saveUseCase).save(captor.capture());
        assertThat(captor.getValue().updatedBy()).isEqualTo("ana.regra");
        assertThat(captor.getValue().expectedVersion()).isNull();

        mockMvc.perform(put(URL).contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isOk());
    }

    @Test
    @DisplayName("CT-03 / CT-04 / CT-05 / CT-06: PUT mapeia segurança XXE, tamanho, modelo inválido e 409")
    void deveMapearErrosDeSegurancaValidacaoEConcorrencia() throws Exception {
        String body = """
            {
              "dmnXml": "<definitions/>",
              "version": 0
            }
            """;

        doThrow(new KieDmnPayloadTooLargeException(600_000, 524_288)).when(saveUseCase).save(any());
        expectProblem(mockMvc.perform(put(URL).contentType(MediaType.APPLICATION_JSON).content(body)), 400, "DMN_PAYLOAD_TOO_LARGE");

        doThrow(new KieDmnSecurityViolationException("XXE detectado")).when(saveUseCase).save(any());
        expectProblem(mockMvc.perform(put(URL).contentType(MediaType.APPLICATION_JSON).content(body)), 400, "DMN_SECURITY_VIOLATION");

        doThrow(new InvalidDmnModelException("Modelo inválido", List.of("Sem decisões"))).when(saveUseCase).save(any());
        expectProblem(mockMvc.perform(put(URL).contentType(MediaType.APPLICATION_JSON).content(body)), 422, "INVALID_DMN_MODEL")
            .andExpect(jsonPath("$.errors[0].message").value("Sem decisões"));

        doThrow(new KieDmnDraftConcurrencyException("credito-dmn")).when(saveUseCase).save(any());
        expectProblem(mockMvc.perform(put(URL).contentType(MediaType.APPLICATION_JSON).content(body)), 409, "KIE_DRAFT_CONCURRENCY_CONFLICT");

        expectProblem(
            mockMvc.perform(put(URL).contentType(MediaType.APPLICATION_JSON).content("{ \"dmnXml\": \"\", \"version\": -1 }")),
            400,
            "VALIDATION_ERROR"
        );
    }
}
