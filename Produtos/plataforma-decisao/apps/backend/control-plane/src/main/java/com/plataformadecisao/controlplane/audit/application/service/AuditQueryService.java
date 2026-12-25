package com.plataformadecisao.controlplane.audit.application.service;

import com.plataformadecisao.controlplane.audit.domain.exception.AuditExceptions.AuditRecordNotFoundException;
import com.plataformadecisao.controlplane.audit.domain.exception.AuditExceptions.InvalidAuditQueryException;
import com.plataformadecisao.controlplane.audit.domain.model.AuditPage;
import com.plataformadecisao.controlplane.audit.domain.model.AuditSearchCriteria;
import com.plataformadecisao.controlplane.audit.domain.model.DecisionAuditEntry;
import com.plataformadecisao.controlplane.audit.domain.port.out.DecisionAuditRepositoryPort;
import java.time.Duration;
import java.util.List;
import java.util.Objects;

/**
 * Consultas filtradas da trilha de auditoria e amostragem para backtesting (US-024, US-023).
 */
public class AuditQueryService {

    public static final int MAX_WINDOW_DAYS = 31;
    public static final int MAX_PAGE_SIZE = 100;

    private final DecisionAuditRepositoryPort repository;

    public AuditQueryService(DecisionAuditRepositoryPort repository) {
        this.repository = Objects.requireNonNull(repository);
    }

    public AuditPage search(AuditSearchCriteria criteria) {
        Objects.requireNonNull(criteria, "AuditSearchCriteria é obrigatório.");
        if (criteria.page() < 0) {
            throw new InvalidAuditQueryException("page deve ser >= 0.");
        }
        if (criteria.size() < 1 || criteria.size() > MAX_PAGE_SIZE) {
            throw new InvalidAuditQueryException("size deve estar entre 1 e " + MAX_PAGE_SIZE + ".");
        }
        if (criteria.from() != null && criteria.to() != null) {
            if (criteria.from().isAfter(criteria.to())) {
                throw new InvalidAuditQueryException("O parâmetro 'from' não pode ser posterior a 'to'.");
            }
            Duration window = Duration.between(criteria.from(), criteria.to());
            if (window.compareTo(Duration.ofDays(MAX_WINDOW_DAYS)) > 0) {
                throw new InvalidAuditQueryException("A janela de busca não pode exceder " + MAX_WINDOW_DAYS + " dias.");
            }
        }
        return repository.search(criteria);
    }

    public DecisionAuditEntry getByDecisionId(String decisionId) {
        if (decisionId == null || decisionId.isBlank()) {
            throw new InvalidAuditQueryException("decisionId é obrigatório.");
        }
        return repository.findByDecisionId(decisionId.trim())
            .orElseThrow(() -> new AuditRecordNotFoundException(decisionId.trim()));
    }

    public List<DecisionAuditEntry> findRecentSamples(String engineType, String engineKey, int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 50_000));
        return repository.findRecentSamples(engineType, engineKey, safeLimit);
    }
}
