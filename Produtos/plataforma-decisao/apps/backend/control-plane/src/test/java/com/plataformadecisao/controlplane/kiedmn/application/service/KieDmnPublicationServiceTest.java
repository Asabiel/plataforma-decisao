package com.plataformadecisao.controlplane.kiedmn.application.service;

import static com.plataformadecisao.controlplane.kiedmn.KieEngineFixtures.KIE_ENGINE_KEY;
import static com.plataformadecisao.controlplane.kiedmn.KieEngineFixtures.MODEL_NAME;
import static com.plataformadecisao.controlplane.kiedmn.KieEngineFixtures.NAMESPACE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.plataformadecisao.controlplane.kiedmn.domain.exception.InvalidDmnModelException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.InvalidKieEngineMetadataException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnDraftConcurrencyException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnDraftNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnPublishedSnapshotNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnSecurityViolationException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieIdempotencyConflictException;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnDraft;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnModelSummary;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnSnapshot;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieIdempotencyRecord;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KiePublicationDispatch;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KiePublicationDispatchStatus;
import com.plataformadecisao.controlplane.kiedmn.domain.model.PublishKieDmnCommand;
import com.plataformadecisao.controlplane.kiedmn.domain.model.PublishKieDmnResult;
import com.plataformadecisao.controlplane.kiedmn.domain.model.PublishedKieVersionsPage;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.ListPublishedKieVersionsUseCase.ListPublishedKieVersionsQuery;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.DmnModelValidatorPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnDraftRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnSnapshotRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieEngineRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieEngineVersionSequencePort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieIdempotencyStorePort;
import com.plataformadecisao.core.publication.DmnSnapshotChecksum;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class KieDmnPublicationServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-11-22T22:30:00Z");
    private static final String SAMPLE_XML = "<definitions name=\"CreditoPF\"><decision name=\"Classificacao\"/></definitions>";
    private static final KieDmnModelSummary SUMMARY = new KieDmnModelSummary(
        NAMESPACE,
        MODEL_NAME,
        List.of("Classificacao"),
        List.of("score")
    );

    private KieEngineRepositoryPort engineRepository;
    private KieDmnDraftRepositoryPort draftRepository;
    private DmnModelValidatorPort modelValidator;
    private KieDmnSnapshotRepositoryPort snapshotRepository;
    private KieEngineVersionSequencePort versionSequencePort;
    private KieIdempotencyStorePort idempotencyStore;
    private KieDmnPublicationOutboxRelay outboxRelay;
    private AtomicInteger idCounter;
    private KieDmnPublicationService service;

    @BeforeEach
    void setUp() {
        engineRepository = mock(KieEngineRepositoryPort.class);
        draftRepository = mock(KieDmnDraftRepositoryPort.class);
        modelValidator = mock(DmnModelValidatorPort.class);
        snapshotRepository = mock(KieDmnSnapshotRepositoryPort.class);
        versionSequencePort = mock(KieEngineVersionSequencePort.class);
        idempotencyStore = mock(KieIdempotencyStorePort.class);
        outboxRelay = mock(KieDmnPublicationOutboxRelay.class);
        idCounter = new AtomicInteger(0);

        service = new KieDmnPublicationService(
            engineRepository,
            draftRepository,
            modelValidator,
            snapshotRepository,
            versionSequencePort,
            idempotencyStore,
            outboxRelay,
            Clock.fixed(FIXED_NOW, ZoneOffset.UTC),
            () -> "uuid-" + idCounter.incrementAndGet()
        );
    }

    @Test
    @DisplayName("CT-01: deve revalidar rascunho DMN, calcular SHA-256, gravar snapshot, atualizar basedOnVersion e acionar outbox")
    void devePublicarSnapshotDmnComSucesso() {
        KieDmnDraft draft = new KieDmnDraft(
            "draft-1",
            KIE_ENGINE_KEY,
            SAMPLE_XML,
            SUMMARY,
            SAMPLE_XML.getBytes(StandardCharsets.UTF_8).length,
            null,
            0L,
            "ana",
            FIXED_NOW,
            FIXED_NOW
        );
        when(idempotencyStore.findById("credito-dmn:idem-1")).thenReturn(Optional.empty());
        when(engineRepository.existsByEngineKey(KIE_ENGINE_KEY)).thenReturn(true);
        when(draftRepository.findByEngineKey(KIE_ENGINE_KEY)).thenReturn(Optional.of(draft));
        when(modelValidator.validateAndExtractSummary(SAMPLE_XML)).thenReturn(SUMMARY);
        when(versionSequencePort.allocateNextVersionAndMarkPublished(KIE_ENGINE_KEY, FIXED_NOW)).thenReturn(1);
        when(snapshotRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(outboxRelay.dispatchImmediate(any(), eq("corr-1"))).thenAnswer(inv -> {
            KieDmnSnapshot snap = inv.getArgument(0);
            return snap.withPublicationDispatch(snap.publicationDispatch().markSent(FIXED_NOW));
        });

        PublishKieDmnResult result = service.publish(
            new PublishKieDmnCommand("credito-dmn", 0L, "Notas v1", "idem-1", "ana", "corr-1")
        );

        assertThat(result.replayed()).isFalse();
        assertThat(result.snapshot().id()).isEqualTo("uuid-1");
        assertThat(result.snapshot().versionNumber()).isEqualTo(1);
        assertThat(result.snapshot().checksumSha256()).isEqualTo(DmnSnapshotChecksum.computeSha256(SAMPLE_XML));
        assertThat(result.snapshot().publicationDispatch().eventId()).isEqualTo("uuid-2");
        assertThat(result.snapshot().publicationDispatch().status()).isEqualTo(KiePublicationDispatchStatus.SENT);

        verify(versionSequencePort).updateDraftBasedOnVersion(KIE_ENGINE_KEY, 1);

        ArgumentCaptor<KieIdempotencyRecord> idempCaptor = ArgumentCaptor.forClass(KieIdempotencyRecord.class);
        verify(idempotencyStore).saveIfAbsent(idempCaptor.capture());
        assertThat(idempCaptor.getValue().id()).isEqualTo("credito-dmn:idem-1");
        assertThat(idempCaptor.getValue().snapshotId()).isEqualTo("uuid-1");
        assertThat(idempCaptor.getValue().versionNumber()).isEqualTo(1);
    }

    @Test
    @DisplayName("CT-02: deve retornar replay idempotente sem incrementar sequência ou lançar conflito para payload divergente")
    void deveTratarReplayEConflitoIdempotente() {
        String requestHash = KieDmnPublicationService.computeRequestHash("credito-dmn", 0L, "Notas v1");
        KieDmnSnapshot existing = new KieDmnSnapshot(
            "snap-1",
            KIE_ENGINE_KEY,
            1,
            SAMPLE_XML,
            SUMMARY,
            SAMPLE_XML.length(),
            DmnSnapshotChecksum.computeSha256(SAMPLE_XML),
            "Notas v1",
            KiePublicationDispatch.pending("evt-1").markSent(FIXED_NOW),
            "ana",
            FIXED_NOW
        );
        KieIdempotencyRecord record = new KieIdempotencyRecord("credito-dmn:idem-1", requestHash, "snap-1", 1, FIXED_NOW);
        when(idempotencyStore.findById("credito-dmn:idem-1")).thenReturn(Optional.of(record));
        when(snapshotRepository.findById("snap-1")).thenReturn(Optional.of(existing));

        PublishKieDmnResult replay = service.publish(
            new PublishKieDmnCommand("credito-dmn", 0L, "Notas v1", "idem-1", "ana", null)
        );
        assertThat(replay.replayed()).isTrue();
        assertThat(replay.snapshot().id()).isEqualTo("snap-1");
        verifyNoInteractions(versionSequencePort, outboxRelay);

        // Fallback via versionNumber quando snapshotId não está mais por id
        when(snapshotRepository.findById("snap-1")).thenReturn(Optional.empty());
        when(snapshotRepository.findByEngineKeyAndVersion(KIE_ENGINE_KEY, 1)).thenReturn(Optional.of(existing));
        PublishKieDmnResult replayByVersion = service.publish(
            new PublishKieDmnCommand("credito-dmn", 0L, "Notas v1", "idem-1", "ana", null)
        );
        assertThat(replayByVersion.replayed()).isTrue();

        // Conflito quando releaseNotes ou expectedDraftVersion diverge
        assertThatThrownBy(() -> service.publish(
            new PublishKieDmnCommand("credito-dmn", 0L, "Notas diferentes", "idem-1", "ana", null)
        )).isInstanceOf(KieIdempotencyConflictException.class);
        assertThatThrownBy(() -> service.publish(
            new PublishKieDmnCommand("credito-dmn", 0L, null, "idem-1", "ana", null)
        )).isInstanceOf(KieIdempotencyConflictException.class);
    }

    @Test
    @DisplayName("CT-03: deve bloquear motor ausente, sem draft, lock otimista e falha XXE/modelo antes de alocar sequência")
    void deveBloquearPreValidacoesSemIncrementarSequencia() {
        when(engineRepository.existsByEngineKey(KIE_ENGINE_KEY)).thenReturn(false);
        assertThatThrownBy(() -> service.publish(new PublishKieDmnCommand("credito-dmn", 0L, null, null, null, null)))
            .isInstanceOf(KieEngineNotFoundException.class);

        when(engineRepository.existsByEngineKey(KIE_ENGINE_KEY)).thenReturn(true);
        when(draftRepository.findByEngineKey(KIE_ENGINE_KEY)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.publish(new PublishKieDmnCommand("credito-dmn", 0L, null, null, null, null)))
            .isInstanceOf(KieDmnDraftNotFoundException.class);

        KieDmnDraft draftV1 = new KieDmnDraft(
            "draft-1",
            KIE_ENGINE_KEY,
            SAMPLE_XML,
            SUMMARY,
            SAMPLE_XML.length(),
            null,
            1L,
            "ana",
            FIXED_NOW,
            FIXED_NOW
        );
        when(draftRepository.findByEngineKey(KIE_ENGINE_KEY)).thenReturn(Optional.of(draftV1));

        assertThatThrownBy(() -> service.publish(new PublishKieDmnCommand("credito-dmn", 0L, null, null, null, null)))
            .isInstanceOf(KieDmnDraftConcurrencyException.class);

        doThrow(new KieDmnSecurityViolationException("XXE detectado"))
            .when(modelValidator).validateAndExtractSummary(SAMPLE_XML);
        assertThatThrownBy(() -> service.publish(new PublishKieDmnCommand("credito-dmn", 1L, null, null, null, null)))
            .isInstanceOf(KieDmnSecurityViolationException.class);

        doThrow(new InvalidDmnModelException("DMN inválido", List.of("sem decisão")))
            .when(modelValidator).validateAndExtractSummary(SAMPLE_XML);
        assertThatThrownBy(() -> service.publish(new PublishKieDmnCommand("credito-dmn", 1L, null, null, null, null)))
            .isInstanceOf(InvalidDmnModelException.class);

        verify(versionSequencePort, never()).allocateNextVersionAndMarkPublished(any(), any());
        verifyNoInteractions(snapshotRepository);
    }

    @Test
    @DisplayName("CT-04: deve listar páginas e consultar latest e versão específica com validação de limites")
    void deveConsultarHistoricoELatestEVersaoEspecifica() {
        KieDmnSnapshot snap = new KieDmnSnapshot(
            "snap-1",
            KIE_ENGINE_KEY,
            1,
            SAMPLE_XML,
            SUMMARY,
            SAMPLE_XML.length(),
            DmnSnapshotChecksum.computeSha256(SAMPLE_XML),
            null,
            KiePublicationDispatch.pending("evt-1"),
            null,
            FIXED_NOW
        );
        PublishedKieVersionsPage page = new PublishedKieVersionsPage(List.of(snap.toSummary()), 0, 20, 1, 1);

        when(engineRepository.existsByEngineKey(KIE_ENGINE_KEY)).thenReturn(true);
        when(snapshotRepository.findPageByEngineKeyOrderByVersionDesc(KIE_ENGINE_KEY, 0, 20)).thenReturn(page);
        when(snapshotRepository.findLatestByEngineKey(KIE_ENGINE_KEY)).thenReturn(Optional.of(snap));
        when(snapshotRepository.findByEngineKeyAndVersion(KIE_ENGINE_KEY, 1)).thenReturn(Optional.of(snap));
        when(snapshotRepository.findByEngineKeyAndVersion(KIE_ENGINE_KEY, 9)).thenReturn(Optional.empty());

        assertThat(service.list(new ListPublishedKieVersionsQuery("credito-dmn", 0, 20)).items()).hasSize(1);
        assertThat(service.getLatestByEngineKey("credito-dmn")).isEqualTo(snap);
        assertThat(service.getByEngineKeyAndVersion("credito-dmn", 1)).isEqualTo(snap);

        assertThatThrownBy(() -> service.getByEngineKeyAndVersion("credito-dmn", 0))
            .isInstanceOf(InvalidKieEngineMetadataException.class);
        assertThatThrownBy(() -> service.getByEngineKeyAndVersion("credito-dmn", 9))
            .isInstanceOf(KieDmnPublishedSnapshotNotFoundException.class);

        when(snapshotRepository.findLatestByEngineKey(KIE_ENGINE_KEY)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getLatestByEngineKey("credito-dmn"))
            .isInstanceOf(KieDmnPublishedSnapshotNotFoundException.class);
    }
}
