package com.plataformadecisao.runtime.evaluation.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.engine.InvalidEngineKeyException;
import com.plataformadecisao.runtime.evaluation.RuntimeTestFixtures;
import org.junit.jupiter.api.Test;

class RuntimeIdentityTest {

    @Test
    void shouldCreateIdentityWithTrimmedExplicitInstanceId() {
        RuntimeIdentity identity = RuntimeIdentity.create(
            "elegibilidade-credito",
            "  credito-pod-1  ",
            RuntimeTestFixtures.FIXED_STARTED_AT
        );

        assertThat(identity.configuredEngineKey().value()).isEqualTo("elegibilidade-credito");
        assertThat(identity.instanceId()).isEqualTo("credito-pod-1");
        assertThat(identity.startedAt()).isEqualTo(RuntimeTestFixtures.FIXED_STARTED_AT);
    }

    @Test
    void shouldGenerateDeterministicPrefixInstanceIdWhenBlank() {
        RuntimeIdentity identity = RuntimeIdentity.create(
            "alerta-fraude",
            "   ",
            RuntimeTestFixtures.FIXED_STARTED_AT
        );

        assertThat(identity.instanceId())
            .startsWith("alerta-fraude-")
            .hasSize("alerta-fraude-".length() + 8);
    }

    @Test
    void shouldFailFastWhenEngineKeyIsMissingOrInvalid() {
        assertThatThrownBy(() -> RuntimeIdentity.create(null, "pod-1", RuntimeTestFixtures.FIXED_STARTED_AT))
            .isInstanceOf(InvalidEngineKeyException.class);
        assertThatThrownBy(() -> RuntimeIdentity.create("   ", "pod-1", RuntimeTestFixtures.FIXED_STARTED_AT))
            .isInstanceOf(InvalidEngineKeyException.class);
        assertThatThrownBy(() -> RuntimeIdentity.create("Invalid Key!", "pod-1", RuntimeTestFixtures.FIXED_STARTED_AT))
            .isInstanceOf(InvalidEngineKeyException.class);
    }

    @Test
    void shouldRejectInvalidConstructorInvariants() {
        EngineKey key = new EngineKey("elegibilidade-credito");

        assertThatThrownBy(() -> new RuntimeIdentity(null, "pod-1", RuntimeTestFixtures.FIXED_STARTED_AT))
            .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new RuntimeIdentity(key, "  ", RuntimeTestFixtures.FIXED_STARTED_AT))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RuntimeIdentity(key, null, RuntimeTestFixtures.FIXED_STARTED_AT))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RuntimeIdentity(
            key,
            "a".repeat(RuntimeIdentity.MAX_INSTANCE_ID_LENGTH + 1),
            RuntimeTestFixtures.FIXED_STARTED_AT
        )).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RuntimeIdentity(key, "pod-1", null))
            .isInstanceOf(NullPointerException.class);
    }

    @Test
    void shouldAcceptInstanceIdWithExactMaxLength() {
        String exactMax = "x".repeat(RuntimeIdentity.MAX_INSTANCE_ID_LENGTH);
        RuntimeIdentity identity = new RuntimeIdentity(
            new EngineKey("elegibilidade-credito"),
            exactMax,
            RuntimeTestFixtures.FIXED_STARTED_AT
        );

        assertThat(identity.instanceId()).hasSize(RuntimeIdentity.MAX_INSTANCE_ID_LENGTH);
    }
}
