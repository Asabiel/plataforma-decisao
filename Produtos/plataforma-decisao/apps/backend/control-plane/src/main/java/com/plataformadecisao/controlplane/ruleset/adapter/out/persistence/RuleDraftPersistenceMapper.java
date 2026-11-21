package com.plataformadecisao.controlplane.ruleset.adapter.out.persistence;

import com.plataformadecisao.controlplane.ruleset.adapter.out.persistence.RuleDraftDocument.DecisionRuleSubdocument;
import com.plataformadecisao.controlplane.ruleset.adapter.out.persistence.RuleDraftDocument.RuleConditionSubdocument;
import com.plataformadecisao.controlplane.ruleset.domain.model.RuleDraft;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.rule.ConditionOperator;
import com.plataformadecisao.core.rule.DecisionRule;
import com.plataformadecisao.core.rule.DecisionTableDefinition;
import com.plataformadecisao.core.rule.HitPolicy;
import com.plataformadecisao.core.rule.RuleCondition;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bson.types.Decimal128;

/**
 * Mapper entre {@link RuleDraft} e {@link RuleDraftDocument}, preservando precisão {@link BigDecimal} via {@link Decimal128}.
 */
public class RuleDraftPersistenceMapper {

    public RuleDraftDocument toDocument(RuleDraft draft) {
        DecisionTableDefinition table = draft.ruleDefinition();
        return new RuleDraftDocument(
            draft.id(),
            draft.engineKey().value(),
            table.ruleType(),
            table.hitPolicy().name(),
            toRuleSubdocuments(table),
            toMongoMap(table.defaultOutput()),
            draft.basedOnVersion(),
            draft.version(),
            draft.updatedBy(),
            draft.createdAt(),
            draft.updatedAt()
        );
    }

    public RuleDraft toDomain(RuleDraftDocument doc) {
        DecisionTableDefinition table = toDecisionTable(doc.getHitPolicy(), doc.getRules(), doc.getDefaultOutput());
        return new RuleDraft(
            doc.getId(),
            new EngineKey(doc.getEngineKey()),
            table,
            doc.getBasedOnVersion(),
            doc.getVersion(),
            doc.getUpdatedBy(),
            doc.getCreatedAt(),
            doc.getUpdatedAt()
        );
    }

    public static List<DecisionRuleSubdocument> toRuleSubdocuments(DecisionTableDefinition table) {
        return table.rules().stream()
            .map(rule -> new DecisionRuleSubdocument(
                rule.id(),
                rule.order(),
                rule.priority(),
                rule.description(),
                rule.enabled(),
                rule.conditions().stream()
                    .map(cond -> new RuleConditionSubdocument(
                        cond.field(),
                        cond.operator().name(),
                        toMongoValue(cond.value())
                    ))
                    .toList(),
                toMongoMap(rule.outputs())
            ))
            .toList();
    }

    public static DecisionTableDefinition toDecisionTable(
        String hitPolicy,
        List<DecisionRuleSubdocument> ruleDocs,
        Map<String, Object> defaultOutputDoc
    ) {
        List<DecisionRule> rules = ruleDocs == null ? List.of() : ruleDocs.stream()
            .map(rule -> new DecisionRule(
                rule.id(),
                rule.order(),
                rule.priority(),
                rule.description(),
                rule.enabled(),
                rule.conditions() == null ? List.of() : rule.conditions().stream()
                    .map(cond -> new RuleCondition(
                        cond.field(),
                        ConditionOperator.valueOf(cond.operator()),
                        toDomainValue(cond.value())
                    ))
                    .toList(),
                toDomainMap(rule.outputs())
            ))
            .toList();

        return new DecisionTableDefinition(
            HitPolicy.valueOf(hitPolicy),
            rules,
            toDomainMap(defaultOutputDoc)
        );
    }

    public static Map<String, Object> toMongoMap(Map<String, Object> source) {
        if (source == null || source.isEmpty()) {
            return Map.of();
        }
        Map<String, Object> result = new LinkedHashMap<>(source.size());
        for (Map.Entry<String, Object> entry : source.entrySet()) {
            result.put(entry.getKey(), toMongoValue(entry.getValue()));
        }
        return result;
    }

    public static Object toMongoValue(Object value) {
        if (value instanceof BigDecimal bd) {
            return new Decimal128(bd);
        }
        if (value instanceof Collection<?> items) {
            return items.stream().map(RuleDraftPersistenceMapper::toMongoValue).toList();
        }
        return value;
    }

    public static Map<String, Object> toDomainMap(Map<String, Object> source) {
        if (source == null || source.isEmpty()) {
            return Map.of();
        }
        Map<String, Object> result = new LinkedHashMap<>(source.size());
        for (Map.Entry<String, Object> entry : source.entrySet()) {
            result.put(entry.getKey(), toDomainValue(entry.getValue()));
        }
        return result;
    }

    public static Object toDomainValue(Object value) {
        if (value instanceof Decimal128 dec) {
            return dec.bigDecimalValue();
        }
        if (value instanceof Collection<?> items) {
            return items.stream().map(RuleDraftPersistenceMapper::toDomainValue).toList();
        }
        return value;
    }
}
