package com.plataformadecisao.controlplane.topology.adapter.in.messaging;

/**
 * Exceção permanente lançada quando o envelope de heartbeat recebido no Kafka é malformado ou incompleto.
 */
public class HeartbeatDeserializationException extends RuntimeException {

    public HeartbeatDeserializationException(String message) {
        super(message);
    }

    public HeartbeatDeserializationException(String message, Throwable cause) {
        super(message, cause);
    }
}
