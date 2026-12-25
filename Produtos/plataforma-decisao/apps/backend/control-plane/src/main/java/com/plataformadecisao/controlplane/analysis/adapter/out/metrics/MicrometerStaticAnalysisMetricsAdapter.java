package com.plataformadecisao.controlplane.analysis.adapter.out.metrics;

import com.plataformadecisao.controlplane.analysis.domain.port.out.StaticAnalysisMetricsPort;
import com.plataformadecisao.core.analysis.RuleAnalysisFinding;
import com.plataformadecisao.core.analysis.StaticAnalysisReport;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Component;

/**
 * Publica métricas Micrometer da análise estática (US-019).
 */
@Component
public class MicrometerStaticAnalysisMetricsAdapter implements StaticAnalysisMetricsPort {

    private final MeterRegistry meterRegistry;

    public MicrometerStaticAnalysisMetricsAdapter(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    @Override
    public void recordAnalysis(StaticAnalysisReport report, long durationNanos) {
        Timer.builder("plataforma_decisao_static_analysis_duration_seconds")
            .description("Duração da análise estática de regras")
            .tag("engineType", report.engineType())
            .register(meterRegistry)
            .record(Math.max(0L, durationNanos), TimeUnit.NANOSECONDS);

        for (RuleAnalysisFinding finding : report.findings()) {
            meterRegistry.counter(
                "plataforma_decisao_static_analysis_findings_total",
                "engineType", report.engineType(),
                "severity", finding.severity().name(),
                "findingType", finding.findingType().name()
            ).increment();
        }
    }
}
