package com.plataformadecisao.runtime.evaluation.adapter.in.messaging;

import com.plataformadecisao.core.engine.InvalidEngineContractException;
import com.plataformadecisao.core.engine.InvalidEngineKeyException;
import com.plataformadecisao.core.rule.InvalidRuleDefinitionException;
import com.plataformadecisao.runtime.evaluation.domain.exception.SnapshotIntegrityException;
import com.plataformadecisao.runtime.evaluation.domain.model.RuntimeIdentity;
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
 * Configura {@code groupId} único por réplica (fan-out ADR-0002), backoff exponencial e DLT
 * ({@code plataforma-decisao.rules.published.v1-dlt}) para falhas permanentes ou corrompidas.
 */
@Configuration
public class KafkaRuntimeConfig {

    @Bean("runtimeKafkaGroupId")
    String runtimeKafkaGroupId(
        RuntimeIdentity identity,
        @Value("${app.kafka.consumer.group-prefix:plataforma-decisao.engine-runtime}") String prefix
    ) {
        return prefix + "." + identity.configuredEngineKey().value() + "." + identity.instanceId();
    }

    @Bean
    CommonErrorHandler kafkaRuntimeErrorHandler(
        ObjectProvider<KafkaOperations<?, ?>> kafkaOperationsProvider,
        @Value("${app.kafka.topics.rules-published-dlt:plataforma-decisao.rules.published.v1-dlt}") String dltTopic,
        @Value("${app.kafka.consumer.retry.initial-interval-ms:1000}") long initialIntervalMs,
        @Value("${app.kafka.consumer.retry.multiplier:2.0}") double multiplier,
        @Value("${app.kafka.consumer.retry.max-attempts:3}") int maxAttempts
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
            SnapshotDeserializationException.class,
            SnapshotIntegrityException.class,
            InvalidEngineKeyException.class,
            InvalidEngineContractException.class,
            InvalidRuleDefinitionException.class,
            IllegalArgumentException.class
        );
        return errorHandler;
    }
}
