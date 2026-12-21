package com.plataformadecisao.controlplane.kiedmn.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.plataformadecisao.controlplane.kiedmn.domain.exception.InvalidKieEngineMetadataException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnPayloadTooLargeException;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.ListPublishedKieVersionsUseCase.ListPublishedKieVersionsQuery;
import com.plataformadecisao.core.engine.EngineKey;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class KiePublicationDomainModelsTest {

    private static final Instant NOW = Instant.parse("2026-11-22T22:00:00Z");
    private static final KieDmnModelSummary SUMMARY = new KieDmnModelSummary(
        "https://plataforma-decisao.local/dmn/credito",
        "CreditoDRD",
        List.of("Pontuacao", "Decisao"),
        List.of("score")
    );
    private static final String VALID_SHA = "a".repeat(64);

    @Test
    @DisplayName("Deve validar transições PENDING -> PENDING/FAILED -> SENT em KiePublicationDispatch")
    void deveValidarTransicoesDispatch() {
        KiePublicationDispatch pending = KiePublicationDispatch.pending("  evt-1 ");
        assertThat(pending.eventId()).isEqualTo("evt-1");
        assertThat(pending.status()).isEqualTo(KiePublicationDispatchStatus.PENDING);
        assertThat(pending.attempts()).isZero();
        assertThat(pending.lastError()).isNull();

        KiePublicationDispatch retry1 = pending.markAttemptFailed(NOW, "   timeout   ", 2);
        assertThat(retry1.status()).isEqualTo(KiePublicationDispatchStatus.PENDING);
        assertThat(retry1.attempts()).isEqualTo(1);
        assertThat(retry1.lastError()).isEqualTo("timeout");

        String longError = "x".repeat(1200);
        KiePublicationDispatch failed = retry1.markAttemptFailed(NOW.plusSeconds(5), longError, 2);
        assertThat(failed.status()).isEqualTo(KiePublicationDispatchStatus.FAILED);
        assertThat(failed.attempts()).isEqualTo(2);
        assertThat(failed.lastError()).hasSize(1000);

        KiePublicationDispatch blankErr = pending.markAttemptFailed(NOW, "   ", 1);
        assertThat(blankErr.lastError()).isNull();
        assertThat(blankErr.status()).isEqualTo(KiePublicationDispatchStatus.FAILED);

        KiePublicationDispatch sent = retry1.markSent(NOW.plusSeconds(10));
        assertThat(sent.status()).isEqualTo(KiePublicationDispatchStatus.SENT);
        assertThat(sent.attempts()).isEqualTo(2);
        assertThat(sent.publishedToKafkaAt()).isEqualTo(NOW.plusSeconds(10));
        assertThat(sent.lastError()).isNull();

        assertThatThrownBy(() -> KiePublicationDispatch.pending("  ")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new KiePublicationDispatch("evt", KiePublicationDispatchStatus.PENDING, -1, null, null, null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> pending.markAttemptFailed(NOW, "err", 0))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("Deve validar invariantes de KieDmnSnapshot, projeção resumo e visão publicada")
    void deveValidarSnapshotEProjecoes() {
        KiePublicationDispatch dispatch = KiePublicationDispatch.pending("evt-1").markSent(NOW);
        KieDmnSnapshot snapshot = new KieDmnSnapshot(
            " snap-1 ",
            new EngineKey("credito-dmn"),
            2,
            "<definitions/>",
            SUMMARY,
            14,
            VALID_SHA,
            "  Notas de v2  ",
            dispatch,
            "  ana.silva  ",
            NOW
        );

        assertThat(snapshot.id()).isEqualTo("snap-1");
        assertThat(snapshot.releaseNotes()).isEqualTo("Notas de v2");
        assertThat(snapshot.publishedBy()).isEqualTo("ana.silva");
        assertThat(snapshot.toPublishedView()).isEqualTo(new PublishedKieDmnSnapshot("credito-dmn", 2, "<definitions/>"));

        KieDmnVersionSummary summary = snapshot.toSummary();
        assertThat(summary.decisionCount()).isEqualTo(2);
        assertThat(summary.dispatchStatus()).isEqualTo(KiePublicationDispatchStatus.SENT);
        assertThat(summary.publishedToKafkaAt()).isEqualTo(NOW);

        KieDmnSnapshot updated = snapshot.withPublicationDispatch(KiePublicationDispatch.pending("evt-2"));
        assertThat(updated.publicationDispatch().eventId()).isEqualTo("evt-2");

        KieDmnSnapshot truncatedActor = new KieDmnSnapshot(
            "snap-2",
            new EngineKey("credito-dmn"),
            1,
            "<definitions/>",
            SUMMARY,
            14,
            VALID_SHA,
            "   ",
            dispatch,
            "u".repeat(200),
            NOW
        );
        assertThat(truncatedActor.releaseNotes()).isNull();
        assertThat(truncatedActor.publishedBy()).hasSize(KieDmnSnapshot.MAX_PUBLISHED_BY_LENGTH);

        assertThatThrownBy(() -> new KieDmnSnapshot(" ", new EngineKey("credito-dmn"), 1, "<d/>", SUMMARY, 4, VALID_SHA, null, dispatch, null, NOW))
            .isInstanceOf(InvalidKieEngineMetadataException.class);
        assertThatThrownBy(() -> new KieDmnSnapshot("id", new EngineKey("credito-dmn"), 0, "<d/>", SUMMARY, 4, VALID_SHA, null, dispatch, null, NOW))
            .isInstanceOf(InvalidKieEngineMetadataException.class);
        assertThatThrownBy(() -> new KieDmnSnapshot("id", new EngineKey("credito-dmn"), 1, " ", SUMMARY, 4, VALID_SHA, null, dispatch, null, NOW))
            .isInstanceOf(InvalidKieEngineMetadataException.class);
        assertThatThrownBy(() -> new KieDmnSnapshot("id", new EngineKey("credito-dmn"), 1, "<d/>", SUMMARY, 0, VALID_SHA, null, dispatch, null, NOW))
            .isInstanceOf(InvalidKieEngineMetadataException.class);
        assertThatThrownBy(() -> new KieDmnSnapshot("id", new EngineKey("credito-dmn"), 1, "<d/>", SUMMARY, KieDmnDraft.MAX_XML_BYTES + 1, VALID_SHA, null, dispatch, null, NOW))
            .isInstanceOf(KieDmnPayloadTooLargeException.class);
        assertThatThrownBy(() -> new KieDmnSnapshot("id", new EngineKey("credito-dmn"), 1, "<d/>", SUMMARY, 4, "  ", null, dispatch, null, NOW))
            .isInstanceOf(InvalidKieEngineMetadataException.class);
    }

    @Test
    @DisplayName("Deve validar PublishKieDmnCommand, KieIdempotencyRecord, PublishedKieVersionsPage e Query de listagem")
    void deveValidarComandoRegistrosEQuery() {
        PublishKieDmnCommand cmd = new PublishKieDmnCommand(
            "credito-dmn",
            0L,
            "   Nota  ",
            "  idem-1  ",
            "a".repeat(200),
            "c".repeat(100)
        );
        assertThat(cmd.releaseNotes()).isEqualTo("Nota");
        assertThat(cmd.idempotencyKey()).isEqualTo("idem-1");
        assertThat(cmd.actorId()).hasSize(KieDmnSnapshot.MAX_PUBLISHED_BY_LENGTH);
        assertThat(cmd.correlationId()).hasSize(64);

        PublishKieDmnCommand blanks = new PublishKieDmnCommand("credito-dmn", 1L, " ", " ", " ", null);
        assertThat(blanks.releaseNotes()).isNull();
        assertThat(blanks.idempotencyKey()).isNull();
        assertThat(blanks.actorId()).isNull();
        assertThat(blanks.correlationId()).isNull();

        assertThatThrownBy(() -> new PublishKieDmnCommand("credito-dmn", null, null, null, null, null))
            .isInstanceOf(InvalidKieEngineMetadataException.class);
        assertThatThrownBy(() -> new PublishKieDmnCommand("credito-dmn", -1L, null, null, null, null))
            .isInstanceOf(InvalidKieEngineMetadataException.class);
        assertThatThrownBy(() -> new PublishKieDmnCommand("credito-dmn", 0L, "n".repeat(501), null, null, null))
            .isInstanceOf(InvalidKieEngineMetadataException.class);
        assertThatThrownBy(() -> new PublishKieDmnCommand("credito-dmn", 0L, null, "k".repeat(129), null, null))
            .isInstanceOf(InvalidKieEngineMetadataException.class);

        KieIdempotencyRecord record = new KieIdempotencyRecord("id", "hash", "snap", 1, NOW);
        assertThat(record.versionNumber()).isEqualTo(1);
        assertThatThrownBy(() -> new KieIdempotencyRecord(" ", "hash", "snap", 1, NOW)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new KieIdempotencyRecord("id", " ", "snap", 1, NOW)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new KieIdempotencyRecord("id", "hash", " ", 1, NOW)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new KieIdempotencyRecord("id", "hash", "snap", 0, NOW)).isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> new ListPublishedKieVersionsQuery("credito-dmn", -1, 20))
            .isInstanceOf(InvalidKieEngineMetadataException.class);
        assertThatThrownBy(() -> new ListPublishedKieVersionsQuery("credito-dmn", 0, 0))
            .isInstanceOf(InvalidKieEngineMetadataException.class);
        assertThatThrownBy(() -> new ListPublishedKieVersionsQuery("credito-dmn", 0, 101))
            .isInstanceOf(InvalidKieEngineMetadataException.class);

        PublishedKieVersionsPage page = new PublishedKieVersionsPage(List.of(), 0, 20, 0, 0);
        assertThat(page.items()).isEmpty();

        assertThatThrownBy(() -> new KieDmnVersionSummary(" ", "k", 1, "ns", "n", 1, 10, VALID_SHA, null, null, NOW, KiePublicationDispatchStatus.SENT, NOW))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new KieDmnVersionSummary("id", " ", 1, "ns", "n", 1, 10, VALID_SHA, null, null, NOW, KiePublicationDispatchStatus.SENT, NOW))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new KieDmnVersionSummary("id", "k", 0, "ns", "n", 1, 10, VALID_SHA, null, null, NOW, KiePublicationDispatchStatus.SENT, NOW))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
