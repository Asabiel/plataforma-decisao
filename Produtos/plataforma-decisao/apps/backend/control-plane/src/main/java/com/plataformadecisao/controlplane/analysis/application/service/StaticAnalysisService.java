package com.plataformadecisao.controlplane.analysis.application.service;

import com.plataformadecisao.controlplane.analysis.domain.exception.StaticAnalysisBlockedException;
import com.plataformadecisao.controlplane.analysis.domain.port.in.AnalyzeDraftUseCase;
import com.plataformadecisao.controlplane.analysis.domain.port.out.KieDmnStaticAnalyzerPort;
import com.plataformadecisao.controlplane.analysis.domain.port.out.StaticAnalysisMetricsPort;
import com.plataformadecisao.controlplane.engine.domain.exception.EngineNotFoundException;
import com.plataformadecisao.controlplane.engine.domain.model.DecisionEngine;
import com.plataformadecisao.controlplane.engine.domain.port.out.EngineRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnDraftNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnDraft;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnDraftRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieEngineRepositoryPort;
import com.plataformadecisao.controlplane.ruleset.domain.exception.RuleDraftNotFoundException;
import com.plataformadecisao.controlplane.ruleset.domain.model.RuleDraft;
import com.plataformadecisao.controlplane.ruleset.domain.port.out.RuleDraftRepositoryPort;
import com.plataformadecisao.core.analysis.AnalysisSeverity;
import com.plataformadecisao.core.analysis.DecisionTableStaticAnalyzer;
import com.plataformadecisao.core.analysis.RuleAnalysisFinding;
import com.plataformadecisao.core.analysis.StaticAnalysisReport;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.rule.DecisionTableDefinition;
import com.plataformadecisao.core.rule.RuleContractValidator;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Orquestra análise estática sob demanda e verificação de bloqueio na publicação (US-019, RN-020).
 */
public class StaticAnalysisService implements AnalyzeDraftUseCase {

    private final EngineRepositoryPort engineRepository;
    private final RuleDraftRepositoryPort draftRepository;
    private final KieEngineRepositoryPort kieEngineRepository;
    private final KieDmnDraftRepositoryPort kieDraftRepository;
    private final KieDmnStaticAnalyzerPort kieStaticAnalyzer;
    private final StaticAnalysisMetricsPort metricsPort;
    private final Clock clock;

    public StaticAnalysisService(
        EngineRepositoryPort engineRepository,
        RuleDraftRepositoryPort draftRepository,
        KieEngineRepositoryPort kieEngineRepository,
        KieDmnDraftRepositoryPort kieDraftRepository,
        KieDmnStaticAnalyzerPort kieStaticAnalyzer,
        StaticAnalysisMetricsPort metricsPort,
        Clock clock
    ) {
        this.engineRepository = Objects.requireNonNull(engineRepository);
        this.draftRepository = Objects.requireNonNull(draftRepository);
        this.kieEngineRepository = Objects.requireNonNull(kieEngineRepository);
        this.kieDraftRepository = Objects.requireNonNull(kieDraftRepository);
        this.kieStaticAnalyzer = Objects.requireNonNull(kieStaticAnalyzer);
        this.metricsPort = Objects.requireNonNull(metricsPort);
        this.clock = Objects.requireNonNull(clock);
    }

    @Override
    public StaticAnalysisReport analyzeNativeDraft(String engineKey, DecisionTableDefinition tableOverride) {
        EngineKey key = new EngineKey(engineKey);
        DecisionEngine engine = engineRepository.findByEngineKey(key)
            .orElseThrow(() -> new EngineNotFoundException(key.value()));

        DecisionTableDefinition table;
        Integer draftVersion;
        if (tableOverride != null) {
            table = RuleContractValidator.validateAndNormalize(tableOverride, engine.contract());
            draftVersion = draftRepository.findByEngineKey(key)
                .map(d -> d.version() == null ? null : d.version().intValue())
                .orElse(null);
        } else {
            RuleDraft draft = draftRepository.findByEngineKey(key)
                .orElseThrow(() -> new RuleDraftNotFoundException(key.value()));
            table = RuleContractValidator.validateAndNormalize(draft.ruleDefinition(), engine.contract());
            draftVersion = draft.version() == null ? null : draft.version().intValue();
        }
        return runNative(engine, table, draftVersion);
    }

    public StaticAnalysisReport analyzeAndEnforceNative(
        DecisionEngine engine,
        DecisionTableDefinition validatedTable,
        Integer draftVersion
    ) {
        StaticAnalysisReport report = runNative(engine, validatedTable, draftVersion);
        if (engine.policies().staticAnalysisPolicy().blockOnErrors() && report.hasErrors()) {
            throw new StaticAnalysisBlockedException(engine.engineKey().value(), onlyErrors(report));
        }
        return report;
    }

    @Override
    public StaticAnalysisReport analyzeKieDraft(String engineKey, String dmnXmlOverride) {
        EngineKey key = new EngineKey(engineKey);
        kieEngineRepository.findByEngineKey(key)
            .orElseThrow(() -> new KieEngineNotFoundException(key.value()));

        String xml;
        Integer draftVersion;
        if (dmnXmlOverride != null && !dmnXmlOverride.isBlank()) {
            xml = dmnXmlOverride;
            draftVersion = kieDraftRepository.findByEngineKey(key)
                .map(d -> d.version() == null ? null : d.version().intValue())
                .orElse(null);
        } else {
            KieDmnDraft draft = kieDraftRepository.findByEngineKey(key)
                .orElseThrow(() -> new KieDmnDraftNotFoundException(key.value()));
            xml = draft.dmnXml();
            draftVersion = draft.version() == null ? null : draft.version().intValue();
        }
        return runKie(xml, draftVersion);
    }

    public StaticAnalysisReport analyzeAndEnforceKie(
        String engineKey,
        boolean blockOnErrors,
        String dmnXml,
        Integer draftVersion
    ) {
        StaticAnalysisReport report = runKie(dmnXml, draftVersion);
        if (blockOnErrors && report.hasErrors()) {
            throw new StaticAnalysisBlockedException(engineKey, onlyErrors(report));
        }
        return report;
    }

    private StaticAnalysisReport runNative(
        DecisionEngine engine,
        DecisionTableDefinition table,
        Integer draftVersion
    ) {
        long start = System.nanoTime();
        StaticAnalysisReport report = DecisionTableStaticAnalyzer.analyze(
            engine.contract(),
            table,
            draftVersion,
            Instant.now(clock)
        );
        metricsPort.recordAnalysis(report, System.nanoTime() - start);
        return report;
    }

    private StaticAnalysisReport runKie(String dmnXml, Integer draftVersion) {
        long start = System.nanoTime();
        StaticAnalysisReport report = kieStaticAnalyzer.analyze(dmnXml, draftVersion, Instant.now(clock));
        metricsPort.recordAnalysis(report, System.nanoTime() - start);
        return report;
    }

    private static List<RuleAnalysisFinding> onlyErrors(StaticAnalysisReport report) {
        return report.findings().stream()
            .filter(f -> f.severity() == AnalysisSeverity.ERROR)
            .toList();
    }
}
