package com.plataformadecisao.controlplane.analytics.domain.model;

import java.time.Duration;

public enum AnalyticsWindow {
    ONE_HOUR("1h", Duration.ofHours(1)),
    TWENTY_FOUR_HOURS("24h", Duration.ofHours(24)),
    SEVEN_DAYS("7d", Duration.ofDays(7)),
    THIRTY_DAYS("30d", Duration.ofDays(30));

    private final String code;
    private final Duration duration;

    AnalyticsWindow(String code, Duration duration) {
        this.code = code;
        this.duration = duration;
    }

    public String getCode() {
        return code;
    }

    public Duration getDuration() {
        return duration;
    }

    public static AnalyticsWindow parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return TWENTY_FOUR_HOURS;
        }
        String normalized = raw.trim().toLowerCase();
        for (AnalyticsWindow w : values()) {
            if (w.code.equals(normalized) || w.name().equalsIgnoreCase(normalized)) {
                return w;
            }
        }
        throw new IllegalArgumentException("Janela inválida: '" + raw + "'. Use 1h, 24h, 7d ou 30d.");
    }
}
