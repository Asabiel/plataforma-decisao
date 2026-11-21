package com.plataformadecisao.runtime.evaluation;

import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.engine.FieldType;
import com.plataformadecisao.core.engine.InputFieldDefinition;
import com.plataformadecisao.core.engine.OutputFieldDefinition;
import com.plataformadecisao.core.publication.RuleSnapshotChecksum;
import com.plataformadecisao.core.rule.ConditionOperator;
import com.plataformadecisao.core.rule.DecisionRule;
import com.plataformadecisao.core.rule.DecisionTableDefinition;
import com.plataformadecisao.core.rule.HitPolicy;
import com.plataformadecisao.core.rule.RuleCondition;
import com.plataformadecisao.runtime.evaluation.domain.model.ActiveRuleSnapshot;
import com.plataformadecisao.runtime.evaluation.domain.model.IncomingRuleSnapshot;
import com.plataformadecisao.runtime.evaluation.domain.model.RuntimeIdentity;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Fixtures compartilhadas de snapshots e contratos para os testes do {@code engine-runtime}.
 */
public final class RuntimeTestFixtures {

    public static final Instant FIXED_STARTED_AT = Instant.parse("2026-11-20T10:00:00Z");
    public static final Instant FIXED_PUBLISHED_AT = Instant.parse("2026-11-20T10:05:00Z");
    public static final Instant FIXED_LOADED_AT = Instant.parse("2026-11-20T10:06:00Z");

    private RuntimeTestFixtures() {
    }

    public static RuntimeIdentity creditIdentity() {
        return new RuntimeIdentity(new EngineKey("elegibilidade-credito"), "credito-1", FIXED_STARTED_AT);
    }

    public static EngineContract creditContract() {
        return new EngineContract(
            List.of(
                new InputFieldDefinition("score", FieldType.NUMBER, true, "Score de crédito"),
                new InputFieldDefinition("rendaMensal", FieldType.NUMBER, true, "Renda mensal")
            ),
            List.of(
                new OutputFieldDefinition("aprovado", FieldType.BOOLEAN, "Decisão final"),
                new OutputFieldDefinition("limiteAprovado", FieldType.NUMBER, "Limite sugerido")
            )
        );
    }

    public static DecisionTableDefinition creditDecisionTable(int minScore, BigDecimal approvedLimit) {
        return new DecisionTableDefinition(
            HitPolicy.PRIORITY,
            List.of(
                new DecisionRule(
                    "regra-vip",
                    1,
                    10,
                    "Aprovação VIP",
                    true,
                    List.of(
                        new RuleCondition("score", ConditionOperator.GREATER_OR_EQUAL, minScore),
                        new RuleCondition("rendaMensal", ConditionOperator.GREATER_OR_EQUAL, new BigDecimal("3000.50"))
                    ),
                    Map.of("aprovado", true, "limiteAprovado", approvedLimit)
                )
            ),
            Map.of("aprovado", false, "limiteAprovado", BigDecimal.ZERO)
        );
    }

    public static IncomingRuleSnapshot incomingCreditSnapshot(
        String eventId,
        String engineKey,
        int versionNumber,
        int minScore,
        BigDecimal approvedLimit
    ) {
        EngineContract contract = creditContract();
        DecisionTableDefinition table = creditDecisionTable(minScore, approvedLimit);
        String checksum = RuleSnapshotChecksum.computeSha256(contract, table);
        return new IncomingRuleSnapshot(
            eventId,
            new EngineKey(engineKey),
            versionNumber,
            contract,
            table,
            checksum,
            FIXED_PUBLISHED_AT
        );
    }

    public static ActiveRuleSnapshot activeCreditSnapshot(int versionNumber) {
        return incomingCreditSnapshot(
            "evt-v" + versionNumber,
            "elegibilidade-credito",
            versionNumber,
            700,
            new BigDecimal("15000.00")
        ).toActiveSnapshot(FIXED_LOADED_AT);
    }

    public static String kafkaPublishedEnvelopeJson(
        String eventId,
        String engineKey,
        int versionNumber,
        int minScore,
        BigDecimal approvedLimit,
        String checksumOverride
    ) {
        EngineContract contract = creditContract();
        DecisionTableDefinition table = creditDecisionTable(minScore, approvedLimit);
        String checksum = checksumOverride != null
            ? checksumOverride
            : RuleSnapshotChecksum.computeSha256(contract, table);
        return """
            {
              "eventId": %s,
              "eventType": "plataforma-decisao.rules.published.v1",
              "occurredAt": "%s",
              "payload": {
                "snapshotId": "snap-%s-v%d",
                "engineKey": "%s",
                "versionNumber": %d,
                "checksumSha256": "%s",
                "publishedAt": "%s",
                "contractSnapshot": {
                  "inputFields": [
                    {"name": "score", "type": "NUMBER", "required": true, "description": "Score de crédito"},
                    {"name": "rendaMensal", "type": "NUMBER", "required": true, "description": "Renda mensal"}
                  ],
                  "outputFields": [
                    {"name": "aprovado", "type": "BOOLEAN", "description": "Decisão final"},
                    {"name": "limiteAprovado", "type": "NUMBER", "description": "Limite sugerido"}
                  ]
                },
                "ruleDefinition": {
                  "ruleType": "DECISION_TABLE",
                  "hitPolicy": "PRIORITY",
                  "rules": [
                    {
                      "id": "regra-vip",
                      "order": 1,
                      "priority": 10,
                      "description": "Aprovação VIP",
                      "enabled": true,
                      "conditions": [
                        {"field": "score", "operator": "GREATER_OR_EQUAL", "value": %d},
                        {"field": "rendaMensal", "operator": "GREATER_OR_EQUAL", "value": 3000.50}
                      ],
                      "outputs": {
                        "aprovado": true,
                        "limiteAprovado": %s
                      }
                    }
                  ],
                  "defaultOutput": {
                    "aprovado": false,
                    "limiteAprovado": 0
                  }
                }
              }
            }
            """.formatted(
                eventId == null ? "null" : "\"" + eventId + "\"",
                FIXED_PUBLISHED_AT.toString(),
                engineKey,
                versionNumber,
                engineKey,
                versionNumber,
                checksum,
                FIXED_PUBLISHED_AT.toString(),
                minScore,
                approvedLimit.toPlainString()
            );
    }

    public static String httpLatestSnapshotJson(
        String engineKey,
        int versionNumber,
        int minScore,
        BigDecimal approvedLimit
    ) {
        EngineContract contract = creditContract();
        DecisionTableDefinition table = creditDecisionTable(minScore, approvedLimit);
        String checksum = RuleSnapshotChecksum.computeSha256(contract, table);
        return """
            {
              "id": "snap-%s-v%d",
              "engineKey": "%s",
              "versionNumber": %d,
              "contractSnapshot": {
                "inputFields": [
                  {"name": "score", "type": "NUMBER", "required": true, "description": "Score de crédito"},
                  {"name": "rendaMensal", "type": "NUMBER", "required": true, "description": "Renda mensal"}
                ],
                "outputFields": [
                  {"name": "aprovado", "type": "BOOLEAN", "description": "Decisão final"},
                  {"name": "limiteAprovado", "type": "NUMBER", "description": "Limite sugerido"}
                ]
              },
              "ruleType": "DECISION_TABLE",
              "hitPolicy": "PRIORITY",
              "rules": [
                {
                  "id": "regra-vip",
                  "order": 1,
                  "priority": 10,
                  "description": "Aprovação VIP",
                  "enabled": true,
                  "conditions": [
                    {"field": "score", "operator": "GREATER_OR_EQUAL", "value": %d},
                    {"field": "rendaMensal", "operator": "GREATER_OR_EQUAL", "value": 3000.50}
                  ],
                  "outputs": {
                    "aprovado": true,
                    "limiteAprovado": %s
                  }
                }
              ],
              "defaultOutput": {
                "aprovado": false,
                "limiteAprovado": 0
              },
              "checksumSha256": "%s",
              "publishedAt": "%s"
            }
            """.formatted(
                engineKey,
                versionNumber,
                engineKey,
                versionNumber,
                minScore,
                approvedLimit.toPlainString(),
                checksum,
                FIXED_PUBLISHED_AT.toString()
            );
    }
}
