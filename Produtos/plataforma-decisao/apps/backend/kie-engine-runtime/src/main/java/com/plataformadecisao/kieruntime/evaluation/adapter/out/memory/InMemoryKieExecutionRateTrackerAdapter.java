package com.plataformadecisao.kieruntime.evaluation.adapter.out.memory;

import com.plataformadecisao.core.observability.SlidingWindowCounter;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.KieExecutionRateTrackerPort;
import java.time.Clock;
import org.springframework.stereotype.Component;

/**
 * Adaptador em memória baseado em {@link SlidingWindowCounter} (60s) com custo O(1) e lock-free (RN-017).
 */
@Component
public class InMemoryKieExecutionRateTrackerAdapter implements KieExecutionRateTrackerPort {

    private final SlidingWindowCounter counter;

    public InMemoryKieExecutionRateTrackerAdapter(Clock clock) {
        this.counter = new SlidingWindowCounter(SlidingWindowCounter.DEFAULT_WINDOW_SECONDS, clock);
    }

    @Override
    public void recordExecution() {
        counter.record();
    }

    @Override
    public long countExecutionsLastMinute() {
        return counter.countLastMinute();
    }
}
