package com.plataformadecisao.controlplane.promotion.adapter.out.crypto;

import com.plataformadecisao.controlplane.promotion.domain.port.out.PromotionPorts.PromotionBundleSignerPort;
import com.plataformadecisao.core.tenant.PromotionBundleCrypto;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class CryptoPromotionBundleSignerAdapter implements PromotionBundleSignerPort {

    private final String algorithm;
    private final String signingKeyId;
    private final String hmacSecret;
    private final PrivateKey edPrivateKey;
    private final PublicKey edPublicKey;

    public CryptoPromotionBundleSignerAdapter(
        @Value("${app.promotion.signature-algorithm:HMAC_SHA256}") String algorithm,
        @Value("${app.promotion.signing-key-id:default-v1}") String signingKeyId,
        @Value("${app.promotion.hmac-secret:local-dev-promotion-signing-secret}") String hmacSecret,
        @Value("${app.promotion.ed25519-private-key-base64:}") String edPrivateBase64,
        @Value("${app.promotion.ed25519-public-key-base64:}") String edPublicBase64
    ) {
        this.algorithm = algorithm == null ? "HMAC_SHA256" : algorithm.trim().toUpperCase();
        this.signingKeyId = signingKeyId;
        this.hmacSecret = hmacSecret;
        this.edPrivateKey = parsePrivateKey(edPrivateBase64);
        this.edPublicKey = parsePublicKey(edPublicBase64);
    }

    @Override
    public String algorithm() {
        return algorithm;
    }

    @Override
    public String signingKeyId() {
        return signingKeyId;
    }

    @Override
    public String sign(byte[] canonicalPayloadBytes) {
        if ("ED25519".equals(algorithm) && edPrivateKey != null) {
            return PromotionBundleCrypto.signEd25519(canonicalPayloadBytes, edPrivateKey);
        }
        return PromotionBundleCrypto.signHmacSha256(canonicalPayloadBytes, hmacSecret);
    }

    @Override
    public boolean verify(byte[] canonicalPayloadBytes, String requestedAlg, String signatureBase64) {
        String alg = requestedAlg == null ? algorithm : requestedAlg.trim().toUpperCase();
        if ("ED25519".equals(alg)) {
            return edPublicKey != null && PromotionBundleCrypto.verifyEd25519(canonicalPayloadBytes, signatureBase64, edPublicKey);
        }
        if ("HMAC_SHA256".equals(alg)) {
            return PromotionBundleCrypto.verifyHmacSha256(canonicalPayloadBytes, signatureBase64, hmacSecret);
        }
        return false;
    }

    private static PrivateKey parsePrivateKey(String b64) {
        if (b64 == null || b64.isBlank()) {
            return null;
        }
        try {
            byte[] decoded = Base64.getDecoder().decode(b64.trim());
            return KeyFactory.getInstance("Ed25519").generatePrivate(new PKCS8EncodedKeySpec(decoded));
        } catch (Exception ex) {
            throw new IllegalStateException("Chave privada Ed25519 inválida.", ex);
        }
    }

    private static PublicKey parsePublicKey(String b64) {
        if (b64 == null || b64.isBlank()) {
            return null;
        }
        try {
            byte[] decoded = Base64.getDecoder().decode(b64.trim());
            return KeyFactory.getInstance("Ed25519").generatePublic(new X509EncodedKeySpec(decoded));
        } catch (Exception ex) {
            throw new IllegalStateException("Chave pública Ed25519 inválida.", ex);
        }
    }
}
