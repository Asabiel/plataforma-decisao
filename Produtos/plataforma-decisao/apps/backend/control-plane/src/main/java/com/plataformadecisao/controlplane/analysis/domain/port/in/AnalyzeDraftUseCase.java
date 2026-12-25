package com.plataformadecisao.controlplane.analysis.domain.port.in;

import com.plataformadecisao.core.analysis.StaticAnalysisReport;
import com.plataformadecisao.core.rule.DecisionTableDefinition;

/**
 * Porta de entrada para execução de análise estática de rascunhos NATIVE e APACHE_KIE_DMN (US-019, RN-020).
 */
public interface AnalyzeDraftUseCase {

    StaticAnalysisReport analyzeNativeDraft(String engineKey, DecisionTableDefinition tableOverride);

    StaticAnalysisReport analyzeKieDraft(String engineKey, String dmnXmlOverride);
}
