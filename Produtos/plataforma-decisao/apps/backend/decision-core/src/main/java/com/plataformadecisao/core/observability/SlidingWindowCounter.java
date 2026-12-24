package com.plataformadecisao.core.observability;

import java.time.Clock;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;

/**
 * Contador em janela móvel baseado em ring buffer circular de buckets de 1 segundo.
 * Custo O(1) e lock-free no caminho quente (exceto na virada de segundo de cada bucket),
 * com alocação fixa de memória e seguro sob alta concorrência de Virtual Threads (RN-017).
 */
public final class SlidingWindowCounter {

    public static final int DEFAULT_WINDOW_SECONDS = 60;

    private final int windowSeconds;
    private final Clock clock;
    private final Bucket[] buckets;

    public SlidingWindowCounter(Clock clock) {
        this(DEFAULT_WINDOW_SECONDS, clock);
    }

    public SlidingWindowCounter(int windowSeconds, Clock clock) {
        if (windowSeconds < 1) {
            throw new IllegalArgumentException("windowSeconds deve ser >= 1.");
        }
        this.windowSeconds = windowSeconds;
        this.clock = Objects.requireNonNull(clock, "O Clock é obrigatório.");
        this.buckets = new Bucket[windowSeconds];
        for (int i = 0; i < windowSeconds; i++) {
            this.buckets[i] = new Bucket();
        }
    }

    public int windowSeconds() {
        return windowSeconds;
    }

    public void record() {
        long nowSecond = clock.instant().getEpochSecond();
        int index = Math.floorMod(nowSecond, windowSeconds);
        buckets[index].increment(nowSecond);
    }

    public long countLastWindow() {
        long nowSecond = clock.instant().getEpochSecond();
        long minSecond = nowSecond - windowSeconds + 1L;
        long total = 0L;
        for (Bucket bucket : buckets) {
            total += bucket.readIfWithin(minSecond, nowSecond);
        }
        return total;
    }

    public long countLastMinute() {
        return countLastWindow();
    }

    private static final class Bucket {

        private final AtomicLong epochSecond = new AtomicLong(Long.MIN_VALUE);
        private final LongAdder count = new LongAdder();

        void increment(long currentSecond) {
            if (epochSecond.get() == currentSecond) {
                count.increment();
                return;
            }
            synchronized (this) {
                if (epochSecond.get() != currentSecond) {
                    count.reset();
                    epochSecond.set(currentSecond);
                }
                count.increment();
            }
        }

        long readIfWithin(long minSecond, long maxSecond) {
            long stored = epochSecond.get();
            if (stored < minSecond || stored > maxSecond) {
                return 0L;
            }
            long value = count.sum();
            return epochSecond.get() == stored ? value : 0L;
        }
    }
}
