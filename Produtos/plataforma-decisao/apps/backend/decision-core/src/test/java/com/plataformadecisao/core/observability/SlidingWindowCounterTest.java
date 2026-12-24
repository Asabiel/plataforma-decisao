package com.plataformadecisao.core.observability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class SlidingWindowCounterTest {

    @Test
    void deveValidarParametrosDoConstrutor() {
        assertThrows(IllegalArgumentException.class, () -> new SlidingWindowCounter(0, Clock.systemUTC()));
        assertThrows(NullPointerException.class, () -> new SlidingWindowCounter(60, null));
    }

    @Test
    void deveContabilizarExecucoesNaJanelaMovelEDecairApos60Segundos() {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-24T20:00:00Z"));
        SlidingWindowCounter counter = new SlidingWindowCounter(clock);
        assertEquals(60, counter.windowSeconds());
        assertEquals(0L, counter.countLastMinute());

        for (int i = 0; i < 25; i++) {
            counter.record();
        }
        assertEquals(25L, counter.countLastMinute());

        clock.advance(Duration.ofSeconds(59));
        assertEquals(25L, counter.countLastMinute());

        counter.record();
        assertEquals(26L, counter.countLastWindow());

        clock.advance(Duration.ofSeconds(1));
        // Apenas o evento do segundo +59 permanece dentro da janela [t+1..t+60]
        assertEquals(1L, counter.countLastMinute());

        clock.advance(Duration.ofSeconds(60));
        assertEquals(0L, counter.countLastMinute());
    }

    @Test
    void deveSobrescreverBucketAntigoAposSaltoTemporal() {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-24T20:00:00Z"));
        SlidingWindowCounter counter = new SlidingWindowCounter(10, clock);

        counter.record();
        counter.record();
        assertEquals(2L, counter.countLastWindow());

        clock.advance(Duration.ofSeconds(10));
        assertEquals(0L, counter.countLastWindow());

        counter.record();
        assertEquals(1L, counter.countLastWindow());

        clock.advance(Duration.ofSeconds(120));
        assertEquals(0L, counter.countLastWindow());
        counter.record();
        assertEquals(1L, counter.countLastWindow());
    }

    @Test
    void deveSerThreadSafeSobConcorrencia() throws Exception {
        Clock clock = Clock.fixed(Instant.parse("2026-12-24T20:00:00Z"), ZoneOffset.UTC);
        SlidingWindowCounter counter = new SlidingWindowCounter(clock);
        int threads = 8;
        int incrementsPerThread = 500;

        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Callable<Void>> tasks = new ArrayList<>();
            for (int t = 0; t < threads; t++) {
                tasks.add(() -> {
                    for (int i = 0; i < incrementsPerThread; i++) {
                        counter.record();
                    }
                    return null;
                });
            }
            executor.invokeAll(tasks);
        }

        assertEquals((long) threads * incrementsPerThread, counter.countLastMinute());
    }

    private static final class MutableClock extends Clock {
        private final AtomicReference<Instant> current;

        private MutableClock(Instant initial) {
            this.current = new AtomicReference<>(initial);
        }

        void advance(Duration duration) {
            current.updateAndGet(now -> now.plus(duration));
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current.get();
        }
    }
}
