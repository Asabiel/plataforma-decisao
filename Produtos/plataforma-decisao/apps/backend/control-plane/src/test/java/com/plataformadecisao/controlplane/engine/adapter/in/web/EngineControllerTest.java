package com.plataformadecisao.controlplane.engine.adapter.in.web;

import static com.plataformadecisao.controlplane.engine.EngineFixtures.ENGINE_KEY;
import static com.plataformadecisao.controlplane.engine.EngineFixtures.persistedEngine;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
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

import com.plataformadecisao.controlplane.engine.domain.exception.EngineAlreadyExistsException;
import com.plataformadecisao.controlplane.engine.domain.exception.EngineConcurrencyException;
import com.plataformadecisao.controlplane.engine.domain.exception.EngineNotFoundException;
import com.plataformadecisao.controlplane.engine.domain.exception.IncompatibleContractChangeException;
import com.plataformadecisao.controlplane.engine.domain.exception.IncompatibleContractChangeException.Violation;
import com.plataformadecisao.controlplane.engine.domain.model.EnginePage;
import com.plataformadecisao.controlplane.engine.domain.model.EngineSortField;
import com.plataformadecisao.controlplane.engine.domain.model.SortDirection;
import com.plataformadecisao.controlplane.engine.domain.port.in.CreateEngineUseCase;
import com.plataformadecisao.controlplane.engine.domain.port.in.CreateEngineUseCase.CreateEngineCommand;
import com.plataformadecisao.controlplane.engine.domain.port.in.GetEngineUseCase;
import com.plataformadecisao.controlplane.engine.domain.port.in.ListEnginesUseCase;
import com.plataformadecisao.controlplane.engine.domain.port.in.ListEnginesUseCase.ListEnginesQuery;
import com.plataformadecisao.controlplane.engine.domain.port.in.UpdateEngineUseCase;
import com.plataformadecisao.controlplane.engine.domain.port.in.UpdateEngineUseCase.UpdateEngineCommand;
import com.plataformadecisao.core.engine.EngineKey;
import java.util.List;
import java.util.Optional;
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

@WebMvcTest(EngineController.class)
@Import({EngineWebMapper.class, PermissiveLocalSecurityConfig.class})
class EngineControllerTest {

    private static final String BASE = "/api/v1/engines";
    private static final String PROBLEM_JSON = "application/problem+json";

    private static final String VALID_CREATE = """
        {
          "engineKey": "elegibilidade-credito",
          "name": "Elegibilidade de Crédito",
          "description": "Avalia elegibilidade de crédito PF.",
          "inputFields": [
            { "name": "idade", "type": "NUMBER", "required": true, "description": "Idade" },
            { "name": "nome", "type": "STRING", "required": false },
            { "name": "possuiConta", "type": "BOOLEAN", "required": true },
            { "name": "tags", "type": "LIST", "required": false }
          ],
          "outputFields": [ { "name": "aprovado", "type": "BOOLEAN" } ]
        }
        """;

    private static final String VALID_UPDATE = """
        {
          "name": "Elegibilidade PF",
          "description": "Nova",
          "inputFields": [ { "name": "idade", "type": "NUMBER", "required": true } ],
          "outputFields": [ { "name": "aprovado", "type": "BOOLEAN" } ],
          "version": 0
        }
        """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CreateEngineUseCase createEngineUseCase;

    @MockitoBean
    private ListEnginesUseCase listEnginesUseCase;

    @MockitoBean
    private GetEngineUseCase getEngineUseCase;

    @MockitoBean
    private UpdateEngineUseCase updateEngineUseCase;

    private ResultActions postJson(String body) throws Exception {
        return mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions putJson(String key, String body) throws Exception {
        return mockMvc.perform(put(BASE + "/" + key).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static void expectProblem(ResultActions actions, int status, String code) throws Exception {
        actions.andExpect(status().is(status))
            .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(status))
            .andExpect(jsonPath("$.code").value(code))
            .andExpect(jsonPath("$.type").value(containsString("https://api.plataforma-decisao.local/errors/")))
            .andExpect(jsonPath("$.correlationId").value(notNullValue()))
            .andExpect(jsonPath("$.timestamp").value(notNullValue()))
            .andExpect(jsonPath("$.errors").isArray());
    }

    @Test
    @DisplayName("CT-01: POST cria motor (201) com Location, sem versão publicada e correlationId gerado")
    void shouldCreateEngine() throws Exception {
        when(createEngineUseCase.create(any())).thenReturn(persistedEngine(0L, null));

        postJson(VALID_CREATE)
            .andExpect(status().isCreated())
            .andExpect(header().string("Location", BASE + "/" + ENGINE_KEY))
            .andExpect(header().exists("X-Correlation-Id"))
            .andExpect(jsonPath("$.engineKey").value(ENGINE_KEY))
            .andExpect(jsonPath("$.latestPublishedVersion").doesNotExist())
            .andExpect(jsonPath("$.version").value(0))
            .andExpect(jsonPath("$.inputFields", hasSize(4)))
            .andExpect(jsonPath("$.inputFields[0].required").value(true))
            .andExpect(jsonPath("$.createdAt").value("2026-11-20T17:15:00Z"));

        ArgumentCaptor<CreateEngineCommand> captor = ArgumentCaptor.forClass(CreateEngineCommand.class);
        verify(createEngineUseCase).create(captor.capture());
        assertThat(captor.getValue().engineKey().value()).isEqualTo(ENGINE_KEY);
        assertThat(captor.getValue().contract().inputFields()).hasSize(4);
        assertThat(captor.getValue().contract().outputFields()).hasSize(1);
    }

    @Test
    void shouldPropagateIncomingCorrelationId() throws Exception {
        when(getEngineUseCase.getByKey(any())).thenThrow(new EngineNotFoundException(ENGINE_KEY));

        mockMvc.perform(get(BASE + "/" + ENGINE_KEY).header("X-Correlation-Id", "corr-123"))
            .andExpect(header().string("X-Correlation-Id", "corr-123"))
            .andExpect(jsonPath("$.correlationId").value("corr-123"));
    }

    @Test
    @DisplayName("CT-02: GET lista paginada com contagem de campos e versão publicada")
    void shouldListEngines() throws Exception {
        when(listEnginesUseCase.list(any()))
            .thenReturn(new EnginePage(List.of(persistedEngine(0L, null), persistedEngine(4L, 2)), 0, 20, 2, 1));

        mockMvc.perform(get(BASE).param("page", "0").param("size", "20")
                .param("sort", "name,asc").param("search", "cred"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.items", hasSize(2)))
            .andExpect(jsonPath("$.items[0].inputFieldCount").value(4))
            .andExpect(jsonPath("$.items[0].outputFieldCount").value(2))
            .andExpect(jsonPath("$.items[0].latestPublishedVersion").doesNotExist())
            .andExpect(jsonPath("$.items[1].latestPublishedVersion").value(2))
            .andExpect(jsonPath("$.totalElements").value(2))
            .andExpect(jsonPath("$.totalPages").value(1));

        ArgumentCaptor<ListEnginesQuery> captor = ArgumentCaptor.forClass(ListEnginesQuery.class);
        verify(listEnginesUseCase).list(captor.capture());
        assertThat(captor.getValue().sortField()).isEqualTo(EngineSortField.NAME);
        assertThat(captor.getValue().sortDirection()).isEqualTo(SortDirection.ASC);
        assertThat(captor.getValue().search()).isEqualTo("cred");
    }

    @Test
    void shouldApplyDefaultListingParameters() throws Exception {
        when(listEnginesUseCase.list(any())).thenReturn(new EnginePage(List.of(), 0, 20, 0, 0));

        mockMvc.perform(get(BASE)).andExpect(status().isOk()).andExpect(jsonPath("$.items", hasSize(0)));

        ArgumentCaptor<ListEnginesQuery> captor = ArgumentCaptor.forClass(ListEnginesQuery.class);
        verify(listEnginesUseCase).list(captor.capture());
        assertThat(captor.getValue().page()).isZero();
        assertThat(captor.getValue().size()).isEqualTo(20);
        assertThat(captor.getValue().sortField()).isEqualTo(EngineSortField.CREATED_AT);
        assertThat(captor.getValue().sortDirection()).isEqualTo(SortDirection.DESC);
    }

    @Test
    @DisplayName("CT-03: GET por chave e PUT com versão retornam 200")
    void shouldGetAndUpdateEngine() throws Exception {
        when(getEngineUseCase.getByKey(new EngineKey(ENGINE_KEY))).thenReturn(persistedEngine(0L, null));
        when(updateEngineUseCase.update(any())).thenReturn(persistedEngine(1L, null));

        mockMvc.perform(get(BASE + "/" + ENGINE_KEY))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.engineKey").value(ENGINE_KEY));
        putJson(ENGINE_KEY, VALID_UPDATE)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.version").value(1));

        ArgumentCaptor<UpdateEngineCommand> captor = ArgumentCaptor.forClass(UpdateEngineCommand.class);
        verify(updateEngineUseCase).update(captor.capture());
        assertThat(captor.getValue().engineKey().value()).isEqualTo(ENGINE_KEY);
        assertThat(captor.getValue().expectedVersion()).isZero();
        assertThat(captor.getValue().name()).isEqualTo("Elegibilidade PF");
    }

    @Test
    @DisplayName("CT-04: engineKey fora do padrão retorna 422 RN-001")
    void shouldRejectInvalidEngineKey() throws Exception {
        expectProblem(postJson(VALID_CREATE.replace("elegibilidade-credito", "Elegibilidade_Credito")), 422, "RN-001");
        expectProblem(mockMvc.perform(get(BASE + "/Motor_Invalido")), 422, "RN-001");
        verify(createEngineUseCase, never()).create(any());
    }

    @Test
    @DisplayName("CT-06: engineKey duplicado retorna 409 RN-001")
    void shouldRejectDuplicateEngine() throws Exception {
        when(createEngineUseCase.create(any())).thenThrow(new EngineAlreadyExistsException(ENGINE_KEY));

        expectProblem(postJson(VALID_CREATE), 409, "RN-001");
    }

    @Test
    @DisplayName("CT-07: contrato vazio retorna 422 RN-002 na criação e na atualização")
    void shouldRejectEmptyContract() throws Exception {
        String noInputs = VALID_CREATE.replaceAll("(?s)\"inputFields\": \\[.*?\\],", "\"inputFields\": [],");
        String noOutputs = VALID_UPDATE.replaceAll("(?s)\"outputFields\": \\[.*?\\],", "\"outputFields\": [],");

        expectProblem(postJson(noInputs), 422, "RN-002");
        expectProblem(putJson(ENGINE_KEY, noOutputs), 422, "RN-002");
    }

    @ParameterizedTest(name = "CT-08: campo [{0}] retorna {1} {2}")
    @CsvSource({
        "Idade,422,DUPLICATE_CONTRACT_FIELD",
        "1campo,422,INVALID_CONTRACT_FIELD",
        "campo-x,422,INVALID_CONTRACT_FIELD"
    })
    void shouldRejectInvalidContractFields(String secondFieldName, int status, String code) throws Exception {
        String body = VALID_UPDATE.replace(
            "[ { \"name\": \"idade\", \"type\": \"NUMBER\", \"required\": true } ]",
            "[ { \"name\": \"idade\", \"type\": \"NUMBER\", \"required\": true },"
                + " { \"name\": \"" + secondFieldName + "\", \"type\": \"NUMBER\", \"required\": false } ]"
        );

        expectProblem(putJson(ENGINE_KEY, body), status, code);
    }

    @Test
    void shouldRejectNullFieldDefinition() throws Exception {
        String body = VALID_UPDATE.replace(
            "[ { \"name\": \"idade\", \"type\": \"NUMBER\", \"required\": true } ]", "[ null ]");

        expectProblem(putJson(ENGINE_KEY, body), 422, "INVALID_CONTRACT_FIELD");
    }

    @Test
    @DisplayName("CT-08: FieldType desconhecido e JSON malformado retornam 400 VALIDATION_ERROR")
    void shouldRejectUnreadableBodies() throws Exception {
        expectProblem(postJson(VALID_CREATE.replace("\"LIST\"", "\"DATE\"")), 400, "VALIDATION_ERROR");
        expectProblem(postJson("{ \"engineKey\": "), 400, "VALIDATION_ERROR");
    }

    @Test
    void shouldRejectMissingRequiredAttributes() throws Exception {
        String body = """
            { "engineKey": "motor-a", "name": " ", "inputFields": null, "outputFields": [] }
            """;

        expectProblem(postJson(body), 400, "VALIDATION_ERROR");
        postJson(body)
            .andExpect(jsonPath("$.errors[?(@.field == 'name')]").exists())
            .andExpect(jsonPath("$.errors[?(@.field == 'inputFields')]").exists());
        expectProblem(putJson(ENGINE_KEY, VALID_UPDATE.replace("\"version\": 0", "\"version\": -1")),
            400, "VALIDATION_ERROR");
    }

    @ParameterizedTest(name = "CT-09: page={0}, size={1}, sort={2} retorna 400")
    @CsvSource({
        "-1,20,'createdAt,desc'",
        "0,0,'createdAt,desc'",
        "0,101,'createdAt,desc'",
        "0,20,'status,asc'",
        "0,20,'name,up'",
        "0,20,'name,asc,extra'",
        "abc,20,'name'"
    })
    void shouldRejectInvalidListingParameters(String page, String size, String sort) throws Exception {
        expectProblem(mockMvc.perform(get(BASE).param("page", page).param("size", size).param("sort", sort)),
            400, "VALIDATION_ERROR");
        verify(listEnginesUseCase, never()).list(any());
    }

    @Test
    @DisplayName("CT-09: motor inexistente retorna 404 em GET e PUT")
    void shouldReturnNotFound() throws Exception {
        when(getEngineUseCase.getByKey(any())).thenThrow(new EngineNotFoundException("motor-inexistente"));
        when(updateEngineUseCase.update(any())).thenThrow(new EngineNotFoundException("motor-inexistente"));

        expectProblem(mockMvc.perform(get(BASE + "/motor-inexistente")), 404, "ENGINE_NOT_FOUND");
        expectProblem(putJson("motor-inexistente", VALID_UPDATE), 404, "ENGINE_NOT_FOUND");
    }

    @Test
    @DisplayName("CT-10: versão obsoleta retorna 409 OPTIMISTIC_LOCK_CONFLICT")
    void shouldReturnOptimisticLockConflict() throws Exception {
        when(updateEngineUseCase.update(any())).thenThrow(new EngineConcurrencyException(ENGINE_KEY));

        ResultActions result = putJson(ENGINE_KEY, VALID_UPDATE);

        expectProblem(result, 409, "OPTIMISTIC_LOCK_CONFLICT");
        result.andExpect(jsonPath("$.errors[0].field").value("version"));
    }

    @Test
    @DisplayName("CT-13: alteração incompatível com rascunho retorna 409 RN-011")
    void shouldReturnIncompatibleContractConflict() throws Exception {
        when(updateEngineUseCase.update(any())).thenThrow(new IncompatibleContractChangeException(
            ENGINE_KEY,
            List.of(new Violation("rendaMensal", "Campo em uso no rascunho ativo."))
        ));

        ResultActions result = putJson(ENGINE_KEY, VALID_UPDATE);

        expectProblem(result, 409, "RN-011");
        result.andExpect(jsonPath("$.errors[0].field").value("rendaMensal"))
            .andExpect(jsonPath("$.errors[0].message").value("Campo em uso no rascunho ativo."));
    }

    @Test
    void shouldHideInternalErrorDetails() throws Exception {
        when(getEngineUseCase.getByKey(any())).thenThrow(new IllegalStateException("segredo-interno"));

        ResultActions result = mockMvc.perform(get(BASE + "/" + ENGINE_KEY));

        expectProblem(result, 500, "INTERNAL_ERROR");
        result.andExpect(jsonPath("$.detail").value(not(containsString("segredo-interno"))));
    }

    @Test
    void sortParsingShouldDefaultWhenBlank() {
        EngineController.SortSpec spec = EngineController.parseSort("  ");
        EngineController.SortSpec keyOnly = EngineController.parseSort("engineKey");

        assertThat(spec.field()).isEqualTo(EngineSortField.CREATED_AT);
        assertThat(spec.direction()).isEqualTo(SortDirection.DESC);
        assertThat(keyOnly.field()).isEqualTo(EngineSortField.ENGINE_KEY);
        assertThat(keyOnly.direction()).isEqualTo(SortDirection.DESC);
        assertThat(Optional.ofNullable(EngineController.parseSort(null))).isPresent();
    }
}
