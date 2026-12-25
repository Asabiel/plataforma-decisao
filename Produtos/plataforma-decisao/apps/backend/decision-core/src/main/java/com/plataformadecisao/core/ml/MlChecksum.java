package com.plataformadecisao.core.ml;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;

/**
 * Utilitário determinístico de checksum SHA-256 com verificação em tempo constante (US-028, RN-029).
 */
public final class MlChecksum {

    private MlChecksum() {
    }

    public static String computeSha256(byte[] bytes) {
        if (bytes == null) {
            throw new IllegalArgumentException("Conteúdo binário não pode ser nulo.");
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Algoritmo SHA-256 indisponível na JVM.", e);
        }
    }

    public static boolean verifySha256(byte[] bytes, String expectedHex) {
        if (bytes == null || expectedHex == null || expectedHex.isBlank()) {
            return false;
        }
        String actual = computeSha256(bytes);
        String normalizedExpected = expectedHex.trim().toLowerCase(Locale.ROOT);
        return MessageDigest.isEqual(
            actual.getBytes(StandardCharsets.US_ASCII),
            normalizedExpected.getBytes(StandardCharsets.US_ASCII)
        );
    }
}
