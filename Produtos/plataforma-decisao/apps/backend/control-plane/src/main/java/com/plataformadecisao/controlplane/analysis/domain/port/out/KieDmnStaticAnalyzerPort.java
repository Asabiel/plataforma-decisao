package com.plataformadecisao.controlplane.analysis.domain.port.out;

import com.plataformadecisao.core.analysis.StaticAnalysisReport;
import java.time.Instant;

/**
 * Porta de saída para análise estática de tabelas de decisão em modelos Apache KIE DMN (US-019, RN-020).
 */
public interface KieDmnStaticAnalyzerPort {

    StaticAnalysisReport analyze(String dmnXml, Integer draftVersion, Instant analyzedAt);
}
