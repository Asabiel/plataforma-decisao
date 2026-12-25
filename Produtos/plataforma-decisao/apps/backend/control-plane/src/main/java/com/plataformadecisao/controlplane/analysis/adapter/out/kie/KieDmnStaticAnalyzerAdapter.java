package com.plataformadecisao.controlplane.analysis.adapter.out.kie;

import com.plataformadecisao.controlplane.analysis.domain.port.out.KieDmnStaticAnalyzerPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.DmnModelValidatorPort;
import com.plataformadecisao.core.analysis.AnalysisFindingType;
import com.plataformadecisao.core.analysis.AnalysisSeverity;
import com.plataformadecisao.core.analysis.RuleAnalysisFinding;
import com.plataformadecisao.core.analysis.StaticAnalysisReport;
import java.io.StringReader;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.kie.dmn.api.core.DMNMessage;
import org.kie.dmn.validation.DMNValidator;
import org.kie.dmn.validation.DMNValidatorFactory;
import org.springframework.stereotype.Component;

/**
 * Adaptador de análise estática para modelos DMN via {@code kie-dmn-validation} (US-019, RN-014, RN-020).
 * Sempre executa validação anti-XXE e limite de 512 KB antes de invocar o analisador.
 */
@Component
public class KieDmnStaticAnalyzerAdapter implements KieDmnStaticAnalyzerPort {

    public static final String ENGINE_TYPE_KIE = "APACHE_KIE_DMN";

    private final DmnModelValidatorPort modelValidator;

    public KieDmnStaticAnalyzerAdapter(DmnModelValidatorPort modelValidator) {
        this.modelValidator = modelValidator;
    }

    @Override
    public StaticAnalysisReport analyze(String dmnXml, Integer draftVersion, Instant analyzedAt) {
        // Garante limite UTF-8 <= 512 KB, proteção anti-XXE e compilação estrutural (RN-014)
        modelValidator.validateAndExtractSummary(dmnXml);

        List<RuleAnalysisFinding> findings = new ArrayList<>();
        DMNValidator validator = DMNValidatorFactory.newValidator();
        try {
            List<DMNMessage> messages = validator.validate(
                new StringReader(dmnXml),
                DMNValidator.Validation.ANALYZE_DECISION_TABLE
            );
            if (messages != null) {
                for (DMNMessage msg : messages) {
                    findings.add(mapMessage(msg));
                }
            }
        } catch (RuntimeException ex) {
            findings.add(new RuleAnalysisFinding(
                AnalysisFindingType.ANALYSIS_TRUNCATED,
                AnalysisSeverity.WARNING,
                null,
                null,
                "Análise estática de tabelas DMN interrompida: " + safeMessage(ex.getMessage()),
                "Verifique expressões FEEL complexas ou domínios abertos na tabela de decisão."
            ));
        } finally {
            validator.dispose();
        }

        return StaticAnalysisReport.of(ENGINE_TYPE_KIE, draftVersion, analyzedAt, findings, List.of());
    }

    static RuleAnalysisFinding mapMessage(DMNMessage msg) {
        String text = msg.getText() != null && !msg.getText().isBlank() ? msg.getText() : msg.getMessage();
        String safeText = text == null || text.isBlank() ? "Anomalia detectada na tabela de decisão DMN." : text.trim();
        String upper = safeText.toUpperCase();

        AnalysisFindingType type;
        AnalysisSeverity severity;
        String suggestion;

        if (upper.contains("GAP") || upper.contains("MISSING")) {
            type = AnalysisFindingType.GAP;
            severity = msg.getSeverity() == DMNMessage.Severity.ERROR ? AnalysisSeverity.ERROR : AnalysisSeverity.WARNING;
            suggestion = "Cubra os valores/faixas ausentes ou adicione uma regra padrão.";
        } else if (upper.contains("MASKED") || upper.contains("SUBSUMP")) {
            type = AnalysisFindingType.UNREACHABLE_RULE;
            severity = AnalysisSeverity.ERROR;
            suggestion = "Remova a regra sombreada ou ajuste sua ordem/condição.";
        } else if (upper.contains("OVERLAP")) {
            type = AnalysisFindingType.OVERLAP;
            severity = msg.getSeverity() == DMNMessage.Severity.ERROR ? AnalysisSeverity.ERROR : AnalysisSeverity.WARNING;
            suggestion = "Revise a Hit Policy ou torne as faixas mutuamente exclusivas.";
        } else {
            type = AnalysisFindingType.REDUNDANT_CONDITION;
            severity = msg.getSeverity() == DMNMessage.Severity.ERROR ? AnalysisSeverity.ERROR : AnalysisSeverity.WARNING;
            suggestion = "Revise a tabela de decisão no editor DMN.";
        }

        return new RuleAnalysisFinding(type, severity, msg.getSourceId(), null, safeText, suggestion);
    }

    private static String safeMessage(String raw) {
        return raw == null || raw.isBlank() ? "erro não especificado" : raw.trim();
    }
}
