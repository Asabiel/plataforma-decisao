package com.plataformadecisao.controlplane.ai.application.service;

import com.plataformadecisao.controlplane.ai.domain.exception.AiExceptions.InvalidCounterfactualRequestException;
import com.plataformadecisao.controlplane.engine.domain.exception.EngineNotFoundException;
import com.plataformadecisao.controlplane.engine.domain.model.DecisionEngine;
import com.plataformadecisao.controlplane.engine.domain.port.out.EngineRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnDraftNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnPublishedSnapshotNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnDraftRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnEvaluatorPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnEvaluatorPort.CompiledDmnHandle;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnSnapshotRepositoryPort;
import com.plataformadecisao.controlplane.sandbox.domain.exception.PublishedSnapshotNotFoundException;
import com.plataformadecisao.controlplane.publication.domain.port.out.RuleSnapshotRepositoryPort;
import com.plataformadecisao.controlplane.ruleset.domain.exception.RuleDraftNotFoundException;
import com.plataformadecisao.controlplane.ruleset.domain.port.out.RuleDraftRepositoryPort;
import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.evaluation.DecisionTableEvaluator;
import com.plataformadecisao.core.explainability.CounterfactualRequest;
import com.plataformadecisao.core.explainability.CounterfactualResult;
import com.plataformadecisao.core.explainability.CounterfactualSolver;
import com.plataformadecisao.core.rule.RuleDefinition;
import java.util.List;
import java.util.Map;

/**
 * Executa análise contrafactual determinística *read-only* no Sandbox (`NATIVE` e `APACHE_KIE_DMN`) (US-029, RN-030).
 */
public class CounterfactualService {

    private final EngineRepositoryPort engineRepo;
    private final RuleDraftRepositoryPort draftRepo;
    private final RuleSnapshotRepositoryPort snapshotRepo;
    private final KieDmnDraftRepositoryPort kieDraftRepo;
    private final KieDmnSnapshotRepositoryPort kieSnapshotRepo;
    private final KieDmnEvaluatorPort kieEvaluator;
    private final DecisionTableEvaluator nativeEvaluator = new DecisionTableEvaluator();

    public CounterfactualService(
        EngineRepositoryPort engineRepo,
        RuleDraftRepositoryPort draftRepo,
        RuleSnapshotRepositoryPort snapshotRepo,
        KieDmnDraftRepositoryPort kieDraftRepo,
        KieDmnSnapshotRepositoryPort kieSnapshotRepo,
        KieDmnEvaluatorPort kieEvaluator
    ) {
        this.engineRepo = engineRepo;
        this.draftRepo = draftRepo;
        this.snapshotRepo = snapshotRepo;
        this.kieDraftRepo = kieDraftRepo;
        this.kieSnapshotRepo = kieSnapshotRepo;
        this.kieEvaluator = kieEvaluator;
    }

    public CounterfactualResult analyzeNative(String engineKey, String target, Integer versionNumber, CounterfactualRequest request) {
        EngineKey key = new EngineKey(engineKey);
        RuleDefinition definition;
        EngineContract contract;

        if ("PUBLISHED".equalsIgnoreCase(target)) {
            var snap = versionNumber != null
                ? snapshotRepo.findByEngineKeyAndVersion(key, versionNumber)
                : snapshotRepo.findLatestByEngineKey(key);
            var resolved = snap.orElseThrow(() -> new PublishedSnapshotNotFoundException(engineKey, versionNumber));
            definition = resolved.ruleDefinition();
            contract = resolved.contractSnapshot();
        } else {
            DecisionEngine engine = engineRepo.findByEngineKey(key).orElseThrow(() -> new EngineNotFoundException(engineKey));
            var draft = draftRepo.findByEngineKey(key).orElseThrow(() -> new RuleDraftNotFoundException(engineKey));
            definition = draft.ruleDefinition();
            contract = engine.contract();
        }

        try {
            return CounterfactualSolver.solve(request, input -> nativeEvaluator.evaluate(definition, contract, input).output());
        } catch (IllegalArgumentException ex) {
            throw new InvalidCounterfactualRequestException(ex.getMessage());
        }
    }

    public CounterfactualResult analyzeKieDmn(String engineKey, String target, Integer versionNumber, CounterfactualRequest request) {
        EngineKey key = new EngineKey(engineKey);
        String dmnXml;
        if ("PUBLISHED".equalsIgnoreCase(target)) {
            var snap = versionNumber != null
                ? kieSnapshotRepo.findByEngineKeyAndVersion(key, versionNumber)
                : kieSnapshotRepo.findLatestByEngineKey(key);
            dmnXml = snap.orElseThrow(() -> new KieDmnPublishedSnapshotNotFoundException(engineKey, versionNumber)).dmnXml();
        } else {
            dmnXml = kieDraftRepo.findByEngineKey(key).orElseThrow(() -> new KieDmnDraftNotFoundException(engineKey)).dmnXml();
        }

        CompiledDmnHandle compiled = kieEvaluator.compile(dmnXml);
        try {
            return CounterfactualSolver.solve(request, input -> {
                Map<String, Object> out = new java.util.LinkedHashMap<>();
                for (var dr : compiled.evaluate(input, List.of()).decisions()) {
                    out.put(dr.decisionName(), dr.result());
                }
                return out;
            });
        } catch (IllegalArgumentException ex) {
            throw new InvalidCounterfactualRequestException(ex.getMessage());
        }
    }
}
