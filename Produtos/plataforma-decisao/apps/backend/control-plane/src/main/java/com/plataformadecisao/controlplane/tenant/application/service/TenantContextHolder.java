package com.plataformadecisao.controlplane.tenant.application.service;

import com.plataformadecisao.core.tenant.TenantId;

/**
 * Contexto por thread do tenant lógico ativo (default {@code "default"}) (US-030, RN-031).
 */
public final class TenantContextHolder {

    private static final ThreadLocal<TenantId> CURRENT = new ThreadLocal<>();

    private TenantContextHolder() {
    }

    public static TenantId current() {
        TenantId id = CURRENT.get();
        return id == null ? TenantId.DEFAULT : id;
    }

    public static String currentId() {
        return current().value();
    }

    public static boolean isDefault() {
        return TenantId.DEFAULT.equals(current());
    }

    public static void set(TenantId tenantId) {
        if (tenantId == null) {
            CURRENT.remove();
        } else {
            CURRENT.set(tenantId);
        }
    }

    public static void clear() {
        CURRENT.remove();
    }
}
