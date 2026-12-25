package com.plataformadecisao.core.enrichment;

import org.junit.jupiter.api.Test;

import java.net.InetAddress;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EnrichmentCoreTest {

    @Test
    void connectorDefinitionAndBindingValidateFields() {
        ConnectorDefinition def = new ConnectorDefinition(
                "bureau-score",
                "Bureau Score",
                "https://api.example.com",
                "/v1/score",
                ConnectorHttpMethod.POST,
                ConnectorAuthType.BEARER_ENV,
                "BUREAU_API_TOKEN",
                500,
                60,
                FallbackPolicy.FAIL_OPEN_DEFAULT,
                Map.of("score", 500),
                Map.of("cpf", "document"),
                Map.of("score", "externalScore"),
                1L
        );
        assertThat(def.connectorKey()).isEqualTo("bureau-score");
        assertThat(def.secretEnvVarName()).isEqualTo("BUREAU_API_TOKEN");

        ConnectorDefinition noAuth = new ConnectorDefinition(
                "public-info",
                "Public Info",
                "https://api.example.com",
                "",
                ConnectorHttpMethod.GET,
                ConnectorAuthType.NONE,
                "IGNORED_WHEN_NONE",
                50,
                0,
                FallbackPolicy.FAIL_CLOSED,
                null,
                null,
                null,
                2L
        );
        assertThat(noAuth.pathTemplate()).isEqualTo("/");
        assertThat(noAuth.secretEnvVarName()).isNull();

        assertThatThrownBy(() -> new ConnectorDefinition("INVALID", "n", "https://a.com", "/",
                ConnectorHttpMethod.GET, ConnectorAuthType.NONE, null, 500, 0, FallbackPolicy.FAIL_CLOSED, Map.of(), Map.of(), Map.of(), 1L))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ConnectorDefinition("bureau-ok", "n", "https://a.com", "/",
                ConnectorHttpMethod.GET, ConnectorAuthType.BEARER_ENV, "not-valid-secret", 500, 0, FallbackPolicy.FAIL_CLOSED, Map.of(), Map.of(), Map.of(), 1L))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ConnectorDefinition("bureau-ok", "n", "https://a.com", "/",
                ConnectorHttpMethod.GET, ConnectorAuthType.NONE, null, 49, 0, FallbackPolicy.FAIL_CLOSED, Map.of(), Map.of(), Map.of(), 1L))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ConnectorDefinition("bureau-ok", "n", "https://a.com", "/",
                ConnectorHttpMethod.GET, ConnectorAuthType.NONE, null, 3001, 0, FallbackPolicy.FAIL_CLOSED, Map.of(), Map.of(), Map.of(), 1L))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ConnectorDefinition("bureau-ok", "n", "https://a.com", "/",
                ConnectorHttpMethod.GET, ConnectorAuthType.NONE, null, 500, 3601, FallbackPolicy.FAIL_CLOSED, Map.of(), Map.of(), Map.of(), 1L))
                .isInstanceOf(IllegalArgumentException.class);

        ConnectorBinding binding = new ConnectorBinding("bureau-score", 0, true, Map.of("score", "score"));
        assertThat(binding.enabled()).isTrue();
        assertThatThrownBy(() -> new ConnectorBinding("Bad_Key", 0, true, Map.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ConnectorBinding("bureau-score", -1, true, Map.of()))
                .isInstanceOf(IllegalArgumentException.class);

        EnrichmentOutcome outcome = new EnrichmentOutcome(Map.of("score", 700), List.of("w1"), true, false, "bureau-score");
        assertThat(outcome.cacheHit()).isTrue();
        assertThat(outcome.warnings()).containsExactly("w1");
    }

    @Test
    void ssrfValidatorAllowsHttpsAllowlistedAndLocalWhenConfigured() {
        URI valid = SsrfUrlValidator.validateUrl(
                "https://score.parceiro.com",
                "/v1/consulta",
                Set.of("*.parceiro.com"),
                false
        );
        assertThat(valid).hasToString("https://score.parceiro.com/v1/consulta");

        URI localAllowed = SsrfUrlValidator.validateUrl(
                "http://127.0.0.1:8090",
                "api/score",
                Set.of("127.0.0.1"),
                true
        );
        assertThat(localAllowed).hasToString("http://127.0.0.1:8090/api/score");

        URI exactMatch = SsrfUrlValidator.validateUrl(
                "https://api.vendor.io/",
                "/check",
                Set.of("api.vendor.io"),
                false
        );
        assertThat(exactMatch).hasToString("https://api.vendor.io/check");
    }

    @Test
    void ssrfValidatorBlocksHttpPrivateMetadataTraversalAndOutOfAllowlist() {
        assertThatThrownBy(() -> SsrfUrlValidator.validateUrl("http://api.example.com", "/", Set.of("api.example.com"), false))
                .hasMessageContaining("SSRF_POLICY_VIOLATION");
        assertThatThrownBy(() -> SsrfUrlValidator.validateUrl("https://api.evil.com", "/", Set.of("api.example.com"), false))
                .hasMessageContaining("SSRF_POLICY_VIOLATION");
        assertThatThrownBy(() -> SsrfUrlValidator.validateUrl("https://user:pass@api.example.com", "/", Set.of("api.example.com"), false))
                .hasMessageContaining("SSRF_POLICY_VIOLATION");
        assertThatThrownBy(() -> SsrfUrlValidator.validateUrl("https://api.example.com#frag", "/", Set.of("api.example.com"), false))
                .hasMessageContaining("SSRF_POLICY_VIOLATION");
        assertThatThrownBy(() -> SsrfUrlValidator.validateUrl("https://api.example.com", "/../admin", Set.of("api.example.com"), false))
                .hasMessageContaining("SSRF_POLICY_VIOLATION");
        assertThatThrownBy(() -> SsrfUrlValidator.validateUrl("https://api.example.com", "//evil.com", Set.of("api.example.com"), false))
                .hasMessageContaining("SSRF_POLICY_VIOLATION");
        assertThatThrownBy(() -> SsrfUrlValidator.validateUrl("https://api.example.com", "/http://evil.com", Set.of("api.example.com"), false))
                .hasMessageContaining("SSRF_POLICY_VIOLATION");
        assertThatThrownBy(() -> SsrfUrlValidator.validateUrl("https://127.0.0.1", "/", Set.of(), false))
                .hasMessageContaining("SSRF_POLICY_VIOLATION");
        assertThatThrownBy(() -> SsrfUrlValidator.validateUrl("https://169.254.169.254", "/latest/meta-data", Set.of(), true))
                .hasMessageContaining("SSRF_POLICY_VIOLATION");
        assertThatThrownBy(() -> SsrfUrlValidator.validateUrl("https://10.0.0.5", "/", Set.of(), true))
                .hasMessageContaining("SSRF_POLICY_VIOLATION");
        assertThatThrownBy(() -> SsrfUrlValidator.validateUrl("https://localhost", "/", Set.of(), false))
                .hasMessageContaining("SSRF_POLICY_VIOLATION");
    }

    @Test
    void ssrfValidatorBlocksResolvedPrivateAndReservedAddresses() throws Exception {
        assertThatThrownBy(() -> SsrfUrlValidator.validateResolvedAddress(InetAddress.getByName("127.0.0.1"), false))
                .hasMessageContaining("SSRF_POLICY_VIOLATION");
        SsrfUrlValidator.validateResolvedAddress(InetAddress.getByName("127.0.0.1"), true);

        assertThatThrownBy(() -> SsrfUrlValidator.validateResolvedAddress(InetAddress.getByName("10.1.2.3"), true))
                .hasMessageContaining("SSRF_POLICY_VIOLATION");
        assertThatThrownBy(() -> SsrfUrlValidator.validateResolvedAddress(InetAddress.getByName("172.16.0.1"), true))
                .hasMessageContaining("SSRF_POLICY_VIOLATION");
        assertThatThrownBy(() -> SsrfUrlValidator.validateResolvedAddress(InetAddress.getByName("192.168.1.10"), true))
                .hasMessageContaining("SSRF_POLICY_VIOLATION");
        assertThatThrownBy(() -> SsrfUrlValidator.validateResolvedAddress(InetAddress.getByName("169.254.169.254"), true))
                .hasMessageContaining("SSRF_POLICY_VIOLATION");
        assertThatThrownBy(() -> SsrfUrlValidator.validateResolvedAddress(InetAddress.getByName("100.64.0.1"), true))
                .hasMessageContaining("SSRF_POLICY_VIOLATION");
        assertThatThrownBy(() -> SsrfUrlValidator.validateResolvedAddress(InetAddress.getByName("0.0.0.0"), true))
                .hasMessageContaining("SSRF_POLICY_VIOLATION");
        assertThatThrownBy(() -> SsrfUrlValidator.validateResolvedAddress(InetAddress.getByName("fc00::1"), true))
                .hasMessageContaining("SSRF_POLICY_VIOLATION");
        assertThatThrownBy(() -> SsrfUrlValidator.validateResolvedAddress(null, true))
                .hasMessageContaining("SSRF_POLICY_VIOLATION");

        // Public IP passes
        SsrfUrlValidator.validateResolvedAddress(InetAddress.getByName("8.8.8.8"), false);
    }
}
