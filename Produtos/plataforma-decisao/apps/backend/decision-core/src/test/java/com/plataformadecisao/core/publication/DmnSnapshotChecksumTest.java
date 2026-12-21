package com.plataformadecisao.core.publication;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class DmnSnapshotChecksumTest {

    @Test
    @DisplayName("Deve gerar hash SHA-256 hexadecimal de 64 caracteres determinístico incluindo acentuação UTF-8")
    void deveGerarSha256Deterministico() {
        String xml = "<definitions name=\"Crédito\"><!-- versão 1 --></definitions>";

        String hash1 = DmnSnapshotChecksum.computeSha256(xml);
        String hash2 = DmnSnapshotChecksum.computeSha256(xml);
        String altered = DmnSnapshotChecksum.computeSha256("<definitions name=\"Crédito\"><!-- versão 2 --></definitions>");

        assertThat(hash1)
            .matches("[0-9a-f]{64}")
            .isEqualTo(hash2)
            .isNotEqualTo(altered);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t\n"})
    @DisplayName("Deve rejeitar XML nulo ou em branco ao calcular checksum")
    void deveRejeitarXmlNuloOuEmBranco(String invalidXml) {
        assertThatThrownBy(() -> DmnSnapshotChecksum.computeSha256(invalidXml))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("obrigatório");
    }
}
