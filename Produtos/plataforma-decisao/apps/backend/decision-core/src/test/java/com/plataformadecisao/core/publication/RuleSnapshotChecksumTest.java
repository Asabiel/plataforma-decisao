package com.plataformadecisao.core.publication;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.FieldType;
import com.plataformadecisao.core.engine.InputFieldDefinition;
import com.plataformadecisao.core.engine.OutputFieldDefinition;
import com.plataformadecisao.core.rule.ConditionOperator;
import com.plataformadecisao.core.rule.DecisionRule;
import com.plataformadecisao.core.rule.DecisionTableDefinition;
import com.plataformadecisao.core.rule.HitPolicy;
import com.plataformadecisao.core.rule.RuleCondition;
import com.plataformadecisao.core.rule.RuleDefinition;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class RuleSnapshotChecksumTest {

    private static EngineContract sampleContract(String description) {
        return new EngineContract(
            List.of(
                new InputFieldDefinition("scoreCredito", FieldType.NUMBER, true, "Score PF"),
                new InputFieldDefinition("uf", FieldType.STRING, false, null)
            ),
            List.of(
                new OutputFieldDefinition("aprovado", FieldType.BOOLEAN, description),
                new OutputFieldDefinition("limite", FieldType.NUMBER, "Limite")
            )
        );
    }

    @Test
    @DisplayName("Deve gerar SHA-256 determinístico independentemente de ordem de mapa ou escala numérica")
    void shouldBeDeterministicAcrossMapOrderingAndNumericScale() {
        Map<String, Object> outputsA = new LinkedHashMap<>();
        outputsA.put("aprovado", true);
        outputsA.put("limite", new BigDecimal("5000.00"));

        Map<String, Object> outputsB = new LinkedHashMap<>();
        outputsB.put("limite", 5000);
        outputsB.put("aprovado", true);

        Map<String, Object> defaultA = new LinkedHashMap<>();
        defaultA.put("aprovado", false);
        defaultA.put("limite", new BigDecimal("0.0"));

        Map<String, Object> defaultB = new LinkedHashMap<>();
        defaultB.put("limite", 0);
        defaultB.put("aprovado", false);

        DecisionTableDefinition tableA = new DecisionTableDefinition(
            HitPolicy.PRIORITY,
            List.of(new DecisionRule(
                "regra-1",
                0,
                100,
                "Score alto",
                true,
                List.of(new RuleCondition("scoreCredito", ConditionOperator.GREATER_OR_EQUAL, new BigDecimal("750.00"))),
                outputsA
            )),
            defaultA
        );

        DecisionTableDefinition tableB = new DecisionTableDefinition(
            HitPolicy.PRIORITY,
            List.of(new DecisionRule(
                "regra-1",
                0,
                100,
                "Score alto",
                true,
                List.of(new RuleCondition("scoreCredito", ConditionOperator.GREATER_OR_EQUAL, 750)),
                outputsB
            )),
            defaultB
        );

        String hashA = RuleSnapshotChecksum.computeSha256(sampleContract("Aprovado"), tableA);
        String hashB = RuleSnapshotChecksum.computeSha256(sampleContract("Aprovado"), tableB);

        assertThat(hashA)
            .matches("[0-9a-f]{64}")
            .isEqualTo(hashB);
    }

    @Test
    @DisplayName("Deve alterar o checksum quando contrato, hitPolicy, condições, saída padrão ou status enabled mudarem")
    void shouldChangeChecksumWhenContractOrRuleChanges() {
        DecisionTableDefinition baseTable = new DecisionTableDefinition(
            HitPolicy.PRIORITY,
            List.of(new DecisionRule(
                "regra-1",
                0,
                100,
                null,
                true,
                List.of(
                    new RuleCondition("scoreCredito", ConditionOperator.GREATER_OR_EQUAL, 750),
                    new RuleCondition("uf", ConditionOperator.IN, List.of("SP", "RJ"))
                ),
                Map.of("aprovado", true, "limite", 5000)
            )),
            Map.of("aprovado", false, "limite", 0)
        );

        DecisionTableDefinition firstHitTable = new DecisionTableDefinition(
            HitPolicy.FIRST,
            baseTable.rules(),
            baseTable.defaultOutput()
        );

        DecisionTableDefinition disabledTable = new DecisionTableDefinition(
            HitPolicy.PRIORITY,
            List.of(new DecisionRule(
                "regra-1",
                0,
                100,
                null,
                false,
                baseTable.rules().getFirst().conditions(),
                baseTable.rules().getFirst().outputs()
            )),
            baseTable.defaultOutput()
        );

        DecisionTableDefinition noDefaultTable = new DecisionTableDefinition(
            HitPolicy.PRIORITY,
            baseTable.rules(),
            null
        );

        String baseHash = RuleSnapshotChecksum.computeSha256(sampleContract("Aprovado"), baseTable);
        String contractChangedHash = RuleSnapshotChecksum.computeSha256(sampleContract("Alterado"), baseTable);
        String firstHitHash = RuleSnapshotChecksum.computeSha256(sampleContract("Aprovado"), firstHitTable);
        String disabledHash = RuleSnapshotChecksum.computeSha256(sampleContract("Aprovado"), disabledTable);
        String noDefaultHash = RuleSnapshotChecksum.computeSha256(sampleContract("Aprovado"), noDefaultTable);

        assertThat(baseHash)
            .isNotEqualTo(contractChangedHash)
            .isNotEqualTo(firstHitHash)
            .isNotEqualTo(disabledHash)
            .isNotEqualTo(noDefaultHash);
    }

    @Test
    @DisplayName("Deve normalizar zero negativo e positivo e rejeitar argumentos nulos")
    void shouldNormalizeSignedZeroAndRejectNullArguments() {
        EngineContract contract = sampleContract("Out");
        DecisionTableDefinition zeroPos = new DecisionTableDefinition(
            HitPolicy.FIRST,
            List.of(new DecisionRule(
                "regra-zero",
                0,
                1,
                "Zero",
                true,
                List.of(new RuleCondition("scoreCredito", ConditionOperator.EQUALS, 0)),
                Map.of("aprovado", true, "limite", 0)
            )),
            Map.of("aprovado", false, "limite", new BigDecimal("0.00"))
        );
        DecisionTableDefinition zeroNeg = new DecisionTableDefinition(
            HitPolicy.FIRST,
            List.of(new DecisionRule(
                "regra-zero",
                0,
                1,
                "Zero",
                true,
                List.of(new RuleCondition("scoreCredito", ConditionOperator.EQUALS, -0.0d)),
                Map.of("aprovado", true, "limite", new BigDecimal("-0.0"))
            )),
            Map.of("aprovado", false, "limite", -0.0d)
        );

        assertThat(RuleSnapshotChecksum.computeSha256(contract, zeroPos))
            .isEqualTo(RuleSnapshotChecksum.computeSha256(contract, zeroNeg));

        assertThatThrownBy(() -> RuleSnapshotChecksum.computeSha256(null, zeroPos))
            .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> RuleSnapshotChecksum.computeSha256(contract, null))
            .isInstanceOf(NullPointerException.class);

        DecisionTableDefinition changedOrder = new DecisionTableDefinition(
            HitPolicy.FIRST,
            List.of(new DecisionRule("regra-zero", 1, 1, "Zero", true,
                zeroPos.rules().getFirst().conditions(), zeroPos.rules().getFirst().outputs())),
            zeroPos.defaultOutput()
        );
        DecisionTableDefinition changedPriority = new DecisionTableDefinition(
            HitPolicy.FIRST,
            List.of(new DecisionRule("regra-zero", 0, 9, "Zero", true,
                zeroPos.rules().getFirst().conditions(), zeroPos.rules().getFirst().outputs())),
            zeroPos.defaultOutput()
        );
        DecisionTableDefinition changedDesc = new DecisionTableDefinition(
            HitPolicy.FIRST,
            List.of(new DecisionRule("regra-zero", 0, 1, "Outra", true,
                zeroPos.rules().getFirst().conditions(), zeroPos.rules().getFirst().outputs())),
            zeroPos.defaultOutput()
        );
        String baseZero = RuleSnapshotChecksum.computeSha256(contract, zeroPos);
        assertThat(baseZero)
            .isNotEqualTo(RuleSnapshotChecksum.computeSha256(contract, changedOrder))
            .isNotEqualTo(RuleSnapshotChecksum.computeSha256(contract, changedPriority))
            .isNotEqualTo(RuleSnapshotChecksum.computeSha256(contract, changedDesc));
    }
}
