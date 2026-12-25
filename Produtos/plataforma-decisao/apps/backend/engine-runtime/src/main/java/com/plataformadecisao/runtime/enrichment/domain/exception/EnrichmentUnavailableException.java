package com.plataformadecisao.runtime.enrichment.domain.exception;

public class EnrichmentUnavailableException extends RuntimeException {
    private final String code = "ENRICHMENT_UNAVAILABLE";

    public EnrichmentUnavailableException(String message) {
        super(message);
    }

    public EnrichmentUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }

    public String getCode() {
        return code;
    }
}
