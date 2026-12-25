package com.plataformadecisao.controlplane.ai.application.service;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Sanitizador determinístico de PII antes de envio a provedores LLM ou gravação em auditoria (US-029, RN-030).
 */
public final class PromptPiiSanitizer {

    private static final Pattern CPF = Pattern.compile("\\b\\d{3}\\.?\\d{3}\\.?\\d{3}-?\\d{2}\\b");
    private static final Pattern CNPJ = Pattern.compile("\\b\\d{2}\\.?\\d{3}\\.?\\d{3}/?\\d{4}-?\\d{2}\\b");
    private static final Pattern EMAIL = Pattern.compile("[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}");
    private static final Pattern CARD = Pattern.compile("\\b(?:\\d[ -]*?){13,16}\\b");
    private static final Pattern PHONE = Pattern.compile("\\b(?:\\+?55\\s?)?\\(?\\d{2}\\)?\\s?9?\\d{4}-?\\d{4}\\b");

    private PromptPiiSanitizer() {
    }

    public record SanitizedPrompt(String text, int redactedCount) {
    }

    public static SanitizedPrompt sanitize(String raw) {
        if (raw == null || raw.isBlank()) {
            return new SanitizedPrompt("", 0);
        }
        int total = 0;
        Replacement r;
        r = replaceAll(raw, EMAIL, "[REDACTED_EMAIL]"); total += r.count();
        r = replaceAll(r.text(), CNPJ, "[REDACTED_CNPJ]"); total += r.count();
        r = replaceAll(r.text(), CPF, "[REDACTED_CPF]"); total += r.count();
        r = replaceAll(r.text(), PHONE, "[REDACTED_PHONE]"); total += r.count();
        r = replaceAll(r.text(), CARD, "[REDACTED_CARD]"); total += r.count();
        return new SanitizedPrompt(r.text(), total);
    }

    private static Replacement replaceAll(String input, Pattern pattern, String token) {
        Matcher matcher = pattern.matcher(input);
        int count = 0;
        StringBuilder sb = new StringBuilder();
        while (matcher.find()) {
            matcher.appendReplacement(sb, Matcher.quoteReplacement(token));
            count++;
        }
        matcher.appendTail(sb);
        return new Replacement(sb.toString(), count);
    }

    private record Replacement(String text, int count) {
    }
}
