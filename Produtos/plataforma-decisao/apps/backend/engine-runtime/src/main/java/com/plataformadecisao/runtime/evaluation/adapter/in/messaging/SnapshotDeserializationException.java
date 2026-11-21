package com.plataformadecisao.runtime.evaluation.adapter.in.messaging;

/**
 * Exceção permanente indicando payload JSON inválido/corrompido no evento Kafka de publicação.
 */
public class SnapshotDeserializationException extends RuntimeException {

    public SnapshotDeserializationException(String message) {
        super(message);
    }

    public SnapshotDeserializationException(String message, Throwable cause) {
        super(message, cause);
    }
}
