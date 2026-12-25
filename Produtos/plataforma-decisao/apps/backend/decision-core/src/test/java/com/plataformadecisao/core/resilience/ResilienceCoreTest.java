package com.plataformadecisao.core.resilience;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ResilienceCoreTest {

    private static final class MutableClock extends Clock {
        private Instant current;

        MutableClock(Instant start) {
            this.current = start;
        }

        void advance(Duration duration) {
            current = current.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current;
        }
    }

    @Test
    void circuitBreakerTransitionsClosedOpenHalfOpenAndReset() {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-25T10:00:00Z"));
        SimpleCircuitBreaker cb = new SimpleCircuitBreaker(2, Duration.ofSeconds(10), 2, clock);

        assertThat(cb.getState()).isEqualTo(SimpleCircuitBreaker.State.CLOSED);
        assertThat(cb.allowRequest()).isTrue();

        cb.recordFailure();
        assertThat(cb.getFailureCount()).isEqualTo(1);
        assertThat(cb.getState()).isEqualTo(SimpleCircuitBreaker.State.CLOSED);

        cb.recordSuccess();
        assertThat(cb.getFailureCount()).isZero();

        cb.recordFailure();
        cb.recordFailure();
        assertThat(cb.getState()).isEqualTo(SimpleCircuitBreaker.State.OPEN);
        assertThat(cb.allowRequest()).isFalse();

        clock.advance(Duration.ofSeconds(9));
        assertThat(cb.allowRequest()).isFalse();
        assertThat(cb.getState()).isEqualTo(SimpleCircuitBreaker.State.OPEN);

        clock.advance(Duration.ofSeconds(1));
        assertThat(cb.getState()).isEqualTo(SimpleCircuitBreaker.State.HALF_OPEN);
        assertThat(cb.allowRequest()).isTrue();
        assertThat(cb.allowRequest()).isTrue();
        assertThat(cb.allowRequest()).isFalse();

        cb.recordSuccess();
        assertThat(cb.getState()).isEqualTo(SimpleCircuitBreaker.State.HALF_OPEN);
        cb.recordSuccess();
        assertThat(cb.getState()).isEqualTo(SimpleCircuitBreaker.State.CLOSED);
        assertThat(cb.getFailureCount()).isZero();

        // Trip again and fail in HALF_OPEN -> returns to OPEN
        cb.recordFailure();
        cb.recordFailure();
        clock.advance(Duration.ofSeconds(10));
        assertThat(cb.allowRequest()).isTrue();
        cb.recordFailure();
        assertThat(cb.getState()).isEqualTo(SimpleCircuitBreaker.State.OPEN);

        cb.reset();
        assertThat(cb.getState()).isEqualTo(SimpleCircuitBreaker.State.CLOSED);
        assertThat(cb.allowRequest()).isTrue();
    }

    @Test
    void circuitBreakerValidatesArguments() {
        assertThatThrownBy(() -> new SimpleCircuitBreaker(0, Duration.ofSeconds(1), 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SimpleCircuitBreaker(1, Duration.ZERO, 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SimpleCircuitBreaker(1, Duration.ofSeconds(-1), 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SimpleCircuitBreaker(1, Duration.ofSeconds(1), 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(new SimpleCircuitBreaker(1, Duration.ofSeconds(1), 1).allowRequest()).isTrue();
    }

    @Test
    void rateLimiterAllowsUpToLimitAndResetsOnNextWindow() {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-25T10:00:00Z"));
        SimpleRateLimiter limiter = new SimpleRateLimiter(2, Duration.ofSeconds(5), clock);

        assertThat(limiter.getLimit()).isEqualTo(2);
        assertThat(limiter.getRemaining()).isEqualTo(2);
        assertThat(limiter.tryAcquire()).isTrue();
        assertThat(limiter.getRemaining()).isEqualTo(1);
        assertThat(limiter.tryAcquire()).isTrue();
        assertThat(limiter.getRemaining()).isZero();
        assertThat(limiter.tryAcquire()).isFalse();

        clock.advance(Duration.ofSeconds(4));
        assertThat(limiter.tryAcquire()).isFalse();

        clock.advance(Duration.ofSeconds(1));
        assertThat(limiter.getRemaining()).isEqualTo(2);
        assertThat(limiter.tryAcquire()).isTrue();
        assertThat(limiter.getRemaining()).isEqualTo(1);
    }

    @Test
    void rateLimiterValidatesArguments() {
        assertThatThrownBy(() -> new SimpleRateLimiter(0, Duration.ofSeconds(1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SimpleRateLimiter(1, Duration.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SimpleRateLimiter(1, Duration.ofSeconds(-2)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(new SimpleRateLimiter(1, Duration.ofSeconds(1)).tryAcquire()).isTrue();
    }

    @Test
    void boundedTtlCacheEvictsExpiredAndLruAndSupportsDedup() {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-25T10:00:00Z"));
        BoundedTtlCache<String, String> cache = new BoundedTtlCache<>(2, Duration.ofSeconds(10), clock);

        assertThat(cache.get("missing")).isEmpty();
        cache.put("a", "1");
        cache.put("b", "2");
        assertThat(cache.size()).isEqualTo(2);

        // Touch "a" so "b" is LRU
        assertThat(cache.get("a")).contains("1");
        cache.put("c", "3");
        assertThat(cache.get("b")).isEmpty();
        assertThat(cache.get("a")).contains("1");
        assertThat(cache.get("c")).contains("3");

        // Zero TTL removes entry
        cache.put("a", "new", Duration.ZERO);
        assertThat(cache.get("a")).isEmpty();

        // Expiry
        clock.advance(Duration.ofSeconds(10));
        assertThat(cache.get("c")).isEmpty();
        assertThat(cache.size()).isZero();

        // Dedup helper
        assertThat(cache.putIfAbsentValid("evt-1", "ok")).isTrue();
        assertThat(cache.putIfAbsentValid("evt-1", "ok")).isFalse();
        clock.advance(Duration.ofSeconds(10));
        assertThat(cache.putIfAbsentValid("evt-1", "ok")).isTrue();

        cache.invalidate("evt-1");
        assertThat(cache.get("evt-1")).isEmpty();
        cache.put("x", "1");
        cache.invalidateAll();
        assertThat(cache.size()).isZero();
    }

    @Test
    void boundedTtlCacheZeroDefaultTtlAndValidation() {
        BoundedTtlCache<String, String> zeroCache = new BoundedTtlCache<>(2, Duration.ZERO);
        assertThat(zeroCache.putIfAbsentValid("e1", "v")).isTrue();
        assertThat(zeroCache.get("e1")).isEmpty();

        assertThatThrownBy(() -> new BoundedTtlCache<>(0, Duration.ofSeconds(1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new BoundedTtlCache<>(2, Duration.ofSeconds(-1)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
