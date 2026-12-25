package com.plataformadecisao.controlplane.regression.application.service;

import com.plataformadecisao.controlplane.engine.domain.exception.EngineNotFoundException;
import com.plataformadecisao.controlplane.engine.domain.model.DecisionEngine;
import com.plataformadecisao.controlplane.engine.domain.port.out.EngineRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnDraftNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnPublishedSnapshotNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnDraft;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnEvaluationResult;
import com.plataformadecisao.controlplane.kiedmn.domain.model.PublishedKieDmnSnapshot;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnDraftRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnEvaluatorPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieEngineRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KiePublishedSnapshotReaderPort;
import com.plataformadecisao.controlplane.regression.domain.exception.RegressionExceptions.InvalidScenarioException;
import com.plataformadecisao.controlplane.regression.domain.exception.RegressionExceptions.RegressionGateFailedException;
import com.plataformadecisao.controlplane.regression.domain.model.TestScenario;
import com.plataformadecisao.controlplane.regression.domain.model.TestScenarioRunResult;
import com.plataformadecisao.controlplane.regression.domain.model.TestSuiteRun;
import com.plataformadecisao.controlplane.regression.domain.port.out.RegressionMetricsPort;
import com.plataformadecisao.controlplane.regression.domain.port.out.TestScenarioRepositoryPort;
import com.plataformadecisao.controlplane.regression.domain.port.out.TestSuiteRunRepositoryPort;
import com.plataformadecisao.controlplane.ruleset.domain.exception.RuleDraftNotFoundException;
import com.plataformadecisao.controlplane.ruleset.domain.model.RuleDraft;
import com.plataformadecisao.controlplane.ruleset.domain.port.out.RuleDraftRepositoryPort;
import com.plataformadecisao.controlplane.sandbox.domain.exception.PublishedSnapshotNotFoundException;
import com.plataformadecisao.controlplane.sandbox.domain.model.PublishedRuleSnapshot;
import com.plataformadecisao.controlplane.sandbox.domain.port.out.PublishedSnapshotReaderPort;
import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.evaluation.DecisionTableEvaluator;
import com.plataformadecisao.core.evaluation.EvaluationResult;
import com.plataformadecisao.core.publication.DmnSnapshotChecksum;
import com.plataformadecisao.core.publication.RuleSnapshotChecksum;
import com.plataformadecisao.core.rule.DecisionTableDefinition;
import com.plataformadecisao.core.rule.NumericValues;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Executa suítes de testes de regressão contra DRAFT ou PUBLISHED e valida o gate de publicação (US-020, RN-021).
 */
public class TestSuiteExecutionService {

    public static final String TARGET_DRAFT = "DRAFT";
    public static final String TARGET_PUBLISHED = "PUBLISHED";

    private final TestScenarioRepositoryPort scenarioRepository;
    private final TestSuiteRunRepositoryPort runRepository;
    private final EngineRepositoryPort engineRepository;
    private final RuleDraftRepositoryPort draftRepository;
    private final PublishedSnapshotReaderPort publishedSnapshotReader;
    private final KieEngineRepositoryPort kieEngineRepository;
    private final KieDmnDraftRepositoryPort kieDraftRepository;
    private final KiePublishedSnapshotReaderPort kiePublishedSnapshotReader;
    private final KieDmnEvaluatorPort kieEvaluator;
    private final RegressionMetricsPort metricsPort;
    private final Clock clock;
    private final Supplier<String> idGenerator;

    public TestSuiteExecutionService(
        TestScenarioRepositoryPort scenarioRepository,
        TestSuiteRunRepositoryPort runRepository,
        EngineRepositoryPort engineRepository,
        RuleDraftRepositoryPort draftRepository,
        PublishedSnapshotReaderPort publishedSnapshotReader,
        KieEngineRepositoryPort kieEngineRepository,
        KieDmnDraftRepositoryPort kieDraftRepository,
        KiePublishedSnapshotReaderPort kiePublishedSnapshotReader,
        KieDmnEvaluatorPort kieEvaluator,
        RegressionMetricsPort metricsPort,
        Clock clock,
        Supplier<String> idGenerator
    ) {
        this.scenarioRepository = Objects.requireNonNull(scenarioRepository);
        this.runRepository = Objects.requireNonNull(runRepository);
        this.engineRepository = Objects.requireNonNull(engineRepository);
        this.draftRepository = Objects.requireNonNull(draftRepository);
        this.publishedSnapshotReader = Objects.requireNonNull(publishedSnapshotReader);
        this.kieEngineRepository = Objects.requireNonNull(kieEngineRepository);
        this.kieDraftRepository = Objects.requireNonNull(kieDraftRepository);
        this.kiePublishedSnapshotReader = Objects.requireNonNull(kiePublishedSnapshotReader);
        this.kieEvaluator = Objects.requireNonNull(kieEvaluator);
        this.metricsPort = Objects.requireNonNull(metricsPort);
        this.clock = Objects.requireNonNull(clock);
        this.idGenerator = Objects.requireNonNull(idGenerator);
    }

    public TestSuiteRun runNative(String engineKey, String target, Integer versionNumber, String actorId) {
        EngineKey key = new EngineKey(engineKey);
        DecisionEngine engine = engineRepository.findByEngineKey(key)
            .orElseThrow(() -> new EngineNotFoundException(key.value()));
        List<TestScenario> scenarios = requireEnabledScenarios(TestScenarioManagementService.ENGINE_TYPE_NATIVE, key.value());

        String normalizedTarget = normalizeTarget(target);
        EngineContract contract;
        DecisionTableDefinition table;
        Integer targetVersion;
        String checksum;

        if (TARGET_DRAFT.equals(normalizedTarget)) {
            RuleDraft draft = draftRepository.findByEngineKey(key)
                .orElseThrow(() -> new RuleDraftNotFoundException(key.value()));
            contract = engine.contract();
            table = draft.ruleDefinition();
            targetVersion = draft.version() == null ? 0 : draft.version().intValue();
            checksum = RuleSnapshotChecksum.computeSha256(contract, table);
        } else {
            PublishedRuleSnapshot snapshot = versionNumber != null
                ? publishedSnapshotReader.findByEngineKeyAndVersion(key, versionNumber)
                    .orElseThrow(() -> new PublishedSnapshotNotFoundException(key.value(), versionNumber))
                : publishedSnapshotReader.findLatestByEngineKey(key)
                    .orElseThrow(() -> new PublishedSnapshotNotFoundException(key.value(), null));
            contract = snapshot.contractSnapshot();
            table = (DecisionTableDefinition) snapshot.ruleDefinition();
            targetVersion = snapshot.versionNumber();
            checksum = RuleSnapshotChecksum.computeSha256(contract, table);
        }

        DecisionTableEvaluator evaluator = new DecisionTableEvaluator();
        long start = System.nanoTime();
        List<TestScenarioRunResult> results = new ArrayList<>(scenarios.size());
        int passed = 0;
        int failed = 0;

        for (TestScenario scenario : scenarios) {
            try {
                EvaluationResult eval = evaluator.evaluate(table, contract, scenario.input());
                Map<String, String> diffs = compareOutputs(scenario.expectedOutput(), eval.output());
                boolean matchedOk = scenario.expectedMatched() == null || Objects.equals(scenario.expectedMatched(), eval.matched());
                if (!matchedOk) {
                    diffs.put("matched", "esperado=%s, obtido=%s".formatted(scenario.expectedMatched(), eval.matched()));
                }
                boolean ok = diffs.isEmpty();
                if (ok) {
                    passed++;
                } else {
                    failed++;
                }
                results.add(new TestScenarioRunResult(
                    scenario.id(), scenario.name(), ok, eval.matched(),
                    scenario.expectedOutput(), eval.output(), diffs, null
                ));
            } catch (RuntimeException ex) {
                failed++;
                results.add(new TestScenarioRunResult(
                    scenario.id(), scenario.name(), false, null,
                    scenario.expectedOutput(), Map.of(), Map.of(), ex.getMessage()
                ));
            }
        }

        long durationMs = Math.max(1L, (System.nanoTime() - start) / 1_000_000L);
        return saveRun(TestScenarioManagementService.ENGINE_TYPE_NATIVE, key.value(), normalizedTarget,
            targetVersion, checksum, passed, failed, durationMs, results, actorId);
    }

    public TestSuiteRun runKie(String engineKey, String target, Integer versionNumber, String actorId) {
        EngineKey key = new EngineKey(engineKey);
        kieEngineRepository.findByEngineKey(key)
            .orElseThrow(() -> new KieEngineNotFoundException(key.value()));
        List<TestScenario> scenarios = requireEnabledScenarios(TestScenarioManagementService.ENGINE_TYPE_KIE, key.value());

        String normalizedTarget = normalizeTarget(target);
        String xml;
        Integer targetVersion;
        if (TARGET_DRAFT.equals(normalizedTarget)) {
            KieDmnDraft draft = kieDraftRepository.findByEngineKey(key)
                .orElseThrow(() -> new KieDmnDraftNotFoundException(key.value()));
            xml = draft.dmnXml();
            targetVersion = draft.version() == null ? 0 : draft.version().intValue();
        } else {
            PublishedKieDmnSnapshot snap = versionNumber != null
                ? kiePublishedSnapshotReader.findByEngineKeyAndVersion(key, versionNumber)
                    .orElseThrow(() -> new KieDmnPublishedSnapshotNotFoundException(key.value(), versionNumber))
                : kiePublishedSnapshotReader.findLatestByEngineKey(key)
                    .orElseThrow(() -> new KieDmnPublishedSnapshotNotFoundException(key.value(), null));
            xml = snap.dmnXml();
            targetVersion = snap.versionNumber();
        }

        String checksum = DmnSnapshotChecksum.computeSha256(xml);
        long start = System.nanoTime();
        List<TestScenarioRunResult> results = new ArrayList<>(scenarios.size());
        int passed = 0;
        int failed = 0;

        for (TestScenario scenario : scenarios) {
            try {
                KieDmnEvaluationResult eval = kieEvaluator.evaluate(xml, scenario.input(), List.of());
                Map<String, String> diffs = compareOutputs(scenario.expectedOutput(), eval.outputs());
                boolean ok = diffs.isEmpty() && !eval.hasErrors();
                if (eval.hasErrors() && diffs.isEmpty()) {
                    diffs.put("dmnErrors", "Avaliação DMN retornou erros.");
                }
                if (ok) {
                    passed++;
                } else {
                    failed++;
                }
                results.add(new TestScenarioRunResult(
                    scenario.id(), scenario.name(), ok, !eval.hasErrors(),
                    scenario.expectedOutput(), eval.outputs(), diffs, null
                ));
            } catch (RuntimeException ex) {
                failed++;
                results.add(new TestScenarioRunResult(
                    scenario.id(), scenario.name(), false, null,
                    scenario.expectedOutput(), Map.of(), Map.of(), ex.getMessage()
                ));
            }
        }

        long durationMs = Math.max(1L, (System.nanoTime() - start) / 1_000_000L);
        return saveRun(TestScenarioManagementService.ENGINE_TYPE_KIE, key.value(), normalizedTarget,
            targetVersion, checksum, passed, failed, durationMs, results, actorId);
    }

    public String enforceGateOrReturnRunId(String engineType, String engineKey, boolean gateEnabled, String expectedChecksumSha256) {
        Optional<TestSuiteRun> latest = runRepository.findLatestForTarget(engineType, engineKey, TARGET_DRAFT);
        if (!gateEnabled) {
            return latest.map(TestSuiteRun::id).orElse(null);
        }
        if (latest.isEmpty()) {
            throw new RegressionGateFailedException(
                "Publicação bloqueada: nenhuma execução da suíte de regressão encontrada para '%s' (RN-021).".formatted(engineKey)
            );
        }
        TestSuiteRun run = latest.get();
        if (!run.satisfiesGate(expectedChecksumSha256)) {
            throw new RegressionGateFailedException(
                "Publicação bloqueada: última execução (%s) possui status %s ou refere-se a rascunho desatualizado (RN-021)."
                    .formatted(run.id(), run.status())
            );
        }
        return run.id();
    }

    public List<TestSuiteRun> listRuns(String engineType, String engineKey, int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new InvalidScenarioException("VALIDATION_ERROR", "Paginação inválida (page >= 0, 1 <= size <= 100).");
        }
        return runRepository.findPage(engineType, engineKey, page, size);
    }

    public long countRuns(String engineType, String engineKey) {
        return runRepository.count(engineType, engineKey);
    }

    private TestSuiteRun saveRun(
        String engineType,
        String engineKey,
        String target,
        Integer targetVersion,
        String checksum,
        int passed,
        int failed,
        long durationMs,
        List<TestScenarioRunResult> results,
        String actorId
    ) {
        TestSuiteRun run = new TestSuiteRun(
            idGenerator.get(),
            engineType,
            engineKey,
            target,
            targetVersion,
            checksum,
            failed == 0 ? TestSuiteRun.STATUS_PASSED : TestSuiteRun.STATUS_FAILED,
            results.size(),
            passed,
            failed,
            durationMs,
            results,
            actorId,
            Instant.now(clock)
        );
        TestSuiteRun saved = runRepository.save(run);
        metricsPort.recordRun(saved);
        return saved;
    }

    private List<TestScenario> requireEnabledScenarios(String engineType, String engineKey) {
        List<TestScenario> scenarios = scenarioRepository.findEnabled(engineType, engineKey);
        if (scenarios.isEmpty()) {
            throw new InvalidScenarioException(
                "NO_ENABLED_SCENARIOS",
                "Não há cenários habilitados para executar no motor '%s'.".formatted(engineKey)
            );
        }
        return scenarios;
    }

    private static String normalizeTarget(String target) {
        if (target == null || target.isBlank()) {
            return TARGET_DRAFT;
        }
        String upper = target.trim().toUpperCase();
        if (!TARGET_DRAFT.equals(upper) && !TARGET_PUBLISHED.equals(upper)) {
            throw new InvalidScenarioException("VALIDATION_ERROR", "target inválido (use DRAFT ou PUBLISHED).");
        }
        return upper;
    }

    static Map<String, String> compareOutputs(Map<String, Object> expected, Map<String, Object> actual) {
        Map<String, String> diffs = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : expected.entrySet()) {
            String field = entry.getKey();
            Object expVal = entry.getValue();
            Object actVal = actual.get(field);
            if (!NumericValues.scalarEquals(expVal, actVal)) {
                diffs.put(field, "esperado=%s, obtido=%s".formatted(expVal, actVal));
            }
        }
        return diffs;
    }
}
