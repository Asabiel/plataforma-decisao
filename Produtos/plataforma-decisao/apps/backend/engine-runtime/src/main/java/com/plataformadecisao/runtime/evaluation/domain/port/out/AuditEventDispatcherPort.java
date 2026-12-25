package com.plataformadecisao.runtime.evaluation.domain.port.out;

import com.plataformadecisao.core.audit.DecisionAuditRecord;

/**
 * Dispatcher assíncrono não-bloqueante para trilha de auditoria LGPD (US-024, RN-008, RN-025).
 */
public interface AuditEventDispatcherPort {
    AuditEventDispatcherPort NOOP = record -> {};
    void enqueue(DecisionAuditRecord record);
}
