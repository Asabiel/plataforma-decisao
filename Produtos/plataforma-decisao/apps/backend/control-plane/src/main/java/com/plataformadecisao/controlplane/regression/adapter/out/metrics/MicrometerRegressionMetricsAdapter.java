package com.plataformadecisao.controlplane.regression.adapter.out.metrics;

import com.plataformadecisao.controlplane.regression.domain.model.TestSuiteRun;
import com.plataformadecisao.controlplane.regression.domain.port.out.RegressionMetricsPort;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Component;

@Component
public class MicrometerRegressionMetricsAdapter implements RegressionMetricsPort {

    private final MeterRegistry meterRegistry;

    public MicrometerRegressionMetricsAdapter(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    @Override
    public void recordRun(TestSuiteRun run) {
        meterRegistry.counter(
            "plataforma_decisao_regression_runs_total",
            "engineType", run.engineType(),
            "status", run.status()
        ).increment();

        Timer.builder("plataforma_decisao_regression_duration_seconds")
            .tag("engineType", run.engineType())
            .register(meterRegistry)
            .record(Math.max(0L, run.durationMs()), TimeUnit.MILLISECONDS);
    }
}
