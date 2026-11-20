package com.plataformadecisao.core.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class EngineContractTest {

    @Test
    @DisplayName("CT-01: Deve criar contrato válido com cópias imutáveis e normalizar textos")
    void shouldCreateValidImmutableContract() {
        List<InputFieldDefinition> inputs = new ArrayList<>();
        inputs.add(new InputFieldDefinition(" idade ", FieldType.NUMBER, true, "  Idade do cliente  "));
        inputs.add(new InputFieldDefinition("tags", FieldType.LIST, false, "   "));

        List<OutputFieldDefinition> outputs = new ArrayList<>();
        outputs.add(new OutputFieldDefinition(" aprovado ", FieldType.BOOLEAN, null));

        EngineContract contract = new EngineContract(inputs, outputs);
        inputs.clear();
        outputs.clear();

        assertThat(contract.inputFields()).hasSize(2);
        assertThat(contract.inputFields().get(0).name()).isEqualTo("idade");
        assertThat(contract.inputFields().get(0).description()).isEqualTo("Idade do cliente");
        assertThat(contract.inputFields().get(1).description()).isNull();
        assertThat(contract.outputFields()).hasSize(1);
        assertThat(contract.outputFields().get(0).name()).isEqualTo("aprovado");
        assertThat(contract.outputFields().get(0).description()).isNull();
    }

    @Test
    @DisplayName("CT-07: Deve aceitar exatamente 50 campos de entrada e 50 campos de saída (limite máximo)")
    void shouldAcceptMaximumFiftyFields() {
        List<InputFieldDefinition> inputs = generateInputs(50);
        List<OutputFieldDefinition> outputs = generateOutputs(50);

        EngineContract contract = new EngineContract(inputs, outputs);

        assertThat(contract.inputFields()).hasSize(50);
        assertThat(contract.outputFields()).hasSize(50);
    }

    @Test
    @DisplayName("CT-07: Deve rejeitar listas nulas ou vazias de entrada e saída com RN-002")
    void shouldRejectEmptyOrNullFieldLists() {
        List<InputFieldDefinition> oneInput = generateInputs(1);
        List<OutputFieldDefinition> oneOutput = generateOutputs(1);

        assertThatThrownBy(() -> new EngineContract(null, oneOutput))
            .isInstanceOf(InvalidEngineContractException.class)
            .satisfies(ex -> {
                InvalidEngineContractException err = (InvalidEngineContractException) ex;
                assertThat(err.getCode()).isEqualTo("RN-002");
                assertThat(err.getField()).isEqualTo("inputFields");
            });

        assertThatThrownBy(() -> new EngineContract(List.of(), oneOutput))
            .isInstanceOf(InvalidEngineContractException.class)
            .satisfies(ex -> {
                InvalidEngineContractException err = (InvalidEngineContractException) ex;
                assertThat(err.getCode()).isEqualTo("RN-002");
                assertThat(err.getField()).isEqualTo("inputFields");
            });

        assertThatThrownBy(() -> new EngineContract(oneInput, null))
            .isInstanceOf(InvalidEngineContractException.class)
            .satisfies(ex -> {
                InvalidEngineContractException err = (InvalidEngineContractException) ex;
                assertThat(err.getCode()).isEqualTo("RN-002");
                assertThat(err.getField()).isEqualTo("outputFields");
            });

        assertThatThrownBy(() -> new EngineContract(oneInput, List.of()))
            .isInstanceOf(InvalidEngineContractException.class)
            .satisfies(ex -> {
                InvalidEngineContractException err = (InvalidEngineContractException) ex;
                assertThat(err.getCode()).isEqualTo("RN-002");
                assertThat(err.getField()).isEqualTo("outputFields");
            });
    }

    @Test
    @DisplayName("CT-07: Deve rejeitar mais de 50 campos de entrada ou saída com RN-002")
    void shouldRejectMoreThanFiftyFields() {
        List<InputFieldDefinition> fiftyOneInputs = generateInputs(51);
        List<OutputFieldDefinition> fiftyOneOutputs = generateOutputs(51);
        List<InputFieldDefinition> oneInput = generateInputs(1);
        List<OutputFieldDefinition> oneOutput = generateOutputs(1);

        assertThatThrownBy(() -> new EngineContract(fiftyOneInputs, oneOutput))
            .isInstanceOf(InvalidEngineContractException.class)
            .satisfies(ex -> {
                InvalidEngineContractException err = (InvalidEngineContractException) ex;
                assertThat(err.getCode()).isEqualTo("RN-002");
                assertThat(err.getField()).isEqualTo("inputFields");
            });

        assertThatThrownBy(() -> new EngineContract(oneInput, fiftyOneOutputs))
            .isInstanceOf(InvalidEngineContractException.class)
            .satisfies(ex -> {
                InvalidEngineContractException err = (InvalidEngineContractException) ex;
                assertThat(err.getCode()).isEqualTo("RN-002");
                assertThat(err.getField()).isEqualTo("outputFields");
            });
    }

    @Test
    @DisplayName("CT-08: Deve rejeitar nomes duplicados case-insensitive em entradas e saídas")
    void shouldRejectDuplicateFieldNamesCaseInsensitive() {
        List<InputFieldDefinition> duplicatedInputs = List.of(
            new InputFieldDefinition("idade", FieldType.NUMBER, true, null),
            new InputFieldDefinition("Idade", FieldType.NUMBER, false, null)
        );
        List<OutputFieldDefinition> oneOutput = generateOutputs(1);

        assertThatThrownBy(() -> new EngineContract(duplicatedInputs, oneOutput))
            .isInstanceOf(InvalidEngineContractException.class)
            .satisfies(ex -> {
                InvalidEngineContractException err = (InvalidEngineContractException) ex;
                assertThat(err.getCode()).isEqualTo("DUPLICATE_CONTRACT_FIELD");
                assertThat(err.getField()).isEqualTo("inputFields");
            });

        List<OutputFieldDefinition> duplicatedOutputs = List.of(
            new OutputFieldDefinition("aprovado", FieldType.BOOLEAN, null),
            new OutputFieldDefinition("APROVADO", FieldType.BOOLEAN, null)
        );
        List<InputFieldDefinition> oneInput = generateInputs(1);

        assertThatThrownBy(() -> new EngineContract(oneInput, duplicatedOutputs))
            .isInstanceOf(InvalidEngineContractException.class)
            .satisfies(ex -> {
                InvalidEngineContractException err = (InvalidEngineContractException) ex;
                assertThat(err.getCode()).isEqualTo("DUPLICATE_CONTRACT_FIELD");
                assertThat(err.getField()).isEqualTo("outputFields");
            });
    }

    @ParameterizedTest(name = "CT-08: Deve rejeitar nome de campo inválido [{0}]")
    @ValueSource(strings = {"", "   ", "1campo", "campo-x", "campo espaco"})
    void shouldRejectInvalidFieldNames(String invalidName) {
        assertThatThrownBy(() -> new InputFieldDefinition(invalidName, FieldType.STRING, true, null))
            .isInstanceOf(InvalidEngineContractException.class)
            .satisfies(ex -> {
                InvalidEngineContractException err = (InvalidEngineContractException) ex;
                assertThat(err.getCode()).isEqualTo("INVALID_CONTRACT_FIELD");
                assertThat(err.getField()).isEqualTo("inputFields.name");
            });

        assertThatThrownBy(() -> new OutputFieldDefinition(invalidName, FieldType.STRING, null))
            .isInstanceOf(InvalidEngineContractException.class)
            .satisfies(ex -> {
                InvalidEngineContractException err = (InvalidEngineContractException) ex;
                assertThat(err.getCode()).isEqualTo("INVALID_CONTRACT_FIELD");
                assertThat(err.getField()).isEqualTo("outputFields.name");
            });
    }

    @Test
    @DisplayName("CT-08: Deve validar campos nulos, tipos nulos e tamanho máximo de descrição (255 vs 256)")
    void shouldValidateNullsTypesAndDescriptionBoundary() {
        assertThatThrownBy(() -> new InputFieldDefinition(null, FieldType.STRING, true, null))
            .isInstanceOf(InvalidEngineContractException.class)
            .satisfies(ex -> assertThat(((InvalidEngineContractException) ex).getCode()).isEqualTo("INVALID_CONTRACT_FIELD"));

        assertThatThrownBy(() -> new InputFieldDefinition("idade", null, true, null))
            .isInstanceOf(InvalidEngineContractException.class)
            .satisfies(ex -> {
                InvalidEngineContractException err = (InvalidEngineContractException) ex;
                assertThat(err.getCode()).isEqualTo("INVALID_CONTRACT_FIELD");
                assertThat(err.getField()).isEqualTo("inputFields.type");
            });

        String exactly255 = "a".repeat(255);
        InputFieldDefinition validMaxDesc = new InputFieldDefinition("a".repeat(64), FieldType.STRING, false, exactly255);
        assertThat(validMaxDesc.description()).hasSize(255);

        String exceeded256 = "a".repeat(256);
        assertThatThrownBy(() -> new InputFieldDefinition("idade", FieldType.STRING, false, exceeded256))
            .isInstanceOf(InvalidEngineContractException.class)
            .satisfies(ex -> {
                InvalidEngineContractException err = (InvalidEngineContractException) ex;
                assertThat(err.getCode()).isEqualTo("INVALID_CONTRACT_FIELD");
                assertThat(err.getField()).isEqualTo("inputFields.description");
            });

        List<InputFieldDefinition> listWithNull = new ArrayList<>();
        listWithNull.add(null);
        List<OutputFieldDefinition> validOutputs = generateOutputs(1);
        assertThatThrownBy(() -> new EngineContract(listWithNull, validOutputs))
            .isInstanceOf(InvalidEngineContractException.class)
            .satisfies(ex -> assertThat(((InvalidEngineContractException) ex).getCode()).isEqualTo("INVALID_CONTRACT_FIELD"));
    }

    private static List<InputFieldDefinition> generateInputs(int count) {
        List<InputFieldDefinition> list = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            list.add(new InputFieldDefinition("input_" + i, FieldType.STRING, i == 0, null));
        }
        return list;
    }

    private static List<OutputFieldDefinition> generateOutputs(int count) {
        List<OutputFieldDefinition> list = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            list.add(new OutputFieldDefinition("output_" + i, FieldType.BOOLEAN, null));
        }
        return list;
    }
}
