package com.plataformadecisao.controlplane.publication.adapter.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.plataformadecisao.controlplane.engine.adapter.in.web.CorrelationIdFilter;
import com.plataformadecisao.controlplane.engine.adapter.in.web.GlobalExceptionHandler;
import com.plataformadecisao.controlplane.engine.domain.exception.EngineNotFoundException;
import com.plataformadecisao.controlplane.engine.domain.exception.InvalidEngineMetadataException;
import com.plataformadecisao.controlplane.publication.domain.exception.EmptyRuleSetPublicationException;
import com.plataformadecisao.controlplane.publication.domain.exception.IdempotencyConflictException;
import com.plataformadecisao.controlplane.publication.domain.model.PublicationDispatch;
import com.plataformadecisao.controlplane.publication.domain.model.PublishRuleResult;
import com.plataformadecisao.controlplane.publication.domain.model.PublishedVersionsPage;
import com.plataformadecisao.controlplane.publication.domain.model.RuleSnapshot;
import com.plataformadecisao.controlplane.publication.domain.port.in.GetLatestPublishedVersionUseCase;
import com.plataformadecisao.controlplane.publication.domain.port.in.GetPublishedVersionUseCase;
import com.plataformadecisao.controlplane.publication.domain.port.in.ListPublishedVersionsUseCase;
import com.plataformadecisao.controlplane.publication.domain.port.in.PublishRuleVersionUseCase;
import com.plataformadecisao.controlplane.ruleset.domain.exception.RuleDraftConcurrencyException;
import com.plataformadecisao.controlplane.ruleset.domain.exception.RuleDraftNotFoundException;
import com.plataformadecisao.controlplane.sandbox.domain.exception.PublishedSnapshotNotFoundException;
import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.engine.FieldType;
import com.plataformadecisao.core.engine.InputFieldDefinition;
import com.plataformadecisao.core.engine.OutputFieldDefinition;
import com.plataformadecisao.core.rule.ConditionOperator;
import com.plataformadecisao.core.rule.DecisionRule;
import com.plataformadecisao.core.rule.DecisionTableDefinition;
import com.plataformadecisao.core.rule.HitPolicy;
import com.plataformadecisao.core.rule.RuleCondition;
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

@WebMvcTest(controllers = RulePublicationController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import({RulePublicationWebMapper.class, GlobalExceptionHandler.class, CorrelationIdFilter.class})
class RulePublicationControllerTest {

    private static final Instant NOW = Instant.parse("2026-11-20T19:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PublishRuleVersionUseCase publishUseCase;

    @MockitoBean
    private ListPublishedVersionsUseCase listUseCase;

    @MockitoBean
    private GetPublishedVersionUseCase getVersionUseCase;

    @MockitoBean
    private GetLatestPublishedVersionUseCase getLatestUseCase;

    private static RuleSnapshot sampleSnapshot(int version) {
        return new RuleSnapshot(
            "snap-" + version,
            new EngineKey("elegibilidade-credito"),
            version,
            new EngineContract(
                List.of(new InputFieldDefinition("score", FieldType.NUMBER, true, "Score")),
                List.of(new OutputFieldDefinition("aprovado", FieldType.BOOLEAN, "Aprovado"))
            ),
            new DecisionTableDefinition(
                HitPolicy.PRIORITY,
                List.of(new DecisionRule(
                    "regra-1",
                    0,
                    100,
                    "Aprovado",
                    true,
                    List.of(new RuleCondition("score", ConditionOperator.GREATER_OR_EQUAL, 750)),
                    Map.of("aprovado", true)
                )),
                Map.of("aprovado", false)
            ),
            "e".repeat(64),
            "Versão " + version,
            PublicationDispatch.pending("evt-" + version).markSent(NOW),
            "analista.credito",
            NOW
        );
    }

    @Test
    @DisplayName("CT-01 / CT-05: POST /publish retorna 201 com Location na criação e 200 no replay idempotente")
    void shouldReturn201OnCreateAnd200OnReplay() throws Exception {
        RuleSnapshot v1 = sampleSnapshot(1);
        when(publishUseCase.publish(any())).thenReturn(new PublishRuleResult(v1, false));

        mockMvc.perform(post("/api/v1/engines/elegibilidade-credito/publish")
                .header("Idempotency-Key", "req-uuid-1")
                .header("X-Actor-Id", "analista.credito")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "expectedDraftVersion": 0,
                      "releaseNotes": "Versão 1"
                    }
                    """))
            .andExpect(status().isCreated())
            .andExpect(header().string("Location", "/api/v1/engines/elegibilidade-credito/versions/1"))
            .andExpect(jsonPath("$.versionNumber").value(1))
            .andExpect(jsonPath("$.publicationStatus").value("SENT"))
            .andExpect(jsonPath("$.checksumSha256").value("e".repeat(64)));

        when(publishUseCase.publish(any())).thenReturn(new PublishRuleResult(v1, true));
        mockMvc.perform(post("/api/v1/engines/elegibilidade-credito/publish")
                .header("Idempotency-Key", "req-uuid-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "expectedDraftVersion": 0,
                      "releaseNotes": "Versão 1"
                    }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.versionNumber").value(1));
    }

    @Test
    @DisplayName("CT-02 / CT-04: consulta histórico, /versions/latest, /versions/1 e bloqueia PUT/PATCH/DELETE com 405")
    void shouldGetVersionsAndRejectMutationWith405() throws Exception {
        RuleSnapshot v2 = sampleSnapshot(2);
        when(listUseCase.list(any())).thenReturn(new PublishedVersionsPage(List.of(v2.toSummary()), 0, 20, 1, 1));
        when(getLatestUseCase.getLatestByEngineKey("elegibilidade-credito")).thenReturn(v2);
        when(getVersionUseCase.getByEngineKeyAndVersion("elegibilidade-credito", 2)).thenReturn(v2);

        mockMvc.perform(get("/api/v1/engines/elegibilidade-credito/versions"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.items[0].versionNumber").value(2))
            .andExpect(jsonPath("$.items[0].activeRuleCount").value(1));

        mockMvc.perform(get("/api/v1/engines/elegibilidade-credito/versions/latest"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.versionNumber").value(2));

        mockMvc.perform(get("/api/v1/engines/elegibilidade-credito/versions/2"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.versionNumber").value(2));

        mockMvc.perform(put("/api/v1/engines/elegibilidade-credito/versions/2").contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isMethodNotAllowed());
        mockMvc.perform(patch("/api/v1/engines/elegibilidade-credito/versions/2").contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isMethodNotAllowed());
        mockMvc.perform(delete("/api/v1/engines/elegibilidade-credito/versions/2"))
            .andExpect(status().isMethodNotAllowed());
    }

    @Test
    @DisplayName("CT-03 / CT-05: deve mapear ProblemDetail para 400, 404, 409 e 422")
    void shouldMapPublicationProblemDetails() throws Exception {
        mockMvc.perform(post("/api/v1/engines/elegibilidade-credito/publish")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "expectedDraftVersion": -1,
                      "releaseNotes": "ok"
                    }
                    """))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        doThrow(new EmptyRuleSetPublicationException("elegibilidade-credito"))
            .when(publishUseCase).publish(any());
        mockMvc.perform(post("/api/v1/engines/elegibilidade-credito/publish")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "expectedDraftVersion": 0 }
                    """))
            .andExpect(status().isUnprocessableContent())
            .andExpect(jsonPath("$.code").value("RN-006"));

        doThrow(new IdempotencyConflictException("elegibilidade-credito", "req-1"))
            .when(publishUseCase).publish(any());
        mockMvc.perform(post("/api/v1/engines/elegibilidade-credito/publish")
                .header("Idempotency-Key", "req-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "expectedDraftVersion": 0 }
                    """))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("IDEMPOTENCY_CONFLICT"));

        doThrow(new RuleDraftConcurrencyException("elegibilidade-credito"))
            .when(publishUseCase).publish(any());
        mockMvc.perform(post("/api/v1/engines/elegibilidade-credito/publish")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "expectedDraftVersion": 0 }
                    """))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("OPTIMISTIC_LOCK_CONFLICT"));

        doThrow(new RuleDraftNotFoundException("elegibilidade-credito"))
            .when(publishUseCase).publish(any());
        mockMvc.perform(post("/api/v1/engines/elegibilidade-credito/publish")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "expectedDraftVersion": 0 }
                    """))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("DRAFT_NOT_FOUND"));

        when(getLatestUseCase.getLatestByEngineKey("elegibilidade-credito"))
            .thenThrow(new PublishedSnapshotNotFoundException("elegibilidade-credito", null));
        mockMvc.perform(get("/api/v1/engines/elegibilidade-credito/versions/latest"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("SNAPSHOT_NOT_FOUND"));

        when(getVersionUseCase.getByEngineKeyAndVersion("elegibilidade-credito", 0))
            .thenThrow(new InvalidEngineMetadataException("versionNumber", "Inválido"));
        mockMvc.perform(get("/api/v1/engines/elegibilidade-credito/versions/0"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        when(getLatestUseCase.getLatestByEngineKey("ausente")).thenThrow(new EngineNotFoundException("ausente"));
        mockMvc.perform(get("/api/v1/engines/ausente/versions/latest"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("ENGINE_NOT_FOUND"));
    }
}
