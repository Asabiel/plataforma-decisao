package com.plataformadecisao.controlplane.topology.domain.model;

/**
 * Ciclo de vida reportado no evento de heartbeat (RN-018).
 * Eventos legados sem {@code lifecycleState} assumem {@link #RUNNING}.
 */
public enum HeartbeatLifecycleState {
    RUNNING,
    SHUTDOWN;

    public static HeartbeatLifecycleState fromRawOrDefault(String raw) {
        if (raw == null || raw.isBlank()) {
            return RUNNING;
        }
        return HeartbeatLifecycleState.valueOf(raw.trim().toUpperCase());
    }
}
