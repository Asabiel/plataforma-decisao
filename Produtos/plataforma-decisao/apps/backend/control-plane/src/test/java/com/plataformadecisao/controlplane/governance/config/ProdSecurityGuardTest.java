package com.plataformadecisao.controlplane.governance.config;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class ProdSecurityGuardTest {

    @Test
    @DisplayName("Deve abortar inicialização em perfil prod com app.security.enabled=false (RN-022)")
    void deveAbortarEmProdSemSeguranca() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod");
        ProdSecurityGuard guard = new ProdSecurityGuard(env, false);

        assertThatThrownBy(guard::verify)
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("APP_SECURITY_ENABLED=true");
    }

    @Test
    @DisplayName("Deve permitir inicialização em prod com segurança habilitada ou em perfil local")
    void devePermitirConfiguracaoValida() {
        MockEnvironment prod = new MockEnvironment();
        prod.setActiveProfiles("prod");
        assertThatCode(() -> new ProdSecurityGuard(prod, true).verify()).doesNotThrowAnyException();

        MockEnvironment local = new MockEnvironment();
        local.setActiveProfiles("local");
        assertThatCode(() -> new ProdSecurityGuard(local, false).verify()).doesNotThrowAnyException();
    }
}
