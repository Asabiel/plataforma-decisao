package com.plataformadecisao.controlplane.analytics;

import com.plataformadecisao.controlplane.analytics.application.service.AnalyticsIngestionService;
import com.plataformadecisao.controlplane.analytics.application.service.AnalyticsQueryService;
import com.plataformadecisao.controlplane.analytics.application.service.DriftDetectionService;
import com.plataformadecisao.controlplane.analytics.domain.exception.AnalyticsExceptions;
import com.plataformadecisao.controlplane.analytics.domain.model.AnalyticsRollup;
import com.plataformadecisao.controlplane.analytics.domain.model.AnalyticsSummary;
import com.plataformadecisao.controlplane.analytics.domain.model.AnalyticsWindow;
import com.plataformadecisao.controlplane.analytics.domain.model.DeadRuleInfo;
import com.plataformadecisao.controlplane.analytics.domain.model.DriftAlert;
import com.plataformadecisao.controlplane.analytics.domain.model.DriftAlertStatus;
import com.plataformadecisao.controlplane.analytics.domain.model.RuleHitRate;
import com.plataformadecisao.controlplane.analytics.domain.port.AnalyticsRollupRepositoryPort;
import com.plataformadecisao.controlplane.analytics.domain.port.DriftAlertRepositoryPort;
import com.plataformadecisao.controlplane.analytics.domain.port.EngineAnalyticsMetadataPort;
import com.plataformadecisao.core.analytics.DriftPolicy;
import com.plataformadecisao.core.audit.DecisionAuditRecord;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AnalyticsServicesTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-25T14:30:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);

    @Test
    void analyticsWindowParsesAllCodesAndRejectsInvalid() {
        assertThat(AnalyticsWindow.parse(null)).isEqualTo(AnalyticsWindow.TWENTY_FOUR_HOURS);
        assertThat(AnalyticsWindow.parse(" ")).isEqualTo(AnalyticsWindow.TWENTY_FOUR_HOURS);
        assertThat(AnalyticsWindow.parse("1h")).isEqualTo(AnalyticsWindow.ONE_HOUR);
        assertThat(AnalyticsWindow.parse("7D")).isEqualTo(AnalyticsWindow.SEVEN_DAYS);
        assertThat(AnalyticsWindow.parse("30d")).isEqualTo(AnalyticsWindow.THIRTY_DAYS);
        assertThat(AnalyticsWindow.parse("ONE_HOUR")).isEqualTo(AnalyticsWindow.ONE_HOUR);
        assertThat(AnalyticsWindow.ONE_HOUR.getCode()).isEqualTo("1h");
        assertThatThrownBy(() -> AnalyticsWindow.parse("99d")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void ingestionDeduplicatesHandlesShadowAndExtractsCategoricalOutputs() {
        AnalyticsRollupRepositoryPort repo = mock(AnalyticsRollupRepositoryPort.class);
        AnalyticsIngestionService service = new AnalyticsIngestionService(repo);

        assertThat(service.ingest(null)).isFalse();

        DecisionAuditRecord prod = new DecisionAuditRecord(
                "dec-1", "c1", "NATIVE", "motor-a", 2, "CHAMPION", "inst-1",
                true, "rule-1", false, 5.5,
                Map.of("score", 700),
                Map.of("decision", "APROVADO", "scoreOut", 800, "flag", true, "nested", Map.of("x", 1)),
                List.of(), FIXED_NOW
        );
        when(repo.tryMarkProcessed(eq("dec-1"), any())).thenReturn(true, false);
        when(repo.findOutputDistributionKeys(anyString(), anyString())).thenReturn(Map.of());

        assertThat(service.ingest(prod)).isTrue();
        verify(repo).incrementRollup(
                eq("NATIVE:motor-a:2:2026-12-25T14:00:00Z"),
                eq("NATIVE"), eq("motor-a"), eq(2),
                eq(Instant.parse("2026-12-25T14:00:00Z")),
                eq(false), eq(true), eq(false), eq(5.5), eq("rule-1"),
                eq(Map.of("decision", "APROVADO", "scoreOut", "800", "flag", "true")),
                eq(Instant.parse("2026-12-25T14:00:00Z").plus(AnalyticsIngestionService.ROLLUP_TTL))
        );
        // Duplicate ignored
        assertThat(service.ingest(prod)).isFalse();

        // SHADOW event skips categorical outputs and sets shadow=true
        DecisionAuditRecord shadow = new DecisionAuditRecord(
                "dec-2", "c2", "NATIVE", "motor-a", 2, "SHADOW", "inst-1",
                false, null, true, 3.0, Map.of(), Map.of("decision", "NEGADO"), List.of(), FIXED_NOW
        );
        when(repo.tryMarkProcessed(eq("dec-2"), any())).thenReturn(true);
        assertThat(service.ingest(shadow)).isTrue();
        verify(repo).incrementRollup(
                anyString(), eq("NATIVE"), eq("motor-a"), eq(2), any(),
                eq(true), eq(false), eq(true), eq(3.0), eq("__UNMATCHED__"),
                eq(Map.of()), any()
        );
    }

    @Test
    void queryServiceComputesSummaryHitRatesDeadRulesAcknowledgeAndValidatesPii() {
        AnalyticsRollupRepositoryPort rollupRepo = mock(AnalyticsRollupRepositoryPort.class);
        DriftAlertRepositoryPort alertRepo = mock(DriftAlertRepositoryPort.class);
        EngineAnalyticsMetadataPort metaPort = mock(EngineAnalyticsMetadataPort.class);
        AnalyticsQueryService service = new AnalyticsQueryService(rollupRepo, alertRepo, metaPort, FIXED_CLOCK);

        DriftPolicy policy = new DriftPolicy(true, "decision", 24, 1, 15.0, 100, 30);
        EngineAnalyticsMetadataPort.EngineAnalyticsMetadata meta =
                new EngineAnalyticsMetadataPort.EngineAnalyticsMetadata("NATIVE", "motor-a", policy, 0.5, Set.of("cpf"));
        when(metaPort.findMetadata("NATIVE", "motor-a")).thenReturn(Optional.of(meta));

        AnalyticsRollup r1 = new AnalyticsRollup(
                "id-1", "NATIVE", "motor-a", 1, Instant.parse("2026-12-25T13:00:00Z"),
                10, 2, 8, 2, 1, 40.0,
                Map.of("r1", 8L, "r2", 2L),
                Map.of("decision", Map.of("APROVADO", 8L, "NEGADO", 2L)),
                FIXED_NOW
        );
        AnalyticsRollup r2 = new AnalyticsRollup(
                "id-2", "NATIVE", "motor-a", 1, Instant.parse("2026-12-25T12:00:00Z"),
                0, 3, 0, 0, 0, 10.0,
                Map.of(), Map.of(), FIXED_NOW
        );
        when(rollupRepo.findByEngineAndRange(eq("NATIVE"), eq("motor-a"), any(), any(), any())).thenReturn(List.of(r1, r2));
        when(metaPort.findLatestPublishedRules("NATIVE", "motor-a")).thenReturn(List.of(
                new EngineAnalyticsMetadataPort.PublishedRuleRef("r1", "Regra 1", true),
                new EngineAnalyticsMetadataPort.PublishedRuleRef("r3", "Regra Morta", true),
                new EngineAnalyticsMetadataPort.PublishedRuleRef("r4", "Desabilitada", false)
        ));
        when(rollupRepo.findLastMatchedAt("NATIVE", "motor-a", "r3")).thenReturn(Optional.of(Instant.parse("2026-11-01T00:00:00Z")));

        AnalyticsSummary summary = service.getSummary("NATIVE", "motor-a", "24h", null);
        assertThat(summary.totalEvaluations()).isEqualTo(10L);
        assertThat(summary.shadowEvaluations()).isEqualTo(5L);
        assertThat(summary.matchRatePercent()).isEqualTo(80.0);
        assertThat(summary.errorRatePercent()).isEqualTo(10.0);
        assertThat(summary.avgLatencyMs()).isEqualTo(5.0);
        assertThat(summary.sampled()).isTrue();
        assertThat(summary.primaryOutputField()).isEqualTo("decision");
        assertThat(summary.outputDistribution()).containsEntry("APROVADO", 8L);

        // Zero total evaluations + null primaryOutputField fallback from rollups
        when(metaPort.findMetadata("NATIVE", "motor-b")).thenReturn(Optional.of(
                new EngineAnalyticsMetadataPort.EngineAnalyticsMetadata("NATIVE", "motor-b", DriftPolicy.defaultPolicy(), 1.0, Set.of())));
        when(rollupRepo.findByEngineAndRange(eq("NATIVE"), eq("motor-b"), any(), any(), any())).thenReturn(List.of(r1));
        AnalyticsSummary fallbackSum = service.getSummary("NATIVE", "motor-b", "24h", null);
        assertThat(fallbackSum.primaryOutputField()).isEqualTo("decision");
        assertThat(fallbackSum.sampled()).isFalse();

        when(rollupRepo.findByEngineAndRange(eq("NATIVE"), eq("motor-b"), any(), any(), any())).thenReturn(List.of());
        AnalyticsSummary zeroSum = service.getSummary("NATIVE", "motor-b", "24h", null);
        assertThat(zeroSum.primaryOutputField()).isNull();
        assertThat(zeroSum.matchRatePercent()).isZero();
        assertThat(zeroSum.errorRatePercent()).isZero();
        assertThat(zeroSum.avgLatencyMs()).isZero();

        // Missing metadata throws InvalidAnalyticsQueryException
        when(metaPort.findMetadata("NATIVE", "ghost")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getSummary("NATIVE", "ghost", "24h", null))
                .isInstanceOf(AnalyticsExceptions.InvalidAnalyticsQueryException.class);
        assertThatThrownBy(() -> service.getDeadRules("NATIVE", "ghost", 30))
                .isInstanceOf(AnalyticsExceptions.InvalidAnalyticsQueryException.class);

        // Dead rules boundary days (1, 365 valid; 366 invalid)
        assertThat(service.getDeadRules("NATIVE", "motor-a", 1)).hasSize(1);
        assertThat(service.getDeadRules("NATIVE", "motor-a", 365)).hasSize(1);
        assertThatThrownBy(() -> service.getDeadRules("NATIVE", "motor-a", 366))
                .isInstanceOf(AnalyticsExceptions.InvalidAnalyticsQueryException.class);

        List<RuleHitRate> hitRates = service.getRuleHitRates("NATIVE", "motor-a", "24h", null);
        assertThat(hitRates).hasSize(3);
        assertThat(hitRates.get(0)).isEqualTo(new RuleHitRate("r1", 8L, 80.0, false));
        assertThat(hitRates.get(2)).isEqualTo(new RuleHitRate("r3", 0L, 0.0, true));

        List<DeadRuleInfo> deadRules = service.getDeadRules("NATIVE", "motor-a", null);
        assertThat(deadRules).hasSize(1);
        assertThat(deadRules.get(0).ruleId()).isEqualTo("r3");
        assertThat(deadRules.get(0).windowDays()).isEqualTo(30);
        assertThat(deadRules.get(0).lastMatchedAt()).isEqualTo(Instant.parse("2026-11-01T00:00:00Z"));

        assertThatThrownBy(() -> service.getDeadRules("NATIVE", "motor-a", 0))
                .isInstanceOf(AnalyticsExceptions.InvalidAnalyticsQueryException.class);
        assertThatThrownBy(() -> service.getSummary("NATIVE", "motor-a", "invalid", null))
                .isInstanceOf(AnalyticsExceptions.InvalidAnalyticsQueryException.class);

        // Acknowledge OPEN alert -> ACKNOWLEDGED
        DriftAlert openAlert = new DriftAlert("a1", "NATIVE", "motor-a", "decision", "APROVADO", 80, 50, 30, 100, DriftAlertStatus.OPEN, FIXED_NOW, null, null, null);
        when(alertRepo.findByIdAndEngine("a1", "NATIVE", "motor-a")).thenReturn(Optional.of(openAlert));
        when(alertRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));
        DriftAlert acked = service.acknowledgeAlert("NATIVE", "motor-a", "a1", "ana", "revisado");
        assertThat(acked.status()).isEqualTo(DriftAlertStatus.ACKNOWLEDGED);
        assertThat(acked.acknowledgedBy()).isEqualTo("ana");
        assertThat(acked.note()).isEqualTo("revisado");

        // Re-acknowledging fails
        when(alertRepo.findByIdAndEngine("a2", "NATIVE", "motor-a")).thenReturn(Optional.of(acked));
        assertThatThrownBy(() -> service.acknowledgeAlert("NATIVE", "motor-a", "a2", "ana", null))
                .isInstanceOf(AnalyticsExceptions.DriftAlertInvalidStateException.class);
        when(alertRepo.findByIdAndEngine("missing", "NATIVE", "motor-a")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.acknowledgeAlert("NATIVE", "motor-a", "missing", "ana", null))
                .isInstanceOf(AnalyticsExceptions.DriftAlertNotFoundException.class);

        // Pagination helpers
        when(alertRepo.findByEngine("NATIVE", "motor-a", DriftAlertStatus.OPEN, 0, 10)).thenReturn(List.of(openAlert));
        when(alertRepo.countByEngine("NATIVE", "motor-a", DriftAlertStatus.OPEN)).thenReturn(1L);
        assertThat(service.listDriftAlerts("NATIVE", "motor-a", DriftAlertStatus.OPEN, -1, 10)).hasSize(1);
        assertThat(service.countDriftAlerts("NATIVE", "motor-a", DriftAlertStatus.OPEN)).isEqualTo(1L);

        // PII validation & exception codes
        assertThatThrownBy(() -> AnalyticsQueryService.validateDriftPolicy(
                new DriftPolicy(true, "CPF", 24, 1, 15.0, 100, 30), Set.of("cpf")))
                .isInstanceOf(AnalyticsExceptions.InvalidDriftPolicyException.class);
        AnalyticsQueryService.validateDriftPolicy(null, Set.of("cpf"));
        AnalyticsQueryService.validateDriftPolicy(policy, Set.of("cpf"));

        assertThat(new AnalyticsExceptions.InvalidDriftPolicyException("m").getCode()).isEqualTo("INVALID_DRIFT_POLICY");
        assertThat(new AnalyticsExceptions.InvalidAnalyticsQueryException("m").getCode()).isEqualTo("INVALID_ANALYTICS_QUERY");
        assertThat(new AnalyticsExceptions.DriftAlertNotFoundException("m").getCode()).isEqualTo("DRIFT_ALERT_NOT_FOUND");
        assertThat(new AnalyticsExceptions.DriftAlertInvalidStateException("m").getCode()).isEqualTo("INVALID_STATE");
        assertThat(service.acknowledgeAlert("NATIVE", "motor-a", "a1", null, null).acknowledgedBy()).isEqualTo("system");
    }

    @Test
    void driftDetectionCreatesAlertOncePerOpenViolation() {
        AnalyticsRollupRepositoryPort rollupRepo = mock(AnalyticsRollupRepositoryPort.class);
        DriftAlertRepositoryPort alertRepo = mock(DriftAlertRepositoryPort.class);
        EngineAnalyticsMetadataPort metaPort = mock(EngineAnalyticsMetadataPort.class);
        DriftDetectionService service = new DriftDetectionService(rollupRepo, alertRepo, metaPort, FIXED_CLOCK);

        DriftPolicy policy = new DriftPolicy(true, "decision", 24, 1, 15.0, 100, 30);
        EngineAnalyticsMetadataPort.EngineAnalyticsMetadata meta =
                new EngineAnalyticsMetadataPort.EngineAnalyticsMetadata("NATIVE", "motor-a", policy, 1.0, Set.of());
        when(metaPort.findAllWithDriftEnabled()).thenReturn(List.of(meta));

        AnalyticsRollup baseline = new AnalyticsRollup("b", "NATIVE", "motor-a", 1, FIXED_NOW, 100, 0, 80, 20, 0, 100, Map.of(),
                Map.of("decision", Map.of("APROVADO", 80L, "NEGADO", 20L)), FIXED_NOW);
        AnalyticsRollup current = new AnalyticsRollup("c", "NATIVE", "motor-a", 1, FIXED_NOW, 100, 0, 50, 50, 0, 100, Map.of(),
                Map.of("decision", Map.of("APROVADO", 50L, "NEGADO", 50L)), FIXED_NOW);

        when(rollupRepo.findByEngineAndRange(eq("NATIVE"), eq("motor-a"),
                eq(Instant.parse("2026-12-24T14:00:00Z")), eq(Instant.parse("2026-12-25T14:00:00Z")), eq(null)))
                .thenReturn(List.of(baseline));
        when(rollupRepo.findByEngineAndRange(eq("NATIVE"), eq("motor-a"),
                eq(Instant.parse("2026-12-25T14:00:00Z")), eq(Instant.parse("2026-12-25T15:00:00Z")), eq(null)))
                .thenReturn(List.of(current));

        when(alertRepo.existsOpenAlert("NATIVE", "motor-a", "decision", "APROVADO")).thenReturn(false);
        when(alertRepo.existsOpenAlert("NATIVE", "motor-a", "decision", "NEGADO")).thenReturn(true);
        when(alertRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        List<DriftAlert> created = service.evaluateAllEnabled();
        assertThat(created).hasSize(1);
        assertThat(created.get(0).fieldValue()).isEqualTo("APROVADO");
        assertThat(created.get(0).deltaPercent()).isEqualTo(30.0);
        assertThat(created.get(0).status()).isEqualTo(DriftAlertStatus.OPEN);

        // Disabled or missing primaryOutputField does nothing
        assertThat(service.evaluateEngine(new EngineAnalyticsMetadataPort.EngineAnalyticsMetadata(
                "NATIVE", "m2", DriftPolicy.defaultPolicy(), 1.0, Set.of()))).isEmpty();
        verify(rollupRepo, never()).incrementRollup(anyString(), anyString(), anyString(), anyInt(), any(),
                anyBoolean(), anyBoolean(), anyBoolean(), anyDouble(), anyString(), any(), any());
    }
}
