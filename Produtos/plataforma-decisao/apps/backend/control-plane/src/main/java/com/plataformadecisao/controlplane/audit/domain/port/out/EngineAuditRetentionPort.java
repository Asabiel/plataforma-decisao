package com.plataformadecisao.controlplane.audit.domain.port.out;

public interface EngineAuditRetentionPort {
    int resolveRetentionDays(String engineType, String engineKey);
}
