package com.plataformadecisao.core.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class EngineKeyTest {

    @ParameterizedTest(name = "CT-05: Deve aceitar engineKey válido [{0}]")
    @ValueSource(strings = {
        "abc",
        "a1-b2",
        "elegibilidade-credito",
        "  alerta-fraude  ",
        "a123456789012345678901234567890123456789012345678901234567890123"
    })
    void shouldAcceptValidEngineKeys(String rawKey) {
        EngineKey engineKey = new EngineKey(rawKey);

        assertThat(engineKey.value()).isEqualTo(rawKey.trim());
    }

    @Test
    @DisplayName("CT-04: Deve rejeitar engineKey nulo com código RN-001")
    void shouldRejectNullEngineKey() {
        assertThatThrownBy(() -> new EngineKey(null))
            .isInstanceOf(InvalidEngineKeyException.class)
            .satisfies(ex -> {
                InvalidEngineKeyException invalid = (InvalidEngineKeyException) ex;
                assertThat(invalid.getCode()).isEqualTo("RN-001");
            })
            .hasMessageContaining("RN-001");
    }

    @ParameterizedTest(name = "CT-04: Deve rejeitar engineKey inválido [{0}]")
    @ValueSource(strings = {
        "",
        "   ",
        "ab",
        "a1234567890123456789012345678901234567890123456789012345678901234",
        "Elegibilidade-Credito",
        "alerta_fraude",
        "-motor",
        "motor-",
        "motor--duplo",
        "motor fraude"
    })
    void shouldRejectInvalidEngineKeys(String invalidKey) {
        assertThatThrownBy(() -> new EngineKey(invalidKey))
            .isInstanceOf(InvalidEngineKeyException.class)
            .satisfies(ex -> assertThat(((InvalidEngineKeyException) ex).getCode()).isEqualTo("RN-001"))
            .hasMessageContaining("RN-001");
    }
}
