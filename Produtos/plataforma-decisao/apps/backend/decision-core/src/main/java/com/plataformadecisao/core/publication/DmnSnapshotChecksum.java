package com.plataformadecisao.core.publication;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Calcula o checksum SHA-256 determinístico sobre o conteúdo XML DMN em UTF-8,
 * garantindo verificação de integridade idêntica entre publicação e execução (US-012 / US-013).
 */
public final class DmnSnapshotChecksum {

    private static final HexFormat HEX = HexFormat.of();

    private DmnSnapshotChecksum() {
    }

    public static String computeSha256(String dmnXml) {
        if (dmnXml == null || dmnXml.isBlank()) {
            throw new IllegalArgumentException("O conteúdo XML DMN é obrigatório para cálculo do checksum.");
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(dmnXml.getBytes(StandardCharsets.UTF_8));
            return HEX.formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("Algoritmo SHA-256 indisponível na JVM.", ex);
        }
    }
}
