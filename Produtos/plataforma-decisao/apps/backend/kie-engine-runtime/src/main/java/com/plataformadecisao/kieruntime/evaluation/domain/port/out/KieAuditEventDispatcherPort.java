package com.plataformadecisao.kieruntime.evaluation.domain.port.out;

import com.plataformadecisao.core.audit.DecisionAuditRecord;

public interface KieAuditEventDispatcherPort {
    KieAuditEventDispatcherPort NOOP = record -> {};
    void enqueue(DecisionAuditRecord record);
}
