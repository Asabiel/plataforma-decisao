package com.plataformadecisao.controlplane.audit.domain.port.out;

import com.plataformadecisao.controlplane.audit.domain.model.AuditPage;
import com.plataformadecisao.controlplane.audit.domain.model.AuditSearchCriteria;
import com.plataformadecisao.controlplane.audit.domain.model.DecisionAuditEntry;
import java.util.List;
import java.util.Optional;

public interface DecisionAuditRepositoryPort {
    boolean saveIfAbsent(DecisionAuditEntry entry);
    Optional<DecisionAuditEntry> findByDecisionId(String decisionId);
    AuditPage search(AuditSearchCriteria criteria);
    List<DecisionAuditEntry> findRecentSamples(String engineType, String engineKey, int limit);
}
