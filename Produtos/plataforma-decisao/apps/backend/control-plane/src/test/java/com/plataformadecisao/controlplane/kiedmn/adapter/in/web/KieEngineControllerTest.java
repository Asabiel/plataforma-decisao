package com.plataformadecisao.controlplane.kiedmn.adapter.in.web;

import static com.plataformadecisao.controlplane.kiedmn.KieEngineFixtures.KIE_ENGINE_KEY;
import static com.plataformadecisao.controlplane.kiedmn.KieEngineFixtures.NAMESPACE;
import static com.plataformadecisao.controlplane.kiedmn.KieEngineFixtures.persistedKieEngine;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.plataformadecisao.controlplane.kiedmn.domain.exception.InvalidKieEngineMetadataException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineAlreadyExistsException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineConcurrencyException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieEnginePage;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieEngineSortField;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieSortDirection;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.CreateKieEngineUseCase;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.CreateKieEngineUseCase.CreateKieEngineCommand;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.GetKieEngineUseCase;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.ListKieEnginesUseCase;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.ListKieEnginesUseCase.ListKieEnginesQuery;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.UpdateKieEngineUseCase;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.UpdateKieEngineUseCase.UpdateKieEngineCommand;
import com.plataformadecisao.core.engine.EngineKey;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import com.plataformadecisao.controlplane.governance.config.PermissiveLocalSecurityConfig;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@WebMvcTest(KieEngineController.class)
@Import({KieEngineWebMapper.class, PermissiveLocalSecurityConfig.class})
class KieEngineControllerTest {

    private static final String BASE = "/api/v1/kie-engines";
    private static final String PROBLEM_JSON = "application/problem+json";

    private static final String VALID_CREATE = """
        {
          "engineKey": "credito-dmn",
          "name": "Avaliação de Crédito DMN",
          "description": "Motor DMN para score de crédito.",
          "modelNamespace": "https://plataforma-decisao.local/dmn/credito-dmn",
          "modelName": "CreditoPF"
        }
        """;

    private static final String VALID_UPDATE = """
        {
          "name": "Crédito DMN v2",
          "description": "Atualizado",
          "modelNamespace": "https://plataforma-decisao.local/dmn/credito-v2",
          "modelName": "CreditoPJ",
          "version": 0
        }
        """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CreateKieEngineUseCase createUseCase;

    @MockitoBean
    private ListKieEnginesUseCase listUseCase;

    @MockitoBean
    private GetKieEngineUseCase getUseCase;

    @MockitoBean
    private UpdateKieEngineUseCase updateUseCase;

    private ResultActions postJson(String body) throws Exception {
        return mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions putJson(String key, String body) throws Exception {
        return mockMvc.perform(put(BASE + "/" + key).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static ResultActions expectProblem(ResultActions actions, int status, String code) throws Exception {
        return actions.andExpect(status().is(status))
            .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(status))
            .andExpect(jsonPath("$.code").value(code))
            .andExpect(jsonPath("$.type").value(containsString("https://api.plataforma-decisao.local/errors/")))
            .andExpect(jsonPath("$.correlationId").value(notNullValue()))
            .andExpect(jsonPath("$.timestamp").value(notNullValue()))
            .andExpect(jsonPath("$.errors").isArray());
    }

    @Test
    @DisplayName("CT-02: POST cria motor DMN (201) com engineType APACHE_KIE_DMN e Location")
    void deveCriarMotorDmn() throws Exception {
        when(createUseCase.create(any())).thenReturn(persistedKieEngine());

        postJson(VALID_CREATE)
            .andExpect(status().isCreated())
            .andExpect(header().string("Location", BASE + "/credito-dmn"))
            .andExpect(jsonPath("$.engineKey").value("credito-dmn"))
            .andExpect(jsonPath("$.engineType").value("APACHE_KIE_DMN"))
            .andExpect(jsonPath("$.modelNamespace").value(NAMESPACE))
            .andExpect(jsonPath("$.modelName").value("CreditoPF"))
            .andExpect(jsonPath("$.version").value(0));

        ArgumentCaptor<CreateKieEngineCommand> captor = ArgumentCaptor.forClass(CreateKieEngineCommand.class);
        verify(createUseCase).create(captor.capture());
        assertThat(captor.getValue().engineKey()).isEqualTo(KIE_ENGINE_KEY);
    }

    @Test
    @DisplayName("CT-03: POST rejeita duplicidade (409) e engineKey inválido (422)")
    void deveRejeitarDuplicidadeEChaveInvalida() throws Exception {
        when(createUseCase.create(any())).thenThrow(new KieEngineAlreadyExistsException("credito-dmn"));
        expectProblem(postJson(VALID_CREATE), 409, "KIE_ENGINE_ALREADY_EXISTS")
            .andExpect(jsonPath("$.errors[0].field").value("engineKey"));
        clearInvocations(createUseCase);

        String invalidKeyPayload = """
            {
              "engineKey": "Credito_Invalido",
              "name": "Avaliação de Crédito DMN",
              "modelNamespace": "https://plataforma-decisao.local/dmn/credito-dmn",
              "modelName": "CreditoPF"
            }
            """;
        expectProblem(postJson(invalidKeyPayload), 422, "RN-001");
        verify(createUseCase, never()).create(any(CreateKieEngineCommand.class));
    }

    @Test
    @DisplayName("CT-07: POST rejeita metadados inválidos via Bean Validation (400) e domínio (400)")
    void deveRejeitarMetadadosInvalidos() throws Exception {
        String invalidBeanPayload = """
            {
              "engineKey": "credito-dmn",
              "name": "ab",
              "modelNamespace": "",
              "modelName": ""
            }
            """;
        expectProblem(postJson(invalidBeanPayload), 400, "VALIDATION_ERROR");

        when(createUseCase.create(any())).thenThrow(
            new InvalidKieEngineMetadataException(
                "modelNamespace",
                "Namespace do modelo DMN deve utilizar esquema http, https ou urn."
            )
        );
        String invalidSchemePayload = """
            {
              "engineKey": "credito-dmn",
              "name": "Crédito DMN",
              "modelNamespace": "ftp://servidor-invalido/modelo",
              "modelName": "CreditoPF"
            }
            """;
        expectProblem(postJson(invalidSchemePayload), 400, "INVALID_KIE_ENGINE_METADATA")
            .andExpect(jsonPath("$.errors[0].field").value("modelNamespace"));
    }

    @Test
    @DisplayName("CT-05: GET lista motores DMN paginados e consulta detalhe por engineKey")
    void deveListarEDetalhar() throws Exception {
        KieEnginePage page = new KieEnginePage(List.of(persistedKieEngine()), 0, 20, 1, 1);
        when(listUseCase.list(any())).thenReturn(page);
        when(getUseCase.getByKey(KIE_ENGINE_KEY)).thenReturn(persistedKieEngine());

        mockMvc.perform(get(BASE).param("page", "0").param("size", "10").param("sort", "name,asc").param("search", "cred"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.items", hasSize(1)))
            .andExpect(jsonPath("$.items[0].engineKey").value("credito-dmn"))
            .andExpect(jsonPath("$.items[0].engineType").value("APACHE_KIE_DMN"))
            .andExpect(jsonPath("$.items[0].modelName").value("CreditoPF"))
            .andExpect(jsonPath("$.totalElements").value(1));

        ArgumentCaptor<ListKieEnginesQuery> queryCaptor = ArgumentCaptor.forClass(ListKieEnginesQuery.class);
        verify(listUseCase).list(queryCaptor.capture());
        assertThat(queryCaptor.getValue().sortField()).isEqualTo(KieEngineSortField.NAME);
        assertThat(queryCaptor.getValue().sortDirection()).isEqualTo(KieSortDirection.ASC);
        assertThat(queryCaptor.getValue().search()).isEqualTo("cred");

        mockMvc.perform(get(BASE + "/credito-dmn"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.engineKey").value("credito-dmn"))
            .andExpect(jsonPath("$.engineType").value("APACHE_KIE_DMN"));

        when(getUseCase.getByKey(new EngineKey("desconhecido-dmn")))
            .thenThrow(new KieEngineNotFoundException("desconhecido-dmn"));
        expectProblem(mockMvc.perform(get(BASE + "/desconhecido-dmn")), 404, "KIE_ENGINE_NOT_FOUND");
    }

    @ParameterizedTest
    @CsvSource({
        "createdAt, CREATED_AT, DESC",
        "'engineKey,asc', ENGINE_KEY, ASC",
        "'', CREATED_AT, DESC"
    })
    @DisplayName("Deve interpretar variações válidas do parâmetro sort")
    void deveInterpretarSortValido(String sortParam, String expectedField, String expectedDir) throws Exception {
        when(listUseCase.list(any())).thenReturn(new KieEnginePage(List.of(), 0, 20, 0, 0));

        mockMvc.perform(get(BASE).param("sort", sortParam))
            .andExpect(status().isOk());

        ArgumentCaptor<ListKieEnginesQuery> captor = ArgumentCaptor.forClass(ListKieEnginesQuery.class);
        verify(listUseCase).list(captor.capture());
        assertThat(captor.getValue().sortField().name()).isEqualTo(expectedField);
        assertThat(captor.getValue().sortDirection().name()).isEqualTo(expectedDir);
    }

    @ParameterizedTest
    @CsvSource({ "'desconhecido,asc'", "'name,invalid'", "'a,b,c'" })
    @DisplayName("Deve rejeitar parâmetro sort inválido (400)")
    void deveRejeitarSortInvalido(String invalidSort) throws Exception {
        expectProblem(mockMvc.perform(get(BASE).param("sort", invalidSort)), 400, "INVALID_KIE_ENGINE_METADATA");
    }

    @Test
    @DisplayName("CT-06: PUT atualiza metadados DMN (200) e trata conflito de concorrência (409)")
    void deveAtualizarETatarConcorrencia() throws Exception {
        when(updateUseCase.update(any())).thenReturn(persistedKieEngine("credito-dmn", 1L));

        putJson("credito-dmn", VALID_UPDATE)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.version").value(1))
            .andExpect(jsonPath("$.engineType").value("APACHE_KIE_DMN"));

        ArgumentCaptor<UpdateKieEngineCommand> captor = ArgumentCaptor.forClass(UpdateKieEngineCommand.class);
        verify(updateUseCase).update(captor.capture());
        assertThat(captor.getValue().engineKey()).isEqualTo(KIE_ENGINE_KEY);
        assertThat(captor.getValue().expectedVersion()).isEqualTo(0L);

        when(updateUseCase.update(any())).thenThrow(new KieEngineConcurrencyException("credito-dmn"));
        expectProblem(putJson("credito-dmn", VALID_UPDATE), 409, "KIE_ENGINE_CONCURRENCY_CONFLICT")
            .andExpect(jsonPath("$.errors[0].field").value("version"));
    }
}
