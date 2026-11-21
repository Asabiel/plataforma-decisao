package com.plataformadecisao.core.evaluation;

import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.FieldType;
import com.plataformadecisao.core.engine.InputFieldDefinition;
import com.plataformadecisao.core.engine.OutputFieldDefinition;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InputPayloadValidatorTest {

    private static final EngineContract CONTRACT = new EngineContract(
        List.of(
            new InputFieldDefinition("idade", FieldType.NUMBER, true, null),
            new InputFieldDefinition("uf", FieldType.STRING, true, null),
            new InputFieldDefinition("clienteVip", FieldType.BOOLEAN, false, null),
            new InputFieldDefinition("tags", FieldType.LIST, false, null)
        ),
        List.of(new OutputFieldDefinition("aprovado", FieldType.BOOLEAN, null))
    );

    @Test
    void deveValidarENormalizarCamposObrigatoriosEOpcionaisIgnorandoCamposExtras() {
        Map<String, Object> raw = new HashMap<>();
        raw.put("idade", 28);
        raw.put("uf", "SP");
        raw.put("clienteVip", null);
        raw.put("tags", List.of("OURO", 10, true));
        raw.put("canalExtraDesconhecido", "app-mobile");

        Map<String, Object> normalized = InputPayloadValidator.validateAndNormalize(raw, CONTRACT);

        assertThat(normalized)
            .containsEntry("idade", BigDecimal.valueOf(28))
            .containsEntry("uf", "SP")
            .doesNotContainKey("clienteVip")
            .doesNotContainKey("canalExtraDesconhecido");
        assertThat(normalized.get("tags")).isEqualTo(List.of("OURO", BigDecimal.TEN, true));
    }

    @Test
    void deveRejeitarInputNulo() {
        assertThatThrownBy(() -> InputPayloadValidator.validateAndNormalize(null, CONTRACT))
            .isInstanceOf(InvalidEvaluationInputException.class)
            .satisfies(ex -> {
                InvalidEvaluationInputException err = (InvalidEvaluationInputException) ex;
                assertThat(err.getCode()).isEqualTo("INVALID_EVALUATION_INPUT");
                assertThat(err.getViolations()).extracting(InputViolation::field).containsExactly("input");
            });
    }

    @Test
    void deveAcumularViolacoesParaCamposObrigatoriosAusentesETiposIncompativeis() {
        Map<String, Object> raw = new HashMap<>();
        raw.put("idade", "28"); // String não é aceita para NUMBER
        raw.put("uf", 123);     // Number não é aceito para STRING
        raw.put("clienteVip", "sim");
        raw.put("tags", Arrays.asList("OK", null));

        assertThatThrownBy(() -> InputPayloadValidator.validateAndNormalize(raw, CONTRACT))
            .isInstanceOf(InvalidEvaluationInputException.class)
            .satisfies(ex -> {
                InvalidEvaluationInputException err = (InvalidEvaluationInputException) ex;
                assertThat(err.getViolations())
                    .extracting(InputViolation::field)
                    .containsExactlyInAnyOrder("idade", "uf", "clienteVip", "tags");
            });
    }

    @Test
    void deveRejeitarCamposObrigatoriosFaltantesNaNInfinityEListaNaoColecao() {
        Map<String, Object> raw = new HashMap<>();
        raw.put("idade", Double.NaN);
        // uf omitido (obrigatório)
        raw.put("tags", "nao-e-lista");

        assertThatThrownBy(() -> InputPayloadValidator.validateAndNormalize(raw, CONTRACT))
            .isInstanceOf(InvalidEvaluationInputException.class)
            .satisfies(ex -> {
                InvalidEvaluationInputException err = (InvalidEvaluationInputException) ex;
                assertThat(err.getViolations())
                    .extracting(InputViolation::field)
                    .containsExactlyInAnyOrder("idade", "uf", "tags");
            });
    }
}
