package com.plataformadecisao.controlplane.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.plataformadecisao.controlplane.audit.application.service.AuditIngestionService;
import com.plataformadecisao.controlplane.audit.application.service.AuditQueryService;
import com.plataformadecisao.controlplane.audit.domain.exception.AuditExceptions.AuditRecordNotFoundException;
import com.plataformadecisao.controlplane.audit.domain.exception.AuditExceptions.InvalidAuditQueryException;
import com.plataformadecisao.controlplane.audit.domain.model.AuditPage;
import com.plataformadecisao.controlplane.audit.domain.model.AuditSearchCriteria;
import com.plataformadecisao.controlplane.audit.domain.model.DecisionAuditEntry;
import com.plataformadecisao.controlplane.audit.domain.port.out.AuditMetricsPort;
import com.plataformadecisao.controlplane.audit.domain.port.out.DecisionAuditRepositoryPort;
import com.plataformadecisao.controlplane.audit.domain.port.out.EngineAuditRetentionPort;
import com.plataformadecisao.core.audit.DecisionAuditRecord;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class AuditServicesTest {

    @Test
    void deveIngerirComTtlECalcularExpiracaoEIdempotencia() {
        DecisionAuditRepositoryPort repo = mock(DecisionAuditRepositoryPort.class);
        EngineAuditRetentionPort retention = mock(EngineAuditRetentionPort.class);
        AuditMetricsPort metrics = mock(AuditMetricsPort.class);
        AuditIngestionService service = new AuditIngestionService(repo, retention, metrics);

        Instant now = Instant.parse("2026-12-25T12:00:00Z");
        DecisionAuditRecord rec = new DecisionAuditRecord(
            "dec-1", "corr-1", "NATIVE", "credito", 2, "CHAMPION", "inst-1",
            true, "r1", false, 1.2, Map.of("cpf", "***"), Map.of("decisao", "APROVADO"), List.of(), now
        );
        when(retention.resolveRetentionDays("NATIVE", "credito")).thenReturn(30);
        when(repo.saveIfAbsent(any())).thenReturn(true, false);

        assertThat(service.ingest(rec)).isTrue();
        assertThat(service.ingest(rec)).isFalse();

        ArgumentCaptor<DecisionAuditEntry> captor = ArgumentCaptor.forClass(DecisionAuditEntry.class);
        verify(repo, org.mockito.Mockito.times(2)).saveIfAbsent(captor.capture());
        assertThat(captor.getValue().expiresAt()).isEqualTo(now.plus(Duration.ofDays(30)));
        verify(metrics).recordIngested("NATIVE", "INSERTED");
        verify(metrics).recordIngested("NATIVE", "DUPLICATE");
    }

    @Test
    void deveValidarJanelaDeBuscaEBuscarPorDecisionId() {
        DecisionAuditRepositoryPort repo = mock(DecisionAuditRepositoryPort.class);
        AuditQueryService service = new AuditQueryService(repo);
        Instant now = Instant.parse("2026-12-25T12:00:00Z");

        assertThatThrownBy(() -> service.search(new AuditSearchCriteria(null, null, null, null, null, null, null, null, null, -1, 10)))
            .isInstanceOf(InvalidAuditQueryException.class);
        assertThatThrownBy(() -> service.search(new AuditSearchCriteria(null, null, null, null, null, null, null, null, null, 0, 0)))
            .isInstanceOf(InvalidAuditQueryException.class);
        assertThatThrownBy(() -> service.search(new AuditSearchCriteria(null, null, null, null, null, null, null, null, null, 0, 101)))
            .isInstanceOf(InvalidAuditQueryException.class);
        assertThatThrownBy(() -> service.search(new AuditSearchCriteria(null, null, null, null, null, null, null, now, now.minusSeconds(1), 0, 10)))
            .isInstanceOf(InvalidAuditQueryException.class);
        assertThatThrownBy(() -> service.search(new AuditSearchCriteria(null, null, null, null, null, null, null, now.minus(Duration.ofDays(32)), now, 0, 10)))
            .isInstanceOf(InvalidAuditQueryException.class);

        AuditSearchCriteria valid = new AuditSearchCriteria("NATIVE", "credito", 1, "CHAMPION", "c", true, false, now.minus(Duration.ofDays(5)), now, 0, 20);
        when(repo.search(valid)).thenReturn(new AuditPage(List.of(), 0, 20, 0, 0));
        assertThat(service.search(valid).items()).isEmpty();

        // Bordas exatas: size=1, size=100, window=31d
        AuditSearchCriteria edge1 = new AuditSearchCriteria(null, null, null, null, null, null, null, now.minus(Duration.ofDays(31)), now, 0, 1);
        when(repo.search(edge1)).thenReturn(new AuditPage(List.of(), 0, 1, 0, 0));
        assertThat(service.search(edge1).size()).isEqualTo(1);
        AuditSearchCriteria edge100 = new AuditSearchCriteria(null, null, null, null, null, null, null, null, null, 0, 100);
        when(repo.search(edge100)).thenReturn(new AuditPage(List.of(), 0, 100, 0, 0));
        assertThat(service.search(edge100).size()).isEqualTo(100);

        assertThatThrownBy(() -> service.getByDecisionId(" ")).isInstanceOf(InvalidAuditQueryException.class);
        when(repo.findByDecisionId("missing")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getByDecisionId("missing")).isInstanceOf(AuditRecordNotFoundException.class);

        DecisionAuditEntry found = new DecisionAuditEntry(
            "dec-ok", "c", "NATIVE", "credito", 1, "CHAMPION", "p", true, "r1", false, 1.0, Map.of(), Map.of(), List.of(), now, now
        );
        when(repo.findByDecisionId("dec-ok")).thenReturn(Optional.of(found));
        assertThat(service.getByDecisionId(" dec-ok ").decisionId()).isEqualTo("dec-ok");

        when(repo.findRecentSamples("NATIVE", "credito", 1)).thenReturn(List.of(found));
        when(repo.findRecentSamples("NATIVE", "credito", 50_000)).thenReturn(List.of(found));
        assertThat(service.findRecentSamples("NATIVE", "credito", 0)).hasSize(1);
        assertThat(service.findRecentSamples("NATIVE", "credito", 99_999)).hasSize(1);
    }
}
