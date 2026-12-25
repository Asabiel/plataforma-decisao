package com.plataformadecisao.controlplane.kiedmn.adapter.in.web;

import static com.plataformadecisao.controlplane.kiedmn.KieEngineFixtures.KIE_ENGINE_KEY;
import static com.plataformadecisao.controlplane.kiedmn.KieEngineFixtures.MODEL_NAME;
import static com.plataformadecisao.controlplane.kiedmn.KieEngineFixtures.NAMESPACE;
import static org.assertj.core.api.Assertions.assertThat;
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

import com.plataformadecisao.controlplane.kiedmn.domain.exception.InvalidKieEngineMetadataException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnDraftConcurrencyException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnPublishedSnapshotNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieIdempotencyConflictException;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnModelSummary;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnSnapshot;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KiePublicationDispatch;
import com.plataformadecisao.controlplane.kiedmn.domain.model.PublishKieDmnCommand;
import com.plataformadecisao.controlplane.kiedmn.domain.model.PublishKieDmnResult;
import com.plataformadecisao.controlplane.kiedmn.domain.model.PublishedKieVersionsPage;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.GetLatestPublishedKieVersionUseCase;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.GetPublishedKieVersionUseCase;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.ListPublishedKieVersionsUseCase;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.PublishKieDmnVersionUseCase;
import com.plataformadecisao.core.publication.DmnSnapshotChecksum;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(KieDmnPublicationController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(KieDmnPublicationWebMapper.class)
class KieDmnPublicationControllerTest {

    private static final Instant NOW = Instant.parse("2026-11-22T22:55:00Z");
    private static final String XML = "<definitions name=\"CreditoPF\"><decision name=\"Classificacao\"/></definitions>";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PublishKieDmnVersionUseCase publishUseCase;

    @MockitoBean
    private ListPublishedKieVersionsUseCase listUseCase;

    @MockitoBean
    private GetPublishedKieVersionUseCase getVersionUseCase;

    @MockitoBean
    private GetLatestPublishedKieVersionUseCase getLatestUseCase;

    @Test
    @DisplayName("CT-01 / CT-02: deve publicar v1 (201 Created), responder replay idempotente (200 OK) e mapear 409/400")
    void devePublicarEReplayEMapearErros() throws Exception {
        KieDmnSnapshot snapshot = sampleSnapshot(1);
        ArgumentCaptor<PublishKieDmnCommand> captor = ArgumentCaptor.forClass(PublishKieDmnCommand.class);
        when(publishUseCase.publish(captor.capture())).thenReturn(new PublishKieDmnResult(snapshot, false));

        mockMvc.perform(post("/api/v1/kie-engines/credito-dmn/publish")
                .header("Idempotency-Key", "idem-1")
                .header("X-Actor-Id", "ana.paula")
                .header("X-Correlation-Id", "corr-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "expectedDraftVersion": 0, "releaseNotes": "Notas v1" }
                    """))
            .andExpect(status().isCreated())
            .andExpect(header().string("Location", "/api/v1/kie-engines/credito-dmn/versions/1"))
            .andExpect(jsonPath("$.snapshotId").value("snap-1"))
            .andExpect(jsonPath("$.versionNumber").value(1))
            .andExpect(jsonPath("$.publicationDispatch.status").value("SENT"));

        assertThat(captor.getValue().actorId()).isEqualTo("ana.paula");
        assertThat(captor.getValue().idempotencyKey()).isEqualTo("idem-1");

        when(publishUseCase.publish(any())).thenReturn(new PublishKieDmnResult(snapshot, true));
        mockMvc.perform(post("/api/v1/kie-engines/credito-dmn/publish")
                .header("Idempotency-Key", "idem-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "expectedDraftVersion": 0, "releaseNotes": "Notas v1" }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.versionNumber").value(1));

        doThrow(new KieIdempotencyConflictException("credito-dmn", "idem-1")).when(publishUseCase).publish(any());
        mockMvc.perform(post("/api/v1/kie-engines/credito-dmn/publish")
                .header("Idempotency-Key", "idem-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "expectedDraftVersion": 0 }
                    """))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("IDEMPOTENCY_CONFLICT"));

        doThrow(new KieDmnDraftConcurrencyException("credito-dmn")).when(publishUseCase).publish(any());
        mockMvc.perform(post("/api/v1/kie-engines/credito-dmn/publish")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "expectedDraftVersion": 9 }
                    """))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("KIE_DRAFT_CONCURRENCY_CONFLICT"));

        mockMvc.perform(post("/api/v1/kie-engines/credito-dmn/publish")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    @DisplayName("CT-04: deve listar histórico, consultar latest e versão específica e bloquear mutações com 405")
    void deveConsultarVersoesEBloquearMutacoes() throws Exception {
        KieDmnSnapshot snapshot = sampleSnapshot(2);
        when(listUseCase.list(any())).thenReturn(new PublishedKieVersionsPage(List.of(snapshot.toSummary()), 0, 20, 1, 1));
        when(getLatestUseCase.getLatestByEngineKey("credito-dmn")).thenReturn(snapshot);
        when(getVersionUseCase.getByEngineKeyAndVersion("credito-dmn", 2)).thenReturn(snapshot);

        mockMvc.perform(get("/api/v1/kie-engines/credito-dmn/versions?page=0&size=20"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.items[0].versionNumber").value(2))
            .andExpect(jsonPath("$.items[0].decisionCount").value(1))
            .andExpect(jsonPath("$.items[0].dmnXml").doesNotExist());

        mockMvc.perform(get("/api/v1/kie-engines/credito-dmn/versions/latest"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.versionNumber").value(2));

        mockMvc.perform(get("/api/v1/kie-engines/credito-dmn/versions/2"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.versionNumber").value(2));

        doThrow(new KieDmnPublishedSnapshotNotFoundException("credito-dmn", 99))
            .when(getVersionUseCase).getByEngineKeyAndVersion("credito-dmn", 99);
        mockMvc.perform(get("/api/v1/kie-engines/credito-dmn/versions/99"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("KIE_SNAPSHOT_NOT_FOUND"));

        doThrow(new InvalidKieEngineMetadataException("versionNumber", "Inválida"))
            .when(getVersionUseCase).getByEngineKeyAndVersion("credito-dmn", 0);
        mockMvc.perform(get("/api/v1/kie-engines/credito-dmn/versions/0"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("INVALID_KIE_ENGINE_METADATA"));

        mockMvc.perform(put("/api/v1/kie-engines/credito-dmn/versions/2").contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isMethodNotAllowed())
            .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
        mockMvc.perform(patch("/api/v1/kie-engines/credito-dmn/versions/2").contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isMethodNotAllowed());
        mockMvc.perform(delete("/api/v1/kie-engines/credito-dmn/versions/2"))
            .andExpect(status().isMethodNotAllowed());
    }

    private static KieDmnSnapshot sampleSnapshot(int version) {
        return new KieDmnSnapshot(
            "snap-" + version,
            KIE_ENGINE_KEY,
            version,
            XML,
            new KieDmnModelSummary(NAMESPACE, MODEL_NAME, List.of("Classificacao"), List.of("score")),
            XML.length(),
            DmnSnapshotChecksum.computeSha256(XML),
            "Notas v" + version,
            KiePublicationDispatch.pending("evt-" + version).markSent(NOW),
            "ana.paula",
            NOW
        );
    }
}
