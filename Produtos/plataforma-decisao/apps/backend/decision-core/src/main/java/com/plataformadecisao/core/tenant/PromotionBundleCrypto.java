package com.plataformadecisao.core.tenant;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Primitivas criptográficas para assinatura de pacotes de promoção ({@code Ed25519}/{@code HMAC-SHA256})
 * e verificação constant-time de webhooks GitOps (US-030, RN-031).
 */
public final class PromotionBundleCrypto {

    private static final String HMAC_SHA256 = "HmacSHA256";

    private PromotionBundleCrypto() {
    }

    public static String computeCanonicalSha256(String canonicalJson) {
        if (canonicalJson == null) {
            throw new IllegalArgumentException("Payload canônico não pode ser nulo.");
        }
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(canonicalJson.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponível na JVM.", e);
        }
    }

    public static KeyPair generateEd25519KeyPair() {
        try {
            KeyPairGenerator kpg = KeyPairGenerator.getInstance("Ed25519");
            return kpg.generateKeyPair();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Ed25519 indisponível na JVM.", e);
        }
    }

    public static String signEd25519(byte[] data, PrivateKey privateKey) {
        try {
            Signature sig = Signature.getInstance("Ed25519");
            sig.initSign(privateKey);
            sig.update(data);
            return Base64.getEncoder().encodeToString(sig.sign());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Falha ao assinar pacote com Ed25519.", e);
        }
    }

    public static boolean verifyEd25519(byte[] data, String signatureBase64, PublicKey publicKey) {
        if (data == null || signatureBase64 == null || signatureBase64.isBlank() || publicKey == null) {
            return false;
        }
        try {
            byte[] sigBytes = Base64.getDecoder().decode(signatureBase64.trim());
            Signature sig = Signature.getInstance("Ed25519");
            sig.initVerify(publicKey);
            sig.update(data);
            return sig.verify(sigBytes);
        } catch (IllegalArgumentException | GeneralSecurityException ignored) {
            return false;
        }
    }

    public static String signHmacSha256(byte[] data, String secret) {
        if (data == null || secret == null || secret.isBlank()) {
            throw new IllegalArgumentException("Dados e segredo HMAC não podem ser vazios.");
        }
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_SHA256));
            return Base64.getEncoder().encodeToString(mac.doFinal(data));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Falha ao assinar payload com HMAC-SHA256.", e);
        }
    }

    public static boolean verifyHmacSha256(byte[] data, String signatureBase64, String secret) {
        if (data == null || signatureBase64 == null || signatureBase64.isBlank() || secret == null || secret.isBlank()) {
            return false;
        }
        String expected = signHmacSha256(data, secret);
        return MessageDigest.isEqual(
            expected.getBytes(StandardCharsets.US_ASCII),
            signatureBase64.trim().getBytes(StandardCharsets.US_ASCII)
        );
    }

    public static boolean verifyWebhookHmacSha256Hex(byte[] payload, String headerSignature, String secret) {
        if (payload == null || headerSignature == null || headerSignature.isBlank() || secret == null || secret.isBlank()) {
            return false;
        }
        String normalized = headerSignature.trim().toLowerCase(Locale.ROOT);
        if (normalized.startsWith("sha256=")) {
            normalized = normalized.substring("sha256=".length());
        }
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_SHA256));
            String expectedHex = HexFormat.of().formatHex(mac.doFinal(payload));
            return MessageDigest.isEqual(
                expectedHex.getBytes(StandardCharsets.US_ASCII),
                normalized.getBytes(StandardCharsets.US_ASCII)
            );
        } catch (GeneralSecurityException ignored) {
            return false;
        }
    }
}
