package com.plataformadecisao.controlplane.publication.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.plataformadecisao.controlplane.engine.domain.exception.EngineNotFoundException;
import com.plataformadecisao.controlplane.engine.domain.exception.InvalidEngineMetadataException;
import com.plataformadecisao.controlplane.engine.domain.model.DecisionEngine;
import com.plataformadecisao.controlplane.engine.domain.port.out.EngineRepositoryPort;
import com.plataformadecisao.controlplane.publication.domain.exception.EmptyRuleSetPublicationException;
import com.plataformadecisao.controlplane.publication.domain.exception.IdempotencyConflictException;
import com.plataformadecisao.controlplane.publication.domain.model.IdempotencyRecord;
import com.plataformadecisao.controlplane.publication.domain.model.PublicationDispatch;
import com.plataformadecisao.controlplane.publication.domain.model.PublicationDispatchStatus;
import com.plataformadecisao.controlplane.publication.domain.model.PublishRuleCommand;
import com.plataformadecisao.controlplane.publication.domain.model.PublishRuleResult;
import com.plataformadecisao.controlplane.publication.domain.model.PublishedVersionsPage;
import com.plataformadecisao.controlplane.publication.domain.model.RuleSnapshot;
import com.plataformadecisao.controlplane.publication.domain.port.in.ListPublishedVersionsUseCase.ListPublishedVersionsQuery;
import com.plataformadecisao.controlplane.publication.domain.port.out.EngineVersionSequencePort;
import com.plataformadecisao.controlplane.publication.domain.port.out.IdempotencyStorePort;
import com.plataformadecisao.controlplane.publication.domain.port.out.PublicationMetricsPort;
import com.plataformadecisao.controlplane.publication.domain.port.out.PublicationOutboxPort;
import com.plataformadecisao.controlplane.publication.domain.port.out.RulePublishedEventPublisherPort;
import com.plataformadecisao.controlplane.publication.domain.port.out.RuleSnapshotRepositoryPort;
import com.plataformadecisao.controlplane.ruleset.domain.exception.RuleDraftConcurrencyException;
import com.plataformadecisao.controlplane.ruleset.domain.exception.RuleDraftNotFoundException;
import com.plataformadecisao.controlplane.ruleset.domain.model.RuleDraft;
import com.plataformadecisao.controlplane.ruleset.domain.port.out.RuleDraftRepositoryPort;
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
import com.plataformadecisao.core.rule.InvalidRuleDefinitionException;
import com.plataformadecisao.core.rule.RuleCondition;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class RulePublicationServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-20T19:00:00Z");
    private static final EngineKey ENGINE_KEY = new EngineKey("elegibilidade-credito");

    private EngineRepositoryPort engineRepository;
    private RuleDraftRepositoryPort draftRepository;
    private RuleSnapshotRepositoryPort snapshotRepository;
    private EngineVersionSequencePort versionSequencePort;
    private IdempotencyStorePort idempotencyStore;
    private PublicationOutboxPort outboxPort;
    private RulePublishedEventPublisherPort eventPublisher;
    private RulePublicationService service;

    @BeforeEach
    void setUp() {
        engineRepository = mock(EngineRepositoryPort.class);
        draftRepository = mock(RuleDraftRepositoryPort.class);
        snapshotRepository = mock(RuleSnapshotRepositoryPort.class);
        versionSequencePort = mock(EngineVersionSequencePort.class);
        idempotencyStore = mock(IdempotencyStorePort.class);
        outboxPort = mock(PublicationOutboxPort.class);
        eventPublisher = mock(RulePublishedEventPublisherPort.class);

        AtomicInteger seq = new AtomicInteger(1);
        RulePublicationOutboxRelay relay = new RulePublicationOutboxRelay(
            outboxPort,
            eventPublisher,
            PublicationMetricsPort.NOOP,
            Clock.fixed(NOW, ZoneOffset.UTC),
            Duration.ofSeconds(5),
            3,
            50
        );
        service = new RulePublicationService(
            engineRepository,
            draftRepository,
            snapshotRepository,
            versionSequencePort,
            idempotencyStore,
            relay,
            Clock.fixed(NOW, ZoneOffset.UTC),
            () -> "uuid-" + seq.getAndIncrement()
        );
    }

    private static EngineContract validContract() {
        return new EngineContract(
            List.of(new InputFieldDefinition("scoreCredito", FieldType.NUMBER, true, "Score")),
            List.of(new OutputFieldDefinition("aprovado", FieldType.BOOLEAN, "Aprovado"))
        );
    }

    private static DecisionEngine validEngine(Integer latestPublishedVersion) {
        return new DecisionEngine(
            "eng-1",
            ENGINE_KEY,
            "Elegibilidade Crédito",
            "Motor PF",
            validContract(),
            latestPublishedVersion,
            1L,
            NOW.minusSeconds(60),
            NOW.minusSeconds(30)
        );
    }

    private static RuleDraft draftWithRules(List<DecisionRule> rules, Long version) {
        return new RuleDraft(
            "draft-1",
            ENGINE_KEY,
            new DecisionTableDefinition(HitPolicy.PRIORITY, rules, Map.of("aprovado", false)),
            null,
            version,
            "analista.credito",
            NOW.minusSeconds(40),
            NOW.minusSeconds(10)
        );
    }

    private static DecisionRule enabledRule() {
        return new DecisionRule(
            "regra-vip",
            0,
            100,
            "Score alto",
            true,
            List.of(new RuleCondition("scoreCredito", ConditionOperator.GREATER_OR_EQUAL, 750)),
            Map.of("aprovado", true)
        );
    }

    @Test
    @DisplayName("CT-01: deve publicar rascunho válido alocando v1, gravando snapshot, basedOnVersion, idempotência e Kafka")
    void shouldPublishValidDraftSuccessfully() {
        when(idempotencyStore.findById("elegibilidade-credito:req-1")).thenReturn(Optional.empty());
        when(engineRepository.findByEngineKey(ENGINE_KEY)).thenReturn(Optional.of(validEngine(null)));
        when(draftRepository.findByEngineKey(ENGINE_KEY)).thenReturn(Optional.of(draftWithRules(List.of(enabledRule()), 2L)));
        when(versionSequencePort.allocateNextVersionAndMarkPublished(ENGINE_KEY, NOW)).thenReturn(1);
        when(snapshotRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        PublishRuleResult result = service.publish(
            new PublishRuleCommand("elegibilidade-credito", 2L, "Versão inicial PF", "req-1", "analista.pf", "corr-1")
        );

        assertThat(result.replayed()).isFalse();
        assertThat(result.snapshot().versionNumber()).isEqualTo(1);
        assertThat(result.snapshot().checksumSha256()).matches("[0-9a-f]{64}");
        assertThat(result.snapshot().releaseNotes()).isEqualTo("Versão inicial PF");
        assertThat(result.snapshot().publishedBy()).isEqualTo("analista.pf");
        assertThat(result.snapshot().publicationDispatch().status()).isEqualTo(PublicationDispatchStatus.SENT);

        verify(versionSequencePort).updateDraftBasedOnVersion(ENGINE_KEY, 1);

        ArgumentCaptor<IdempotencyRecord> idempCaptor = ArgumentCaptor.forClass(IdempotencyRecord.class);
        verify(idempotencyStore).saveIfAbsent(idempCaptor.capture());
        assertThat(idempCaptor.getValue().id()).isEqualTo("elegibilidade-credito:req-1");
        assertThat(idempCaptor.getValue().versionNumber()).isEqualTo(1);

        verify(eventPublisher).publish(any(), any());
    }

    @Test
    @DisplayName("CT-05: deve fazer replay idempotente com mesmo payload e rejeitar payload divergente com 409")
    void shouldReplayOrRejectConflictingIdempotencyKey() {
        String matchingHash = RulePublicationService.computeRequestHash("elegibilidade-credito", 2L, "Versão 1");
        IdempotencyRecord existingRecord = new IdempotencyRecord(
            "elegibilidade-credito:req-1",
            matchingHash,
            "snap-1",
            1,
            NOW
        );
        RuleSnapshot storedSnapshot = new RuleSnapshot(
            "snap-1",
            ENGINE_KEY,
            1,
            validContract(),
            new DecisionTableDefinition(HitPolicy.PRIORITY, List.of(enabledRule()), Map.of("aprovado", false)),
            "c".repeat(64),
            "Versão 1",
            PublicationDispatch.pending("evt-1").markSent(NOW),
            "analista",
            NOW
        );
        when(idempotencyStore.findById("elegibilidade-credito:req-1")).thenReturn(Optional.of(existingRecord));
        when(snapshotRepository.findById("snap-1")).thenReturn(Optional.of(storedSnapshot));

        PublishRuleResult replay = service.publish(
            new PublishRuleCommand("elegibilidade-credito", 2L, "Versão 1", "req-1", "analista", "corr-2")
        );
        assertThat(replay.replayed()).isTrue();
        assertThat(replay.snapshot().id()).isEqualTo("snap-1");
        verify(versionSequencePort, never()).allocateNextVersionAndMarkPublished(any(), any());
        verifyNoInteractions(eventPublisher);

        assertThatThrownBy(() -> service.publish(
            new PublishRuleCommand("elegibilidade-credito", 2L, "Nota diferente", "req-1", "analista", "corr-3")
        )).isInstanceOf(IdempotencyConflictException.class)
            .extracting("code").isEqualTo("IDEMPOTENCY_CONFLICT");

        assertThatThrownBy(() -> service.publish(
            new PublishRuleCommand("elegibilidade-credito", 3L, "Versão 1", "req-1", "analista", "corr-4")
        )).isInstanceOf(IdempotencyConflictException.class);
    }

    @Test
    @DisplayName("CT-03 / CT-05: deve recusar motor ausente, rascunho ausente, draft conflict, 0 regras, só disabled e contrato inválido")
    void shouldRejectInvalidPublicationConditions() {
        // Motor inexistente
        when(engineRepository.findByEngineKey(ENGINE_KEY)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.publish(new PublishRuleCommand("elegibilidade-credito", 0L, null, null, null, null)))
            .isInstanceOf(EngineNotFoundException.class);

        // Rascunho inexistente
        when(engineRepository.findByEngineKey(ENGINE_KEY)).thenReturn(Optional.of(validEngine(null)));
        when(draftRepository.findByEngineKey(ENGINE_KEY)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.publish(new PublishRuleCommand("elegibilidade-credito", 0L, null, null, null, null)))
            .isInstanceOf(RuleDraftNotFoundException.class);

        // Conflito otimista no draft
        when(draftRepository.findByEngineKey(ENGINE_KEY)).thenReturn(Optional.of(draftWithRules(List.of(enabledRule()), 3L)));
        assertThatThrownBy(() -> service.publish(new PublishRuleCommand("elegibilidade-credito", 1L, null, null, null, null)))
            .isInstanceOf(RuleDraftConcurrencyException.class);

        // Rascunho com 0 regras (RN-006)
        when(draftRepository.findByEngineKey(ENGINE_KEY)).thenReturn(Optional.of(draftWithRules(List.of(), 0L)));
        assertThatThrownBy(() -> service.publish(new PublishRuleCommand("elegibilidade-credito", 0L, null, null, null, null)))
            .isInstanceOf(EmptyRuleSetPublicationException.class)
            .extracting("code").isEqualTo("RN-006");

        // Rascunho apenas com regras desabilitadas (RN-006)
        DecisionRule disabledRule = new DecisionRule(
            "r-off",
            0,
            10,
            "Desativada",
            false,
            List.of(new RuleCondition("scoreCredito", ConditionOperator.GREATER_THAN, 500)),
            Map.of("aprovado", true)
        );
        when(draftRepository.findByEngineKey(ENGINE_KEY)).thenReturn(Optional.of(draftWithRules(List.of(disabledRule), 0L)));
        assertThatThrownBy(() -> service.publish(new PublishRuleCommand("elegibilidade-credito", 0L, null, null, null, null)))
            .isInstanceOf(EmptyRuleSetPublicationException.class);

        // Rascunho incompatível com contrato (RN-003)
        DecisionRule brokenRule = new DecisionRule(
            "r-broken",
            0,
            10,
            "Campo inexistente",
            true,
            List.of(new RuleCondition("campoDesconhecido", ConditionOperator.EQUALS, 10)),
            Map.of("aprovado", true)
        );
        when(draftRepository.findByEngineKey(ENGINE_KEY)).thenReturn(Optional.of(draftWithRules(List.of(brokenRule), 0L)));
        assertThatThrownBy(() -> service.publish(new PublishRuleCommand("elegibilidade-credito", 0L, null, null, null, null)))
            .isInstanceOf(InvalidRuleDefinitionException.class);

        verify(versionSequencePort, never()).allocateNextVersionAndMarkPublished(any(), any());
        verify(idempotencyStore, never()).saveIfAbsent(any());
    }

    @Test
    @DisplayName("Deve consultar histórico, snapshot específico e latest validando existência do motor e versionNumber")
    void shouldQueryVersionsAndValidateNotFound() {
        PublishedVersionsPage page = new PublishedVersionsPage(List.of(), 0, 20, 0, 0);
        RuleSnapshot snapshot = new RuleSnapshot(
            "snap-1",
            ENGINE_KEY,
            1,
            validContract(),
            new DecisionTableDefinition(HitPolicy.PRIORITY, List.of(enabledRule()), Map.of("aprovado", false)),
            "c".repeat(64),
            null,
            PublicationDispatch.pending("evt-1").markSent(NOW),
            null,
            NOW
        );

        when(engineRepository.existsByEngineKey(ENGINE_KEY)).thenReturn(true);
        when(snapshotRepository.findPageByEngineKeyOrderByVersionDesc(ENGINE_KEY, 0, 20)).thenReturn(page);
        when(snapshotRepository.findByEngineKeyAndVersion(ENGINE_KEY, 1)).thenReturn(Optional.of(snapshot));
        when(snapshotRepository.findLatestByEngineKey(ENGINE_KEY)).thenReturn(Optional.of(snapshot));

        assertThat(service.list(new ListPublishedVersionsQuery("elegibilidade-credito", 0, 20))).isSameAs(page);
        assertThat(service.getByEngineKeyAndVersion("elegibilidade-credito", 1)).isSameAs(snapshot);
        assertThat(service.getLatestByEngineKey("elegibilidade-credito")).isSameAs(snapshot);

        assertThatThrownBy(() -> service.getByEngineKeyAndVersion("elegibilidade-credito", 0))
            .isInstanceOf(InvalidEngineMetadataException.class);

        when(snapshotRepository.findByEngineKeyAndVersion(ENGINE_KEY, 99)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getByEngineKeyAndVersion("elegibilidade-credito", 99))
            .isInstanceOf(PublishedSnapshotNotFoundException.class);

        when(snapshotRepository.findLatestByEngineKey(ENGINE_KEY)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getLatestByEngineKey("elegibilidade-credito"))
            .isInstanceOf(PublishedSnapshotNotFoundException.class);

        when(engineRepository.existsByEngineKey(ENGINE_KEY)).thenReturn(false);
        assertThatThrownBy(() -> service.getLatestByEngineKey("elegibilidade-credito"))
            .isInstanceOf(EngineNotFoundException.class);
        assertThatThrownBy(() -> service.list(new ListPublishedVersionsQuery("elegibilidade-credito", 0, 20)))
            .isInstanceOf(EngineNotFoundException.class);
        verify(snapshotRepository, times(1)).findPageByEngineKeyOrderByVersionDesc(any(), anyInt(), anyInt());
    }
}
