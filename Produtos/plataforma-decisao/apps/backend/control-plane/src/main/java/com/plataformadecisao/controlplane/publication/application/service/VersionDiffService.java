package com.plataformadecisao.controlplane.publication.application.service;

import com.plataformadecisao.controlplane.engine.domain.exception.EngineNotFoundException;
import com.plataformadecisao.controlplane.engine.domain.exception.InvalidEngineMetadataException;
import com.plataformadecisao.controlplane.engine.domain.model.DecisionEngine;
import com.plataformadecisao.controlplane.engine.domain.port.out.EngineRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnDraftNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnPublishedSnapshotNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnDraft;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnSnapshot;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnDraftRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnSnapshotRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieEngineRepositoryPort;
import com.plataformadecisao.controlplane.publication.domain.model.RuleSnapshot;
import com.plataformadecisao.controlplane.publication.domain.port.out.RuleSnapshotRepositoryPort;
import com.plataformadecisao.controlplane.ruleset.domain.exception.RuleDraftNotFoundException;
import com.plataformadecisao.controlplane.ruleset.domain.model.RuleDraft;
import com.plataformadecisao.controlplane.ruleset.domain.port.out.RuleDraftRepositoryPort;
import com.plataformadecisao.controlplane.sandbox.domain.exception.PublishedSnapshotNotFoundException;
import com.plataformadecisao.core.diff.DecisionTableDiffCalculator;
import com.plataformadecisao.core.diff.VersionDiffResult;
import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.rule.DecisionTableDefinition;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Calcula diff estrutural entre duas versões (ou DRAFT) de motores NATIVE e APACHE_KIE_DMN (US-018, RN-019).
 */
public class VersionDiffService {

    public static final String DRAFT_REF = "DRAFT";
    private static final int MAX_DIFF_LINES = 2000;

    private final EngineRepositoryPort engineRepository;
    private final RuleDraftRepositoryPort draftRepository;
    private final RuleSnapshotRepositoryPort snapshotRepository;
    private final KieEngineRepositoryPort kieEngineRepository;
    private final KieDmnDraftRepositoryPort kieDraftRepository;
    private final KieDmnSnapshotRepositoryPort kieSnapshotRepository;

    public VersionDiffService(
        EngineRepositoryPort engineRepository,
        RuleDraftRepositoryPort draftRepository,
        RuleSnapshotRepositoryPort snapshotRepository,
        KieEngineRepositoryPort kieEngineRepository,
        KieDmnDraftRepositoryPort kieDraftRepository,
        KieDmnSnapshotRepositoryPort kieSnapshotRepository
    ) {
        this.engineRepository = Objects.requireNonNull(engineRepository);
        this.draftRepository = Objects.requireNonNull(draftRepository);
        this.snapshotRepository = Objects.requireNonNull(snapshotRepository);
        this.kieEngineRepository = Objects.requireNonNull(kieEngineRepository);
        this.kieDraftRepository = Objects.requireNonNull(kieDraftRepository);
        this.kieSnapshotRepository = Objects.requireNonNull(kieSnapshotRepository);
    }

    public record NativeDiffOutcome(String engineKey, String fromRef, String toRef, VersionDiffResult diff) {
    }

    public record KieDmnDiffOutcome(
        String engineKey,
        String fromRef,
        String toRef,
        boolean hasDifferences,
        List<String> addedDecisions,
        List<String> removedDecisions,
        List<String> addedInputs,
        List<String> removedInputs,
        String unifiedDiff
    ) {
    }

    public NativeDiffOutcome compareNative(String engineKey, String fromRef, String toRef) {
        EngineKey key = new EngineKey(engineKey);
        String from = normalizeRef(fromRef, "from");
        String to = normalizeRef(toRef, "to");
        if (from.equalsIgnoreCase(to)) {
            throw new InvalidEngineMetadataException("to", "Os parâmetros 'from' e 'to' devem ser distintos.");
        }
        DecisionEngine engine = engineRepository.findByEngineKey(key)
            .orElseThrow(() -> new EngineNotFoundException(key.value()));

        NativeTarget left = loadNativeTarget(engine, from);
        NativeTarget right = loadNativeTarget(engine, to);
        VersionDiffResult result = DecisionTableDiffCalculator.compare(left.contract(), left.table(), right.contract(), right.table());
        return new NativeDiffOutcome(key.value(), from, to, result);
    }

    public KieDmnDiffOutcome compareKie(String engineKey, String fromRef, String toRef) {
        EngineKey key = new EngineKey(engineKey);
        String from = normalizeRef(fromRef, "from");
        String to = normalizeRef(toRef, "to");
        if (from.equalsIgnoreCase(to)) {
            throw new InvalidEngineMetadataException("to", "Os parâmetros 'from' e 'to' devem ser distintos.");
        }
        kieEngineRepository.findByEngineKey(key)
            .orElseThrow(() -> new KieEngineNotFoundException(key.value()));

        KieTarget left = loadKieTarget(key, from);
        KieTarget right = loadKieTarget(key, to);

        Set<String> leftDecisions = new LinkedHashSet<>(left.decisions());
        Set<String> rightDecisions = new LinkedHashSet<>(right.decisions());
        List<String> addedDecisions = rightDecisions.stream().filter(d -> !leftDecisions.contains(d)).toList();
        List<String> removedDecisions = leftDecisions.stream().filter(d -> !rightDecisions.contains(d)).toList();

        Set<String> leftInputs = new LinkedHashSet<>(left.inputs());
        Set<String> rightInputs = new LinkedHashSet<>(right.inputs());
        List<String> addedInputs = rightInputs.stream().filter(i -> !leftInputs.contains(i)).toList();
        List<String> removedInputs = leftInputs.stream().filter(i -> !rightInputs.contains(i)).toList();

        String normalizedLeft = normalizeXmlLines(left.xml());
        String normalizedRight = normalizeXmlLines(right.xml());
        boolean hasDifferences = !normalizedLeft.equals(normalizedRight)
            || !addedDecisions.isEmpty() || !removedDecisions.isEmpty()
            || !addedInputs.isEmpty() || !removedInputs.isEmpty();

        String unified = buildUnifiedDiff(from, to, normalizedLeft, normalizedRight);
        return new KieDmnDiffOutcome(
            key.value(), from, to, hasDifferences,
            addedDecisions, removedDecisions, addedInputs, removedInputs, unified
        );
    }

    private record NativeTarget(EngineContract contract, DecisionTableDefinition table) {
    }

    private record KieTarget(String xml, List<String> decisions, List<String> inputs) {
    }

    private NativeTarget loadNativeTarget(DecisionEngine engine, String ref) {
        if (DRAFT_REF.equalsIgnoreCase(ref)) {
            RuleDraft draft = draftRepository.findByEngineKey(engine.engineKey())
                .orElseThrow(() -> new RuleDraftNotFoundException(engine.engineKey().value()));
            return new NativeTarget(engine.contract(), draft.ruleDefinition());
        }
        int version = parseVersion(ref);
        RuleSnapshot snap = snapshotRepository.findByEngineKeyAndVersion(engine.engineKey(), version)
            .orElseThrow(() -> new PublishedSnapshotNotFoundException(engine.engineKey().value(), version));
        return new NativeTarget(snap.contractSnapshot(), snap.ruleDefinition());
    }

    private KieTarget loadKieTarget(EngineKey key, String ref) {
        if (DRAFT_REF.equalsIgnoreCase(ref)) {
            KieDmnDraft draft = kieDraftRepository.findByEngineKey(key)
                .orElseThrow(() -> new KieDmnDraftNotFoundException(key.value()));
            return new KieTarget(draft.dmnXml(), draft.modelSummary().decisionNames(), draft.modelSummary().inputDataNames());
        }
        int version = parseVersion(ref);
        KieDmnSnapshot snap = kieSnapshotRepository.findByEngineKeyAndVersion(key, version)
            .orElseThrow(() -> new KieDmnPublishedSnapshotNotFoundException(key.value(), version));
        return new KieTarget(snap.dmnXml(), snap.modelSummary().decisionNames(), snap.modelSummary().inputDataNames());
    }

    private static String normalizeRef(String raw, String field) {
        if (raw == null || raw.isBlank()) {
            throw new InvalidEngineMetadataException(field, "Parâmetro '%s' é obrigatório.".formatted(field));
        }
        String trimmed = raw.trim();
        if (DRAFT_REF.equalsIgnoreCase(trimmed)) {
            return DRAFT_REF;
        }
        int v = parseVersion(trimmed);
        return String.valueOf(v);
    }

    private static int parseVersion(String raw) {
        try {
            int parsed = Integer.parseInt(raw.trim());
            if (parsed < 1) {
                throw new InvalidEngineMetadataException("version", "Número de versão deve ser >= 1 ou 'DRAFT'.");
            }
            return parsed;
        } catch (NumberFormatException ex) {
            throw new InvalidEngineMetadataException("version", "Referência de versão inválida: '%s'.".formatted(raw));
        }
    }

    private static String normalizeXmlLines(String xml) {
        return xml == null ? "" : xml.replace("\r\n", "\n").replace('\r', '\n').trim();
    }

    static String buildUnifiedDiff(String fromLabel, String toLabel, String leftText, String rightText) {
        List<String> left = Arrays.asList(leftText.split("\n", -1));
        List<String> right = Arrays.asList(rightText.split("\n", -1));
        if (left.equals(right)) {
            return "";
        }
        int n = Math.min(left.size(), MAX_DIFF_LINES);
        int m = Math.min(right.size(), MAX_DIFF_LINES);
        int maxLines = Math.max(n, m);
        StringBuilder sb = new StringBuilder();
        sb.append("--- ").append(fromLabel).append('\n');
        sb.append("+++ ").append(toLabel).append('\n');

        int prefix = 0;
        while (prefix < Math.min(n, m) && left.get(prefix).equals(right.get(prefix))) {
            prefix++;
        }
        int suffix = 0;
        while (suffix < Math.min(n - prefix, m - prefix)
            && left.get(n - 1 - suffix).equals(right.get(m - 1 - suffix))) {
            suffix++;
        }

        int ctxStart = Math.max(0, prefix - 2);
        sb.append("@@ -").append(ctxStart + 1).append(',').append(n - ctxStart)
            .append(" +").append(ctxStart + 1).append(',').append(m - ctxStart).append(" @@\n");
        for (int i = ctxStart; i < prefix; i++) {
            sb.append(' ').append(left.get(i)).append('\n');
        }
        for (int i = prefix; i < n - suffix; i++) {
            sb.append('-').append(left.get(i)).append('\n');
        }
        for (int i = prefix; i < m - suffix; i++) {
            sb.append('+').append(right.get(i)).append('\n');
        }
        int ctxEndLeft = Math.min(n, n - suffix + 2);
        for (int i = n - suffix; i < ctxEndLeft; i++) {
            sb.append(' ').append(left.get(i)).append('\n');
        }
        if (left.size() > MAX_DIFF_LINES || right.size() > MAX_DIFF_LINES || maxLines > MAX_DIFF_LINES) {
            sb.append("... (diff truncado acima de ").append(MAX_DIFF_LINES).append(" linhas)\n");
        }
        return sb.toString();
    }
}
