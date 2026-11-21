package com.plataformadecisao.controlplane.topology.adapter.in.messaging;

import com.plataformadecisao.controlplane.engine.domain.exception.InvalidEngineMetadataException;
import com.plataformadecisao.core.engine.InvalidEngineKeyException;
import org.apache.kafka.common.TopicPartition;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.serializer.DeserializationException;
import org.springframework.util.backoff.ExponentialBackOff;

/**
 * Configura backoff exponencial e encaminhamento automático à DLT ({@code runtime.heartbeat.v1-dlt})
 * para mensagens corrompidas ou inválidas no consumidor de topologia (CT-06).
 */
@Configuration
public class TopologyKafkaConfig {

    @Bean
    CommonErrorHandler topologyKafkaErrorHandler(
        ObjectProvider<KafkaOperations<?, ?>> kafkaOperationsProvider,
        @Value("${app.kafka.topics.runtime-heartbeat-dlt:plataforma-decisao.runtime.heartbeat.v1-dlt}") String dltTopic,
        @Value("${app.topology.consumer.retry.initial-interval-ms:1000}") long initialIntervalMs,
        @Value("${app.topology.consumer.retry.multiplier:2.0}") double multiplier,
        @Value("${app.topology.consumer.retry.max-attempts:3}") int maxAttempts
    ) {
        KafkaOperations<?, ?> kafkaOperations = kafkaOperationsProvider.getIfAvailable();
        ExponentialBackOff backOff = new ExponentialBackOff(initialIntervalMs, multiplier);
        backOff.setMaxAttempts(maxAttempts);

        DefaultErrorHandler errorHandler = kafkaOperations != null
            ? new DefaultErrorHandler(
                new DeadLetterPublishingRecoverer(kafkaOperations, (record, ex) -> new TopicPartition(dltTopic, -1)),
                backOff
            )
            : new DefaultErrorHandler(backOff);

        errorHandler.addNotRetryableExceptions(
            DeserializationException.class,
            HeartbeatDeserializationException.class,
            InvalidEngineKeyException.class,
            InvalidEngineMetadataException.class,
            IllegalArgumentException.class
        );
        return errorHandler;
    }
}
