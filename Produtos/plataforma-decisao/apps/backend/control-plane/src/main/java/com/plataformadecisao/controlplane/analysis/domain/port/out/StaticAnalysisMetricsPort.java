package com.plataformadecisao.controlplane.analysis.domain.port.out;

import com.plataformadecisao.core.analysis.StaticAnalysisReport;

/**
 * Porta de saída para registro de métricas da análise estática (US-019).
 */
public interface StaticAnalysisMetricsPort {

    void recordAnalysis(StaticAnalysisReport report, long durationNanos);
}
