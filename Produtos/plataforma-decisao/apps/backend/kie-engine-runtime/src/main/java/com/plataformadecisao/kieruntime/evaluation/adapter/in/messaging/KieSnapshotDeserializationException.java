package com.plataformadecisao.kieruntime.evaluation.adapter.in.messaging;

/**
 * Lançada quando o payload JSON HTTP de bootstrap ou envelope Kafka DMN está malformado ou incompleto.
 */
public class KieSnapshotDeserializationException extends RuntimeException {

    public KieSnapshotDeserializationException(String message) {
        super(message);
    }

    public KieSnapshotDeserializationException(String message, Throwable cause) {
        super(message, cause);
    }
}
