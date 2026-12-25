package com.plataformadecisao.controlplane.audit.domain.port.out;

public interface AuditMetricsPort {
    AuditMetricsPort NOOP = (engineType, outcome) -> {};
    void recordIngested(String engineType, String outcome);
}
