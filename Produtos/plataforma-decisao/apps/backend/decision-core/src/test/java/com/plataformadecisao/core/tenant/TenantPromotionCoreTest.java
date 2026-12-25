package com.plataformadecisao.core.tenant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;

class TenantPromotionCoreTest {

    @Test
    void shouldValidateTenantIdAndDefaultFallback() {
        assertThat(TenantId.DEFAULT.value()).isEqualTo("default");
        assertThat(TenantId.ofNullable(null)).isEqualTo(TenantId.DEFAULT);
        assertThat(TenantId.ofNullable("   ")).isEqualTo(TenantId.DEFAULT);
        assertThat(TenantId.ofNullable(" credito-pf ").value()).isEqualTo("credito-pf");
        assertThat(new TenantId("ab").value()).isEqualTo("ab");
        String len48 = "a".repeat(48);
        assertThat(new TenantId(len48).value()).isEqualTo(len48);

        assertThatThrownBy(() -> new TenantId("")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TenantId("a")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TenantId("a".repeat(49))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TenantId("UPPER")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TenantId("invalid_underscore")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldSignAndVerifyEd25519HmacAndWebhookSignatures() throws Exception {
        byte[] payload = "{\"engine\":\"credito\"}".getBytes(StandardCharsets.UTF_8);
        String checksum = PromotionBundleCrypto.computeCanonicalSha256("{\"engine\":\"credito\"}");
        assertThat(checksum).hasSize(64);

        KeyPair kp = PromotionBundleCrypto.generateEd25519KeyPair();
        String edSig = PromotionBundleCrypto.signEd25519(payload, kp.getPrivate());
        assertThat(PromotionBundleCrypto.verifyEd25519(payload, edSig, kp.getPublic())).isTrue();
        assertThat(PromotionBundleCrypto.verifyEd25519("tampered".getBytes(StandardCharsets.UTF_8), edSig, kp.getPublic())).isFalse();
        assertThat(PromotionBundleCrypto.verifyEd25519(payload, "not-valid-base64!!!", kp.getPublic())).isFalse();
        assertThat(PromotionBundleCrypto.verifyEd25519(payload, "", kp.getPublic())).isFalse();
        assertThat(PromotionBundleCrypto.verifyEd25519(payload, edSig, null)).isFalse();
        assertThat(PromotionBundleCrypto.verifyEd25519(null, edSig, kp.getPublic())).isFalse();
        assertThatThrownBy(() -> PromotionBundleCrypto.computeCanonicalSha256(null)).isInstanceOf(IllegalArgumentException.class);

        String hmacSig = PromotionBundleCrypto.signHmacSha256(payload, "super-secret");
        assertThat(PromotionBundleCrypto.verifyHmacSha256(payload, hmacSig, "super-secret")).isTrue();
        assertThat(PromotionBundleCrypto.verifyHmacSha256(payload, hmacSig, "wrong-secret")).isFalse();
        assertThat(PromotionBundleCrypto.verifyHmacSha256(payload, "", "super-secret")).isFalse();
        assertThat(PromotionBundleCrypto.verifyHmacSha256(payload, hmacSig, "")).isFalse();
        assertThat(PromotionBundleCrypto.verifyHmacSha256(null, hmacSig, "super-secret")).isFalse();
        assertThatThrownBy(() -> PromotionBundleCrypto.signHmacSha256(payload, ""))
            .isInstanceOf(IllegalArgumentException.class);

        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("hook-secret".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String hex = HexFormat.of().formatHex(mac.doFinal(payload));
        assertThat(PromotionBundleCrypto.verifyWebhookHmacSha256Hex(payload, "sha256=" + hex, "hook-secret")).isTrue();
        assertThat(PromotionBundleCrypto.verifyWebhookHmacSha256Hex(payload, hex, "hook-secret")).isTrue();
        assertThat(PromotionBundleCrypto.verifyWebhookHmacSha256Hex(payload, "sha256=deadbeef", "hook-secret")).isFalse();
        assertThat(PromotionBundleCrypto.verifyWebhookHmacSha256Hex(payload, "", "hook-secret")).isFalse();
        assertThat(PromotionBundleCrypto.verifyWebhookHmacSha256Hex(payload, hex, "")).isFalse();
        assertThat(PromotionBundleCrypto.verifyWebhookHmacSha256Hex(null, hex, "hook-secret")).isFalse();

        PromotionBundleManifest manifest = new PromotionBundleManifest(
            null, "b-1", "DEV", "default", "NATIVE", "credito", 1,
            Instant.now(), "alice", Map.of("k", "v"), List.of("conn-1"), List.of("ml-1:1"),
            checksum, "HMAC_SHA256", hmacSig, "default-v1"
        );
        assertThat(manifest.schemaVersion()).isEqualTo("1.0");
        assertThat(manifest.requiredConnectorKeys()).containsExactly("conn-1");
        assertThat(manifest.requiredMlModelRefs()).containsExactly("ml-1:1");

        PromotionBundleManifest emptyManifest = new PromotionBundleManifest(
            "2.0", "b-2", "HML", "default", "NATIVE", "credito", 2,
            Instant.now(), "bob", null, null, null,
            checksum, "ED25519", edSig, "k2"
        );
        assertThat(emptyManifest.schemaVersion()).isEqualTo("2.0");
        assertThat(emptyManifest.payload()).isEmpty();
        assertThat(emptyManifest.requiredConnectorKeys()).isEmpty();
        assertThat(emptyManifest.requiredMlModelRefs()).isEmpty();
    }
}
