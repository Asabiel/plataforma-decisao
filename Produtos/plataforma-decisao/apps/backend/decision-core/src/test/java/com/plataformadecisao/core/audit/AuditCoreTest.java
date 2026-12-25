package com.plataformadecisao.core.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class AuditCoreTest {

    @Test
    void deveValidarAuditPolicyEMergeDeCampos() {
        AuditPolicy policy = new AuditPolicy(true, 0.5, 30, MaskingStrategy.SHA256_HASH, List.of(" cpf ", "cpf", "email"));
        assertThat(policy.maskedFields()).containsExactly("cpf", "email");
        assertThat(policy.maskedFieldSet()).containsExactlyInAnyOrder("cpf", "email");
        assertThat(policy.mergeMaskedFields(List.of("email", "telefone")).maskedFields())
            .containsExactly("cpf", "email", "telefone");
        assertThat(policy.mergeMaskedFields(List.of())).isSameAs(policy);

        assertThatThrownBy(() -> new AuditPolicy(true, -0.1, 30, MaskingStrategy.REDACT, List.of()))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AuditPolicy(true, 1.1, 30, MaskingStrategy.REDACT, List.of()))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AuditPolicy(true, Double.NaN, 30, MaskingStrategy.REDACT, List.of()))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AuditPolicy(true, Double.POSITIVE_INFINITY, 30, MaskingStrategy.REDACT, List.of()))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AuditPolicy(true, 1.0, 0, MaskingStrategy.REDACT, List.of()))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AuditPolicy(true, 1.0, 3651, MaskingStrategy.REDACT, List.of()))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AuditPolicy(true, 1.0, 30, MaskingStrategy.REDACT, List.of("  ")))
            .isInstanceOf(IllegalArgumentException.class);

        AuditPolicy bounds = new AuditPolicy(true, 0.0, 1, null, null);
        assertThat(bounds.maskingMode()).isEqualTo(MaskingStrategy.REDACT);
        assertThat(bounds.maskedFields()).isEmpty();
        assertThat(bounds.maskedFieldSet()).isEmpty();
        AuditPolicy upper = new AuditPolicy(true, 1.0, 3650, MaskingStrategy.NONE, List.of());
        assertThat(upper.sampleRate()).isEqualTo(1.0);
        assertThat(upper.retentionDays()).isEqualTo(3650);
    }

    @Test
    void deveMascararCamposSimplesAninhadosEListasSemMutarOrigem() {
        Map<String, Object> cliente = new LinkedHashMap<>();
        cliente.put("cpf", "12345678900");
        cliente.put("nome", "Alice");
        cliente.put("nulo", null);
        Map<String, Object> source = new LinkedHashMap<>();
        source.put("cliente", cliente);
        source.put("score", 750);
        source.put("contatos", List.of(Map.of("cpf", "99988877766", "tipo", "TITULAR")));

        Map<String, Object> redacted = PiiMasker.maskMap(source, Set.of("cliente.cpf", "cpf"), MaskingStrategy.REDACT, "salt");
        assertThat(((Map<?, ?>) redacted.get("cliente")).get("cpf")).isEqualTo("***");
        assertThat(((Map<?, ?>) redacted.get("cliente")).get("nome")).isEqualTo("Alice");
        assertThat(((Map<?, ?>) redacted.get("cliente")).get("nulo")).isNull();
        assertThat(redacted.get("score")).isEqualTo(750);
        assertThat(((Map<?, ?>) ((List<?>) redacted.get("contatos")).getFirst()).get("cpf")).isEqualTo("***");
        assertThat(((Map<?, ?>) source.get("cliente")).get("cpf")).isEqualTo("12345678900");

        Map<String, Object> hashed = PiiMasker.maskMap(source, Set.of("cliente.cpf"), MaskingStrategy.SHA256_HASH, "my-salt");
        String hashVal = String.valueOf(((Map<?, ?>) hashed.get("cliente")).get("cpf"));
        assertThat(hashVal).startsWith("sha256:").doesNotContain("12345678900");
        assertThat(hashVal).hasSize("sha256:".length() + 64);

        Map<String, Object> hashedOtherSalt = PiiMasker.maskMap(source, Set.of("cliente.cpf"), MaskingStrategy.SHA256_HASH, "other");
        assertThat(((Map<?, ?>) hashedOtherSalt.get("cliente")).get("cpf")).isNotEqualTo(hashVal);

        Map<String, Object> unmasked = PiiMasker.maskMap(source, Set.of("cliente.cpf"), MaskingStrategy.NONE, "salt");
        assertThat(((Map<?, ?>) unmasked.get("cliente")).get("cpf")).isEqualTo("12345678900");
    }

    @Test
    void deveLimitarProfundidadeEMapVazio() {
        assertThat(PiiMasker.maskMap(null, Set.of("cpf"), MaskingStrategy.REDACT, "s")).isEmpty();
        assertThat(PiiMasker.maskMap(Map.of(), Set.of("cpf"), MaskingStrategy.REDACT, "s")).isEmpty();

        Map<String, Object> nested = Map.of("leaf", "ok");
        for (int i = 0; i < 20; i++) {
            nested = Map.of("lvl" + i, nested);
        }
        Map<String, Object> masked = PiiMasker.maskMap(nested, Set.of("cpf"), MaskingStrategy.REDACT, "s");
        assertThat(masked).isNotEmpty();

        // Chave nula, estratégia nula, salt nulo, fieldPaths nulo e lista com null
        Map<String, Object> withNullKey = new LinkedHashMap<>();
        withNullKey.put(null, "ignored");
        withNullKey.put("cpf", "123");
        List<Object> listWithNull = new java.util.ArrayList<>();
        listWithNull.add(null);
        listWithNull.add("item");
        withNullKey.put("items", listWithNull);
        Map<String, Object> maskedNulls = PiiMasker.maskMap(withNullKey, Set.of("cpf"), null, null);
        assertThat(maskedNulls).doesNotContainKey(null);
        assertThat(maskedNulls.get("cpf")).isEqualTo("***");
        assertThat(maskedNulls.get("items")).isEqualTo(listWithNull);
        assertThat(PiiMasker.maskMap(withNullKey, null, MaskingStrategy.REDACT, "s").get("cpf")).isEqualTo("123");

        // Lista profunda além de MAX_DEPTH
        Object deepList = "leaf";
        for (int i = 0; i < 18; i++) {
            deepList = List.of(deepList);
        }
        Map<String, Object> deepMap = PiiMasker.maskMap(Map.of("arr", deepList), Set.of(), MaskingStrategy.REDACT, "s");
        assertThat(deepMap).containsKey("arr");
    }

    @Test
    void deveValidarDecisionAuditRecord() {
        Instant now = Instant.parse("2026-12-25T12:00:00Z");
        DecisionAuditRecord record = new DecisionAuditRecord(
            "dec-1", "corr-1", "NATIVE", "credito-pf", 2, " ", "inst-1", true, "r1", false, -1.0, null, null, null, now
        );
        assertThat(record.variant()).isEqualTo("CHAMPION");
        assertThat(record.evaluationTimeMs()).isEqualTo(0.0);
        assertThat(record.inputMasked()).isEmpty();
        assertThat(record.outputMasked()).isEmpty();
        assertThat(record.trace()).isEmpty();

        DecisionAuditRecord populated = new DecisionAuditRecord(
            "dec-2", "corr-2", "NATIVE", "credito-pf", 1, " CHALLENGER ", "inst-1", true, "r1", false, 1.5,
            Map.of("score", 700), Map.of("decisao", "APROVADO"), List.of(Map.of("ruleId", "r1")), now
        );
        assertThat(populated.variant()).isEqualTo("CHALLENGER");
        assertThat(populated.inputMasked()).containsEntry("score", 700);
        assertThat(populated.outputMasked()).containsEntry("decisao", "APROVADO");
        assertThat(populated.trace()).hasSize(1);

        assertThatThrownBy(() -> new DecisionAuditRecord(" ", "c", "NATIVE", "k", 1, "CHAMPION", "i", true, "r", false, 1.0, Map.of(), Map.of(), List.of(), now))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new DecisionAuditRecord("d", "c", " ", "k", 1, "CHAMPION", "i", true, "r", false, 1.0, Map.of(), Map.of(), List.of(), now))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new DecisionAuditRecord("d", "c", "NATIVE", " ", 1, "CHAMPION", "i", true, "r", false, 1.0, Map.of(), Map.of(), List.of(), now))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new DecisionAuditRecord("d", "c", "NATIVE", "k", 0, "CHAMPION", "i", true, "r", false, 1.0, Map.of(), Map.of(), List.of(), now))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
