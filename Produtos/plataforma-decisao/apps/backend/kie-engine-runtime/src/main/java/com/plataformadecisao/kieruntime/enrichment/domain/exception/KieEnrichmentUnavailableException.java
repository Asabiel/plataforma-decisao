package com.plataformadecisao.kieruntime.enrichment.domain.exception;

public class KieEnrichmentUnavailableException extends RuntimeException {
    private final String code = "ENRICHMENT_UNAVAILABLE";

    public KieEnrichmentUnavailableException(String message) {
        super(message);
    }

    public String getCode() {
        return code;
    }
}
