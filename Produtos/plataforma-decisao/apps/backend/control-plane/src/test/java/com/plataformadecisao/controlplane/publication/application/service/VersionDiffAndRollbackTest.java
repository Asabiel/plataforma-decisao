package com.plataformadecisao.controlplane.publication.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.plataformadecisao.controlplane.engine.domain.exception.EngineConcurrencyException;
import com.plataformadecisao.controlplane.engine.domain.exception.EngineNotFoundException;
import com.plataformadecisao.controlplane.engine.domain.exception.InvalidEngineMetadataException;
import com.plataformadecisao.controlplane.engine.domain.model.DecisionEngine;
import com.plataformadecisao.controlplane.engine.domain.port.out.EngineRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.application.service.KieDmnPublicationOutboxRelay;
import com.plataformadecisao.controlplane.kiedmn.application.service.RollbackKieDmnVersionService;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.InvalidKieEngineMetadataException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnPublishedSnapshotNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineConcurrencyException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieIdempotencyConflictException;
import com.plataformadecisao.controlplane.kiedmn.domain.model.EngineType;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnDraft;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnModelSummary;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnSnapshot;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieEngine;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieIdempotencyRecord;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KiePublicationDispatch;
import com.plataformadecisao.controlplane.kiedmn.domain.model.PublishKieDmnResult;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnDraftRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnSnapshotRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieEngineRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieEngineVersionSequencePort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieIdempotencyStorePort;
import com.plataformadecisao.controlplane.publication.domain.exception.IdempotencyConflictException;
import com.plataformadecisao.controlplane.publication.domain.exception.RollbackSameVersionException;
import com.plataformadecisao.controlplane.publication.domain.model.IdempotencyRecord;
import com.plataformadecisao.controlplane.publication.domain.model.PublicationDispatch;
import com.plataformadecisao.controlplane.publication.domain.model.PublishRuleResult;
import com.plataformadecisao.controlplane.sandbox.domain.exception.PublishedSnapshotNotFoundException;
import com.plataformadecisao.controlplane.publication.domain.model.RuleSnapshot;
import com.plataformadecisao.controlplane.publication.domain.port.out.EngineVersionSequencePort;
import com.plataformadecisao.controlplane.publication.domain.port.out.IdempotencyStorePort;
import com.plataformadecisao.controlplane.publication.domain.port.out.RuleSnapshotRepositoryPort;
import com.plataformadecisao.controlplane.ruleset.domain.model.RuleDraft;
import com.plataformadecisao.controlplane.ruleset.domain.port.out.RuleDraftRepositoryPort;
import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.engine.FieldType;
import com.plataformadecisao.core.engine.InputFieldDefinition;
import com.plataformadecisao.core.engine.OutputFieldDefinition;
import com.plataformadecisao.core.publication.DmnSnapshotChecksum;
import com.plataformadecisao.core.publication.RuleSnapshotChecksum;
import com.plataformadecisao.core.rule.ConditionOperator;
import com.plataformadecisao.core.rule.DecisionRule;
import com.plataformadecisao.core.rule.DecisionTableDefinition;
import com.plataformadecisao.core.rule.HitPolicy;
import com.plataformadecisao.core.rule.RuleCondition;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class VersionDiffAndRollbackTest {

    private static final Instant NOW = Instant.parse("2026-12-24T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final EngineKey KEY = new EngineKey("credito-pf");
    private static final EngineContract CONTRACT = new EngineContract(
        List.of(new InputFieldDefinition("score", FieldType.NUMBER, true, "Score")),
        List.of(new OutputFieldDefinition("decisao", FieldType.STRING, "Decisão"))
    );

    private DecisionTableDefinition table(String threshold, String output) {
        return new DecisionTableDefinition(
            HitPolicy.FIRST,
            List.of(new DecisionRule("r1", 1, 10, "Regra", true,
                List.of(new RuleCondition("score", ConditionOperator.GREATER_OR_EQUAL, new BigDecimal(threshold))),
                Map.of("decisao", output))),
            Map.of("decisao", "ANALISE")
        );
    }

    @Test
    @DisplayName("Deve calcular diff estrutural nativo e DMN e rejeitar from == to")
    void deveCalcularDiffNativoEDmn() {
        EngineRepositoryPort engineRepo = mock(EngineRepositoryPort.class);
        RuleDraftRepositoryPort draftRepo = mock(RuleDraftRepositoryPort.class);
        RuleSnapshotRepositoryPort snapRepo = mock(RuleSnapshotRepositoryPort.class);
        KieEngineRepositoryPort kieEngineRepo = mock(KieEngineRepositoryPort.class);
        KieDmnDraftRepositoryPort kieDraftRepo = mock(KieDmnDraftRepositoryPort.class);
        KieDmnSnapshotRepositoryPort kieSnapRepo = mock(KieDmnSnapshotRepositoryPort.class);

        VersionDiffService diffService = new VersionDiffService(
            engineRepo, draftRepo, snapRepo, kieEngineRepo, kieDraftRepo, kieSnapRepo
        );

        DecisionEngine engine = new DecisionEngine("e1", KEY, "Crédito PF", "D", CONTRACT, 1, 1L, NOW, NOW);
        RuleSnapshot v1 = new RuleSnapshot("s1", KEY, 1, CONTRACT, table("700", "APROVADO"),
            RuleSnapshotChecksum.computeSha256(CONTRACT, table("700", "APROVADO")), "v1", PublicationDispatch.pending("ev-1"), "ana", NOW, null, null, null, null);
        RuleDraft draft = new RuleDraft("d1", KEY, table("650", "APROVADO"), 1, 2L, "ana", NOW, NOW);

        when(engineRepo.findByEngineKey(KEY)).thenReturn(Optional.of(engine));
        when(snapRepo.findByEngineKeyAndVersion(KEY, 1)).thenReturn(Optional.of(v1));
        when(draftRepo.findByEngineKey(KEY)).thenReturn(Optional.of(draft));

        VersionDiffService.NativeDiffOutcome nativeDiff = diffService.compareNative("credito-pf", "1", "DRAFT");
        assertThat(nativeDiff.diff().hasDifferences()).isTrue();

        assertThatThrownBy(() -> diffService.compareNative("credito-pf", "1", "1"))
            .isInstanceOf(InvalidEngineMetadataException.class);

        KieEngine kie = new KieEngine("k1", KEY, EngineType.APACHE_KIE_DMN, "DMN", "D", "https://pd.local/ns", "m", 1, 1L, NOW, NOW);
        String xml1 = "<definitions name=\"v1\"><decision name=\"D1\"/></definitions>";
        String xml2 = "<definitions name=\"v2\"><decision name=\"D1\"/><decision name=\"D2\"/></definitions>";
        KieDmnSnapshot ks1 = new KieDmnSnapshot("ks1", KEY, 1, xml1,
            new KieDmnModelSummary("https://pd.local/ns", "m", List.of("D1"), List.of("score")), xml1.length(),
            DmnSnapshotChecksum.computeSha256(xml1), "v1", KiePublicationDispatch.pending("ev-1"), "ana", NOW, null, null, null, null);
        KieDmnDraft kd = new KieDmnDraft("kd1", KEY, xml2,
            new KieDmnModelSummary("https://pd.local/ns", "m", List.of("D1", "D2"), List.of("score")), xml2.length(),
            1, 2L, "ana", NOW, NOW);

        when(kieEngineRepo.findByEngineKey(KEY)).thenReturn(Optional.of(kie));
        when(kieSnapRepo.findByEngineKeyAndVersion(KEY, 1)).thenReturn(Optional.of(ks1));
        when(kieDraftRepo.findByEngineKey(KEY)).thenReturn(Optional.of(kd));

        VersionDiffService.KieDmnDiffOutcome kieDiff = diffService.compareKie("credito-pf", "1", "DRAFT");
        assertThat(kieDiff.hasDifferences()).isTrue();
        assertThat(kieDiff.addedDecisions()).containsExactly("D2");
        assertThat(kieDiff.removedDecisions()).isEmpty();
        assertThat(kieDiff.unifiedDiff()).contains("--- 1\n+++ DRAFT\n");
        assertThat(kieDiff.unifiedDiff()).contains("-<definitions name=\"v1\">");
        assertThat(kieDiff.unifiedDiff()).contains("+<definitions name=\"v2\">");

        // Unified diff com prefixo/sufixo de contexto e XML idêntico sem diff
        String unified = VersionDiffService.buildUnifiedDiff(
            "1", "2",
            "L1\nL2\nL3\nOLD\nL5\nL6\nL7",
            "L1\nL2\nL3\nNEW\nL5\nL6\nL7"
        );
        assertThat(unified).isEqualTo("--- 1\n+++ 2\n@@ -2,6 +2,6 @@\n L2\n L3\n-OLD\n+NEW\n L5\n L6\n");
        assertThat(VersionDiffService.buildUnifiedDiff("1", "2", "A\nB", "A\nB")).isEmpty();

        // XML igual => hasDifferences=false
        KieDmnSnapshot ksSame = new KieDmnSnapshot("ks-same", KEY, 2, xml1,
            new KieDmnModelSummary("https://pd.local/ns", "m", List.of("D1"), List.of("score")), xml1.length(),
            DmnSnapshotChecksum.computeSha256(xml1), "v2", KiePublicationDispatch.pending("ev-2"), "ana", NOW, null, null, null, null);
        when(kieSnapRepo.findByEngineKeyAndVersion(KEY, 2)).thenReturn(Optional.of(ksSame));
        VersionDiffService.KieDmnDiffOutcome noDiff = diffService.compareKie("credito-pf", "1", "2");
        assertThat(noDiff.hasDifferences()).isFalse();
        assertThat(noDiff.unifiedDiff()).isEmpty();

        // removedDecisions, addedInputs, removedInputs e referências inválidas
        KieDmnSnapshot ksInputs = new KieDmnSnapshot("ks-in", KEY, 3, xml1,
            new KieDmnModelSummary("https://pd.local/ns", "m", List.of("D3"), List.of("renda")), xml1.length(),
            DmnSnapshotChecksum.computeSha256(xml1), "v3", KiePublicationDispatch.pending("ev-3"), "ana", NOW, null, null, null, null);
        when(kieSnapRepo.findByEngineKeyAndVersion(KEY, 3)).thenReturn(Optional.of(ksInputs));
        VersionDiffService.KieDmnDiffOutcome metaDiff = diffService.compareKie("credito-pf", "1", "3");
        assertThat(metaDiff.addedDecisions()).containsExactly("D3");
        assertThat(metaDiff.removedDecisions()).containsExactly("D1");
        assertThat(metaDiff.addedInputs()).containsExactly("renda");
        assertThat(metaDiff.removedInputs()).containsExactly("score");

        // Unified diff truncado acima de 2000 linhas
        String manyLinesLeft = "A\n".repeat(2005);
        String manyLinesRight = "B\n".repeat(2005);
        String truncatedDiff = VersionDiffService.buildUnifiedDiff("1", "2", manyLinesLeft, manyLinesRight);
        assertThat(truncatedDiff).contains("diff truncado acima de 2000 linhas");

        assertThatThrownBy(() -> diffService.compareKie("credito-pf", "1", "1"))
            .isInstanceOf(InvalidEngineMetadataException.class);
        assertThatThrownBy(() -> diffService.compareNative("credito-pf", "", "2"))
            .isInstanceOf(InvalidEngineMetadataException.class);
        assertThatThrownBy(() -> diffService.compareNative("credito-pf", "0", "2"))
            .isInstanceOf(InvalidEngineMetadataException.class);
        assertThatThrownBy(() -> diffService.compareNative("credito-pf", "abc", "2"))
            .isInstanceOf(InvalidEngineMetadataException.class);
        assertThatThrownBy(() -> diffService.compareNative("credito-pf", "99", "DRAFT"))
            .isInstanceOf(PublishedSnapshotNotFoundException.class);
        assertThatThrownBy(() -> diffService.compareKie("credito-pf", "99", "DRAFT"))
            .isInstanceOf(KieDmnPublishedSnapshotNotFoundException.class);
    }

    @Test
    @DisplayName("Deve executar rollback nativo imutável (vN+1) preservando checksum idêntico e validando erros")
    void deveExecutarRollbackNativo() {
        EngineRepositoryPort engineRepo = mock(EngineRepositoryPort.class);
        RuleSnapshotRepositoryPort snapRepo = mock(RuleSnapshotRepositoryPort.class);
        EngineVersionSequencePort seqPort = mock(EngineVersionSequencePort.class);
        IdempotencyStorePort idempStore = mock(IdempotencyStorePort.class);
        RulePublicationOutboxRelay relay = mock(RulePublicationOutboxRelay.class);

        RollbackRuleVersionService service = new RollbackRuleVersionService(
            engineRepo, snapRepo, seqPort, idempStore, relay, CLOCK, () -> "snap-3"
        );

        DecisionEngine engine = new DecisionEngine("e1", KEY, "Crédito PF", "D", CONTRACT, 2, 2L, NOW, NOW);
        String sha1 = RuleSnapshotChecksum.computeSha256(CONTRACT, table("700", "APROVADO"));
        RuleSnapshot v1 = new RuleSnapshot("snap-1", KEY, 1, CONTRACT, table("700", "APROVADO"), sha1, "v1", PublicationDispatch.pending("ev-1"), "ana", NOW, null, null, null, null);

        when(engineRepo.findByEngineKey(KEY)).thenReturn(Optional.of(engine));
        when(snapRepo.findByEngineKeyAndVersion(KEY, 1)).thenReturn(Optional.of(v1));
        when(idempStore.findById(any())).thenReturn(Optional.empty());
        when(seqPort.allocateNextVersionAndMarkPublished(KEY, NOW)).thenReturn(3);
        when(snapRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(relay.dispatchImmediate(any(), any())).thenAnswer(inv -> inv.getArgument(0));

        assertThatThrownBy(() -> service.rollback("credito-pf", 2, "Mesma versão", 2, null, "bob", null, "c1"))
            .isInstanceOf(RollbackSameVersionException.class);
        assertThatThrownBy(() -> service.rollback("credito-pf", 1, "Stale", 1, null, "bob", null, "c1"))
            .isInstanceOf(EngineConcurrencyException.class);

        PublishRuleResult res = service.rollback("credito-pf", 1, "Incidente prod", 2, "k-1", "bob", "carol", "corr-1");
        assertThat(res.replayed()).isFalse();
        assertThat(res.snapshot().versionNumber()).isEqualTo(3);
        assertThat(res.snapshot().checksumSha256()).isEqualTo(sha1);
        assertThat(res.snapshot().rollbackOfVersion()).isEqualTo(1);
        assertThat(res.snapshot().approvedBy()).isEqualTo("carol");
        verify(idempStore).saveIfAbsent(any());

        // Validações de motivo e targetVersion
        assertThatThrownBy(() -> service.rollback("credito-pf", 0, "Motivo ok", 2, null, "bob", null, "c1"))
            .isInstanceOf(InvalidEngineMetadataException.class);
        assertThatThrownBy(() -> service.rollback("credito-pf", 1, "abc", 2, null, "bob", null, "c1"))
            .isInstanceOf(InvalidEngineMetadataException.class);
        assertThatThrownBy(() -> service.rollback("credito-pf", 1, "a".repeat(501), 2, null, "bob", null, "c1"))
            .isInstanceOf(InvalidEngineMetadataException.class);

        // releaseNotes truncado em 500 chars quando motivo é longo (495 chars)
        PublishRuleResult longRes = service.rollback("credito-pf", 1, "r".repeat(495), 2, null, "bob", null, "c1");
        assertThat(longRes.snapshot().releaseNotes()).hasSize(RuleSnapshot.MAX_RELEASE_NOTES_LENGTH);

        // Idempotency conflict e replay
        when(idempStore.findById("credito-pf:ROLLBACK:k-dup")).thenReturn(Optional.of(
            new IdempotencyRecord("credito-pf:ROLLBACK:k-dup", "hash-diferente", "snap-1", 1, NOW)
        ));
        assertThatThrownBy(() -> service.rollback("credito-pf", 1, "Incidente prod", 2, "k-dup", "bob", null, "c1"))
            .isInstanceOf(IdempotencyConflictException.class);

        // latest == null e motor ausente
        DecisionEngine neverPub = new DecisionEngine("e1", KEY, "Crédito PF", "D", CONTRACT, null, 0L, NOW, NOW);
        when(engineRepo.findByEngineKey(KEY)).thenReturn(Optional.of(neverPub));
        assertThatThrownBy(() -> service.rollback("credito-pf", 1, "Motivo ok", null, null, "bob", null, "c1"))
            .isInstanceOf(PublishedSnapshotNotFoundException.class);
        when(engineRepo.findByEngineKey(KEY)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.rollback("credito-pf", 1, "Motivo ok", null, null, "bob", null, "c1"))
            .isInstanceOf(EngineNotFoundException.class);
    }

    @Test
    @DisplayName("Deve executar rollback KIE DMN imutável (vN+1) preservando checksum idêntico")
    void deveExecutarRollbackKie() {
        KieEngineRepositoryPort engineRepo = mock(KieEngineRepositoryPort.class);
        KieDmnSnapshotRepositoryPort snapRepo = mock(KieDmnSnapshotRepositoryPort.class);
        KieEngineVersionSequencePort seqPort = mock(KieEngineVersionSequencePort.class);
        KieIdempotencyStorePort idempStore = mock(KieIdempotencyStorePort.class);
        KieDmnPublicationOutboxRelay relay = mock(KieDmnPublicationOutboxRelay.class);

        RollbackKieDmnVersionService service = new RollbackKieDmnVersionService(
            engineRepo, snapRepo, seqPort, idempStore, relay, CLOCK, () -> "ksnap-3"
        );

        KieEngine engine = new KieEngine("k1", KEY, EngineType.APACHE_KIE_DMN, "DMN", "D", "https://pd.local/ns", "m", 2, 2L, NOW, NOW);
        String xml = "<definitions name=\"v1\"/>";
        String sha = DmnSnapshotChecksum.computeSha256(xml);
        KieDmnSnapshot v1 = new KieDmnSnapshot("ks1", KEY, 1, xml,
            new KieDmnModelSummary("https://pd.local/ns", "m", List.of("D1"), List.of("score")), xml.length(), sha, "v1", KiePublicationDispatch.pending("ev-1"), "ana", NOW, null, null, null, null);

        when(engineRepo.findByEngineKey(KEY)).thenReturn(Optional.of(engine));
        when(snapRepo.findByEngineKeyAndVersion(KEY, 1)).thenReturn(Optional.of(v1));
        when(idempStore.findById(any())).thenReturn(Optional.empty());
        when(seqPort.allocateNextVersionAndMarkPublished(KEY, NOW)).thenReturn(3);
        when(snapRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(relay.dispatchImmediate(any(), any())).thenAnswer(inv -> inv.getArgument(0));

        assertThatThrownBy(() -> service.rollback("credito-pf", 2, "Mesma versão", 2, null, "bob", null, "c1"))
            .isInstanceOf(RollbackSameVersionException.class);

        PublishKieDmnResult res = service.rollback("credito-pf", 1, "Volta estável", 2, "k-dmn-1", "bob", "carol", "corr-2");
        assertThat(res.snapshot().versionNumber()).isEqualTo(3);
        assertThat(res.snapshot().checksumSha256()).isEqualTo(sha);
        assertThat(res.snapshot().rollbackOfVersion()).isEqualTo(1);
        assertThat(res.snapshot().approvedBy()).isEqualTo("carol");
        verify(idempStore).saveIfAbsent(any());

        assertThatThrownBy(() -> service.rollback("credito-pf", 1, "Stale", 1, null, "bob", null, "c1"))
            .isInstanceOf(KieEngineConcurrencyException.class);
        assertThatThrownBy(() -> service.rollback("credito-pf", 0, "Motivo ok", 2, null, "bob", null, "c1"))
            .isInstanceOf(InvalidKieEngineMetadataException.class);
        assertThatThrownBy(() -> service.rollback("credito-pf", 1, "abc", 2, null, "bob", null, "c1"))
            .isInstanceOf(InvalidKieEngineMetadataException.class);
        assertThatThrownBy(() -> service.rollback("credito-pf", 1, "x".repeat(501), 2, null, "bob", null, "c1"))
            .isInstanceOf(InvalidKieEngineMetadataException.class);

        PublishKieDmnResult longRes = service.rollback("credito-pf", 1, "r".repeat(495), 2, null, "bob", null, "c1");
        assertThat(longRes.snapshot().releaseNotes()).hasSize(KieDmnSnapshot.MAX_RELEASE_NOTES_LENGTH);

        when(idempStore.findById("credito-pf:ROLLBACK:k-dup")).thenReturn(Optional.of(
            new KieIdempotencyRecord("credito-pf:ROLLBACK:k-dup", "hash-diferente", "ks1", 1, NOW)
        ));
        assertThatThrownBy(() -> service.rollback("credito-pf", 1, "Volta estável", 2, "k-dup", "bob", null, "c1"))
            .isInstanceOf(KieIdempotencyConflictException.class);

        KieEngine neverPub = new KieEngine("k1", KEY, EngineType.APACHE_KIE_DMN, "DMN", "D", "https://pd.local/ns", "m", null, 0L, NOW, NOW);
        when(engineRepo.findByEngineKey(KEY)).thenReturn(Optional.of(neverPub));
        assertThatThrownBy(() -> service.rollback("credito-pf", 1, "Motivo ok", null, null, "bob", null, "c1"))
            .isInstanceOf(KieDmnPublishedSnapshotNotFoundException.class);
        when(engineRepo.findByEngineKey(KEY)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.rollback("credito-pf", 1, "Motivo ok", null, null, "bob", null, "c1"))
            .isInstanceOf(KieEngineNotFoundException.class);
    }
}
