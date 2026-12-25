package com.plataformadecisao.runtime.evaluation.adapter.support;

import com.plataformadecisao.core.audit.AuditPolicy;
import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.engine.FieldType;
import com.plataformadecisao.core.engine.InputFieldDefinition;
import com.plataformadecisao.core.engine.OutputFieldDefinition;
import com.plataformadecisao.core.rule.ConditionOperator;
import com.plataformadecisao.core.rule.DecisionRule;
import com.plataformadecisao.core.rule.DecisionTableDefinition;
import com.plataformadecisao.core.rule.HitPolicy;
import com.plataformadecisao.core.rule.RuleCondition;
import com.plataformadecisao.core.rule.RuleDefinition;
import com.plataformadecisao.runtime.evaluation.adapter.in.messaging.SnapshotDeserializationException;
import com.plataformadecisao.runtime.evaluation.domain.model.IncomingRuleSnapshot;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Converte payloads JSON do bootstrap HTTP ({@code /versions/latest}) e do envelope Kafka
 * ({@code rules.published.v1}) para {@link IncomingRuleSnapshot} reutilizando um único modelo de parsing.
 */
@Component
public class SnapshotJsonMapper {

    private final JsonMapper precisionJsonMapper;

    public SnapshotJsonMapper() {
        this.precisionJsonMapper = JsonMapper.builder()
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .build();
    }

    public IncomingRuleSnapshot fromHttpSnapshotJson(String rawJson) {
        try {
            HttpRuleSnapshotPayload dto = precisionJsonMapper.readValue(rawJson, HttpRuleSnapshotPayload.class);
            if (dto == null || dto.contractSnapshot() == null || dto.engineKey() == null) {
                throw new SnapshotDeserializationException("Payload HTTP /versions/latest incompleto ou nulo.");
            }
            EngineContract contract = toEngineContract(dto.contractSnapshot());
            DecisionTableDefinition table = toDecisionTable(dto.ruleType(), dto.hitPolicy(), dto.rules(), dto.defaultOutput());
            return new IncomingRuleSnapshot(
                null,
                new EngineKey(dto.engineKey()),
                requireVersion(dto.versionNumber()),
                contract,
                table,
                dto.checksumSha256(),
                dto.publishedAt(),
                dto.auditPolicy()
            );
        } catch (SnapshotDeserializationException ex) {
            throw ex;
        } catch (JacksonException | IllegalArgumentException | NullPointerException ex) {
            throw new SnapshotDeserializationException("Falha ao deserializar snapshot HTTP: " + ex.getMessage(), ex);
        }
    }

    public IncomingRuleSnapshot fromKafkaEnvelopeJson(String rawJson) {
        try {
            KafkaEnvelopePayload envelope = precisionJsonMapper.readValue(rawJson, KafkaEnvelopePayload.class);
            if (envelope == null || envelope.payload() == null) {
                throw new SnapshotDeserializationException("Envelope Kafka de publicação nulo ou sem payload.");
            }
            KafkaEventData payload = envelope.payload();
            if (payload.contractSnapshot() == null || payload.ruleDefinition() == null) {
                throw new SnapshotDeserializationException("Payload Kafka sem contractSnapshot ou ruleDefinition.");
            }
            EngineContract contract = toEngineContract(payload.contractSnapshot());
            KafkaRuleDefinitionData ruleDef = payload.ruleDefinition();
            DecisionTableDefinition table = toDecisionTable(
                ruleDef.ruleType(),
                ruleDef.hitPolicy(),
                ruleDef.rules(),
                ruleDef.defaultOutput()
            );
            String eventId = envelope.eventId() != null ? envelope.eventId() : payload.snapshotId();
            Instant publishedAt = payload.publishedAt() != null ? payload.publishedAt() : envelope.occurredAt();
            return new IncomingRuleSnapshot(
                eventId,
                new EngineKey(payload.engineKey()),
                requireVersion(payload.versionNumber()),
                contract,
                table,
                payload.checksumSha256(),
                publishedAt,
                payload.auditPolicy()
            );
        } catch (SnapshotDeserializationException ex) {
            throw ex;
        } catch (JacksonException | IllegalArgumentException | NullPointerException ex) {
            throw new SnapshotDeserializationException("Falha ao deserializar envelope Kafka: " + ex.getMessage(), ex);
        }
    }

    private static int requireVersion(Integer versionNumber) {
        if (versionNumber == null || versionNumber < 1) {
            throw new SnapshotDeserializationException("versionNumber deve ser >= 1.");
        }
        return versionNumber;
    }

    private static EngineContract toEngineContract(ContractPayload dto) {
        List<InputFieldDefinition> inputs = dto.inputFields() == null ? List.of() : dto.inputFields().stream()
            .map(f -> new InputFieldDefinition(f.name(), FieldType.valueOf(f.type()), f.required(), f.description(), Boolean.TRUE.equals(f.pii())))
            .toList();
        List<OutputFieldDefinition> outputs = dto.outputFields() == null ? List.of() : dto.outputFields().stream()
            .map(f -> new OutputFieldDefinition(f.name(), FieldType.valueOf(f.type()), f.description(), Boolean.TRUE.equals(f.pii())))
            .toList();
        return new EngineContract(inputs, outputs);
    }

    private static DecisionTableDefinition toDecisionTable(
        String ruleType,
        String hitPolicy,
        List<RuleRowPayload> rulesPayload,
        Map<String, Object> defaultOutput
    ) {
        if (ruleType != null && !RuleDefinition.RULE_TYPE_DECISION_TABLE.equals(ruleType)) {
            throw new SnapshotDeserializationException("Tipo de definição não suportado no runtime: " + ruleType);
        }
        Objects.requireNonNull(hitPolicy, "hitPolicy é obrigatório.");
        HitPolicy policy = HitPolicy.valueOf(hitPolicy);
        List<DecisionRule> rules = rulesPayload == null ? List.of() : rulesPayload.stream()
            .map(r -> new DecisionRule(
                r.id(),
                r.order(),
                r.priority(),
                r.description(),
                r.enabled(),
                r.conditions() == null ? List.of() : r.conditions().stream()
                    .map(c -> new RuleCondition(c.field(), ConditionOperator.valueOf(c.operator()), c.value()))
                    .toList(),
                r.outputs()
            ))
            .toList();
        return new DecisionTableDefinition(policy, rules, defaultOutput);
    }

    record KafkaEnvelopePayload(
        String eventId,
        String eventType,
        Instant occurredAt,
        KafkaEventData payload
    ) {
    }

    record KafkaEventData(
        String snapshotId,
        String engineKey,
        Integer versionNumber,
        String checksumSha256,
        Instant publishedAt,
        ContractPayload contractSnapshot,
        KafkaRuleDefinitionData ruleDefinition,
        AuditPolicy auditPolicy
    ) {
    }

    record KafkaRuleDefinitionData(
        String ruleType,
        String hitPolicy,
        List<RuleRowPayload> rules,
        Map<String, Object> defaultOutput
    ) {
    }

    record HttpRuleSnapshotPayload(
        String id,
        String engineKey,
        Integer versionNumber,
        ContractPayload contractSnapshot,
        String ruleType,
        String hitPolicy,
        List<RuleRowPayload> rules,
        Map<String, Object> defaultOutput,
        String checksumSha256,
        Instant publishedAt,
        AuditPolicy auditPolicy
    ) {
    }

    record ContractPayload(
        List<InputFieldPayload> inputFields,
        List<OutputFieldPayload> outputFields
    ) {
    }

    record InputFieldPayload(
        String name,
        String type,
        boolean required,
        String description,
        Boolean pii
    ) {
    }

    record OutputFieldPayload(
        String name,
        String type,
        String description,
        Boolean pii
    ) {
    }

    record RuleRowPayload(
        String id,
        int order,
        int priority,
        String description,
        boolean enabled,
        List<ConditionPayload> conditions,
        Map<String, Object> outputs
    ) {
    }

    record ConditionPayload(
        String field,
        String operator,
        Object value
    ) {
    }
}
