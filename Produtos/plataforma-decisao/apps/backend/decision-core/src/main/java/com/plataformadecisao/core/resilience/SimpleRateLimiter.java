package com.plataformadecisao.core.resilience;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * Limitador de taxa por janela fixa em memória (thread-safe).
 */
public final class SimpleRateLimiter {

    private final int maxRequests;
    private final Duration window;
    private final Clock clock;

    private Instant windowStart;
    private int used;

    public SimpleRateLimiter(int maxRequests, Duration window) {
        this(maxRequests, window, Clock.systemUTC());
    }

    public SimpleRateLimiter(int maxRequests, Duration window, Clock clock) {
        if (maxRequests < 1) {
            throw new IllegalArgumentException("maxRequests deve ser >= 1");
        }
        Objects.requireNonNull(window, "window é obrigatória");
        if (window.isZero() || window.isNegative()) {
            throw new IllegalArgumentException("window deve ser positiva");
        }
        this.maxRequests = maxRequests;
        this.window = window;
        this.clock = Objects.requireNonNull(clock, "clock é obrigatório");
        this.windowStart = clock.instant();
        this.used = 0;
    }

    public synchronized boolean tryAcquire() {
        rollWindowIfNeeded(clock.instant());
        if (used >= maxRequests) {
            return false;
        }
        used++;
        return true;
    }

    public synchronized int getRemaining() {
        rollWindowIfNeeded(clock.instant());
        return Math.max(0, maxRequests - used);
    }

    public int getLimit() {
        return maxRequests;
    }

    private void rollWindowIfNeeded(Instant now) {
        if (!now.isBefore(windowStart.plus(window))) {
            windowStart = now;
            used = 0;
        }
    }
}
