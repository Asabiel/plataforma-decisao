package com.plataformadecisao.core.enrichment;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Set;

/**
 * Validação pura anti-SSRF para URLs de conectores e IPs pós-resolução DNS (US-027, RN-028).
 */
public final class SsrfUrlValidator {

    private SsrfUrlValidator() {}

    public static URI validateUrl(
            String baseUrl,
            String pathTemplate,
            Set<String> allowedHosts,
            boolean allowHttpLocal
    ) {
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new IllegalArgumentException("SSRF_POLICY_VIOLATION: baseUrl é obrigatória");
        }
        String normalizedBase = baseUrl.trim();
        String normalizedPath = (pathTemplate == null || pathTemplate.isBlank()) ? "/" : pathTemplate.trim();

        if (normalizedPath.contains("..") || normalizedPath.contains("\\") || normalizedPath.startsWith("//")) {
            throw new IllegalArgumentException("SSRF_POLICY_VIOLATION: pathTemplate contém sequência não permitida");
        }
        if (normalizedPath.contains("://")) {
            throw new IllegalArgumentException("SSRF_POLICY_VIOLATION: pathTemplate não pode conter esquema");
        }

        URI baseUri;
        try {
            baseUri = new URI(normalizedBase);
        } catch (URISyntaxException ex) {
            throw new IllegalArgumentException("SSRF_POLICY_VIOLATION: baseUrl inválida");
        }

        String scheme = baseUri.getScheme() == null ? "" : baseUri.getScheme().toLowerCase(Locale.ROOT);
        String host = baseUri.getHost() == null ? "" : baseUri.getHost().toLowerCase(Locale.ROOT);
        if (host.isBlank()) {
            throw new IllegalArgumentException("SSRF_POLICY_VIOLATION: host ausente na URL");
        }
        if (baseUri.getUserInfo() != null) {
            throw new IllegalArgumentException("SSRF_POLICY_VIOLATION: credenciais embutidas na URL não são permitidas");
        }
        if (baseUri.getFragment() != null) {
            throw new IllegalArgumentException("SSRF_POLICY_VIOLATION: fragmentos não são permitidos na URL");
        }

        boolean isLocalName = isLoopbackName(host);
        if ("https".equals(scheme)) {
            // ok
        } else if ("http".equals(scheme) && allowHttpLocal && isLocalName) {
            // ok apenas em perfil local explícito
        } else {
            throw new IllegalArgumentException("SSRF_POLICY_VIOLATION: somente HTTPS é permitido para conectores");
        }

        if (allowedHosts != null && !allowedHosts.isEmpty() && !isHostAllowed(host, allowedHosts)) {
            throw new IllegalArgumentException("SSRF_POLICY_VIOLATION: host fora da allowlist configurada: " + host);
        }

        if (isLiteralIpOrLocalBlocked(host, allowHttpLocal)) {
            throw new IllegalArgumentException("SSRF_POLICY_VIOLATION: destino reservado/privado bloqueado: " + host);
        }

        String joinedPath = normalizedPath.startsWith("/") ? normalizedPath : "/" + normalizedPath;
        String baseWithoutTrailingSlash = normalizedBase.endsWith("/")
                ? normalizedBase.substring(0, normalizedBase.length() - 1)
                : normalizedBase;
        try {
            URI combined = new URI(baseWithoutTrailingSlash + joinedPath);
            if (!host.equalsIgnoreCase(combined.getHost())) {
                throw new IllegalArgumentException("SSRF_POLICY_VIOLATION: combinação baseUrl + pathTemplate alterou o host");
            }
            return combined;
        } catch (URISyntaxException ex) {
            throw new IllegalArgumentException("SSRF_POLICY_VIOLATION: URI final inválida");
        }
    }

    public static void validateResolvedAddress(InetAddress address, boolean allowHttpLocal) {
        if (address == null) {
            throw new IllegalArgumentException("SSRF_POLICY_VIOLATION: endereço IP resolvido é nulo");
        }
        if (address.isLoopbackAddress()) {
            if (allowHttpLocal) {
                return;
            }
            throw new IllegalArgumentException("SSRF_POLICY_VIOLATION: endereço loopback bloqueado");
        }
        if (address.isAnyLocalAddress()
                || address.isLinkLocalAddress()
                || address.isSiteLocalAddress()
                || address.isMulticastAddress()) {
            throw new IllegalArgumentException("SSRF_POLICY_VIOLATION: endereço reservado/privado/metadata bloqueado");
        }
        byte[] bytes = address.getAddress();
        if (address instanceof Inet4Address && bytes.length == 4) {
            int b0 = bytes[0] & 0xFF;
            int b1 = bytes[1] & 0xFF;
            // Carrier-grade NAT 100.64.0.0/10
            if (b0 == 100 && b1 >= 64 && b1 <= 127) {
                throw new IllegalArgumentException("SSRF_POLICY_VIOLATION: endereço CGNAT bloqueado");
            }
        }
        if (address instanceof Inet6Address && bytes.length == 16) {
            int b0 = bytes[0] & 0xFF;
            // Unique Local Address fc00::/7
            if ((b0 & 0xFE) == 0xFC) {
                throw new IllegalArgumentException("SSRF_POLICY_VIOLATION: endereço IPv6 ULA bloqueado");
            }
        }
    }

    private static boolean isLoopbackName(String host) {
        String unwrapped = stripIpv6Brackets(host);
        return "localhost".equals(unwrapped)
                || "127.0.0.1".equals(unwrapped)
                || "::1".equals(unwrapped);
    }

    private static boolean isLiteralIpOrLocalBlocked(String host, boolean allowHttpLocal) {
        String unwrapped = stripIpv6Brackets(host);
        if ("localhost".equals(unwrapped)) {
            return !allowHttpLocal;
        }
        if ("169.254.169.254".equals(unwrapped) || "metadata.google.internal".equals(unwrapped)) {
            return true;
        }
        if (isIpLiteral(unwrapped)) {
            try {
                validateResolvedAddress(InetAddress.getByName(unwrapped), allowHttpLocal);
            } catch (IllegalArgumentException ex) {
                return true;
            } catch (Exception ex) {
                return true;
            }
        }
        return false;
    }

    private static boolean isIpLiteral(String host) {
        if (host.contains(":")) {
            return true;
        }
        String[] parts = host.split("\\.");
        if (parts.length != 4) {
            return false;
        }
        for (String part : parts) {
            if (part.isEmpty() || part.length() > 3) {
                return false;
            }
            for (int i = 0; i < part.length(); i++) {
                if (!Character.isDigit(part.charAt(i))) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean isHostAllowed(String host, Set<String> allowedHosts) {
        String unwrapped = stripIpv6Brackets(host);
        for (String rawPattern : allowedHosts) {
            if (rawPattern == null || rawPattern.isBlank()) {
                continue;
            }
            String pattern = stripIpv6Brackets(rawPattern.trim().toLowerCase(Locale.ROOT));
            if (pattern.equals(unwrapped)) {
                return true;
            }
            if (pattern.startsWith("*.")) {
                String suffix = pattern.substring(1); // ".example.com"
                if (unwrapped.endsWith(suffix) && unwrapped.length() > suffix.length()) {
                    return true;
                }
            }
        }
        return false;
    }

    private static String stripIpv6Brackets(String host) {
        if (host.startsWith("[") && host.endsWith("]")) {
            return host.substring(1, host.length() - 1);
        }
        return host;
    }
}
