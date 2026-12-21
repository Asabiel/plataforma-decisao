package com.plataformadecisao.controlplane.topology.domain.model;

/**
 * Discriminador de tecnologia do motor na topologia para evitar colisões entre domínios (RN-013, RN-016).
 */
public enum TopologyEngineType {
    NATIVE,
    APACHE_KIE_DMN;

    /**
     * Converte o valor bruto recebido via evento/documento aplicando {@link #NATIVE} quando nulo ou em branco
     * para retrocompatibilidade com instâncias e documentos legados da {@code US-006}.
     */
    public static TopologyEngineType fromRawOrDefault(String raw) {
        if (raw == null || raw.isBlank()) {
            return NATIVE;
        }
        String normalized = raw.trim().toUpperCase();
        return switch (normalized) {
            case "NATIVE" -> NATIVE;
            case "APACHE_KIE_DMN" -> APACHE_KIE_DMN;
            default -> throw new IllegalArgumentException(
                "engineType inválido na topologia: '%s'. Valores aceitos: NATIVE, APACHE_KIE_DMN.".formatted(raw)
            );
        };
    }
}
