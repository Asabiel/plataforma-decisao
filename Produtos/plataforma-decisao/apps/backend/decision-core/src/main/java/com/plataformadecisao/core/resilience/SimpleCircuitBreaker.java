package com.plataformadecisao.core.resilience;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * Circuit breaker leve em memória para isolamento por motor ou conector.
 */
public final class SimpleCircuitBreaker {

    public enum State {
        CLOSED,
        OPEN,
        HALF_OPEN
    }

    private final int failureThreshold;
    private final Duration openDuration;
    private final int halfOpenMaxCalls;
    private final Clock clock;

    private State state = State.CLOSED;
    private int failureCount = 0;
    private int halfOpenCallsInFlight = 0;
    private int halfOpenSuccesses = 0;
    private Instant openedAt;

    public SimpleCircuitBreaker(int failureThreshold, Duration openDuration, int halfOpenMaxCalls) {
        this(failureThreshold, openDuration, halfOpenMaxCalls, Clock.systemUTC());
    }

    public SimpleCircuitBreaker(int failureThreshold, Duration openDuration, int halfOpenMaxCalls, Clock clock) {
        if (failureThreshold < 1) {
            throw new IllegalArgumentException("failureThreshold deve ser >= 1");
        }
        Objects.requireNonNull(openDuration, "openDuration é obrigatório");
        if (openDuration.isZero() || openDuration.isNegative()) {
            throw new IllegalArgumentException("openDuration deve ser positivo");
        }
        if (halfOpenMaxCalls < 1) {
            throw new IllegalArgumentException("halfOpenMaxCalls deve ser >= 1");
        }
        this.failureThreshold = failureThreshold;
        this.openDuration = openDuration;
        this.halfOpenMaxCalls = halfOpenMaxCalls;
        this.clock = Objects.requireNonNull(clock, "clock é obrigatório");
    }

    public synchronized boolean allowRequest() {
        Instant now = clock.instant();
        if (state == State.OPEN) {
            if (openedAt != null && !now.isBefore(openedAt.plus(openDuration))) {
                state = State.HALF_OPEN;
                halfOpenCallsInFlight = 1;
                halfOpenSuccesses = 0;
                return true;
            }
            return false;
        }
        if (state == State.HALF_OPEN) {
            if (halfOpenCallsInFlight < halfOpenMaxCalls) {
                halfOpenCallsInFlight++;
                return true;
            }
            return false;
        }
        return true;
    }

    public synchronized void recordSuccess() {
        if (state == State.HALF_OPEN) {
            halfOpenSuccesses++;
            if (halfOpenSuccesses >= halfOpenMaxCalls) {
                reset();
            }
            return;
        }
        failureCount = 0;
    }

    public synchronized void recordFailure() {
        if (state == State.HALF_OPEN) {
            tripOpen();
            return;
        }
        failureCount++;
        if (failureCount >= failureThreshold) {
            tripOpen();
        }
    }

    public synchronized State getState() {
        if (state == State.OPEN && openedAt != null && !clock.instant().isBefore(openedAt.plus(openDuration))) {
            return State.HALF_OPEN;
        }
        return state;
    }

    public synchronized int getFailureCount() {
        return failureCount;
    }

    public synchronized void reset() {
        state = State.CLOSED;
        failureCount = 0;
        halfOpenCallsInFlight = 0;
        halfOpenSuccesses = 0;
        openedAt = null;
    }

    private void tripOpen() {
        state = State.OPEN;
        openedAt = clock.instant();
        halfOpenCallsInFlight = 0;
        halfOpenSuccesses = 0;
    }
}
