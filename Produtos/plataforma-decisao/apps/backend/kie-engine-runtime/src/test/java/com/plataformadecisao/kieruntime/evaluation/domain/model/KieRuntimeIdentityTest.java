package com.plataformadecisao.kieruntime.evaluation.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.engine.InvalidEngineKeyException;
import com.plataformadecisao.kieruntime.evaluation.KieRuntimeTestFixtures;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class KieRuntimeIdentityTest {

    @Test
    @DisplayName("CT-01: Deve criar identidade válida com instanceId explícito e engineType APACHE_KIE_DMN")
    void deveCriarIdentidadeValidaComInstanceIdExplicito() {
        KieRuntimeIdentity identity = KieRuntimeIdentity.create(
            "credito-scorecard-dmn",
            "  kie-replica-1  ",
            KieRuntimeTestFixtures.NOW
        );

        assertThat(identity.configuredEngineKey()).isEqualTo(new EngineKey("credito-scorecard-dmn"));
        assertThat(identity.instanceId()).isEqualTo("kie-replica-1");
        assertThat(identity.startedAt()).isEqualTo(KieRuntimeTestFixtures.NOW);
        assertThat(KieRuntimeIdentity.ENGINE_TYPE).isEqualTo("APACHE_KIE_DMN");
    }

    @Test
    @DisplayName("CT-01: Deve gerar instanceId automático quando omitido ou em branco")
    void deveGerarInstanceIdAutomatico() {
        KieRuntimeIdentity fromNull = KieRuntimeIdentity.create("credito-scorecard-dmn", null, KieRuntimeTestFixtures.NOW);
        KieRuntimeIdentity fromBlank = KieRuntimeIdentity.create("credito-scorecard-dmn", "   ", KieRuntimeTestFixtures.NOW);

        assertThat(fromNull.instanceId()).startsWith("credito-scorecard-dmn-").hasSize("credito-scorecard-dmn-".length() + 8);
        assertThat(fromBlank.instanceId()).startsWith("credito-scorecard-dmn-").hasSize("credito-scorecard-dmn-".length() + 8);
        assertThat(fromNull.instanceId()).isNotEqualTo(fromBlank.instanceId());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "",
        "   ",
        "Credito_1",
        "ab",
        "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
    })
    @DisplayName("CT-01: Deve falhar imediatamente (fail-fast) com ENGINE_KEY inválido (RN-001)")
    void deveFalharComEngineKeyInvalida(String invalidKey) {
        assertThatThrownBy(() -> KieRuntimeIdentity.create(invalidKey, "replica-1", KieRuntimeTestFixtures.NOW))
            .isInstanceOf(InvalidEngineKeyException.class);
    }

    @Test
    @DisplayName("CT-01: Deve validar obrigatoriedade e limite de 120 caracteres para instanceId")
    void deveValidarInvariantesDeInstanceId() {
        EngineKey key = new EngineKey("credito-scorecard-dmn");
        String maxValid = "a".repeat(KieRuntimeIdentity.MAX_INSTANCE_ID_LENGTH);
        String tooLong = "a".repeat(KieRuntimeIdentity.MAX_INSTANCE_ID_LENGTH + 1);

        assertThat(new KieRuntimeIdentity(key, maxValid, KieRuntimeTestFixtures.NOW).instanceId()).isEqualTo(maxValid);

        assertThatThrownBy(() -> new KieRuntimeIdentity(key, tooLong, KieRuntimeTestFixtures.NOW))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new KieRuntimeIdentity(key, "  ", KieRuntimeTestFixtures.NOW))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new KieRuntimeIdentity(key, null, KieRuntimeTestFixtures.NOW))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new KieRuntimeIdentity(null, "rep-1", KieRuntimeTestFixtures.NOW))
            .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new KieRuntimeIdentity(key, "rep-1", null))
            .isInstanceOf(NullPointerException.class);
    }
}
