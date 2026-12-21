package com.plataformadecisao.kieruntime.evaluation.config;

import com.plataformadecisao.core.engine.InvalidEngineKeyException;
import com.plataformadecisao.kieruntime.evaluation.adapter.in.messaging.KieSnapshotDeserializationException;
import com.plataformadecisao.kieruntime.evaluation.domain.exception.KieSnapshotCompilationException;
import com.plataformadecisao.kieruntime.evaluation.domain.exception.KieSnapshotIntegrityException;
import com.plataformadecisao.kieruntime.evaluation.domain.exception.KieSnapshotSecurityException;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieRuntimeIdentity;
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
 * Configura {@code groupId} único por réplica (fan-out ADR-0002), backoff exponencial e DLT dedicada
 * ({@code plataforma-decisao.kie.rules.published.v1-dlt}) para falhas permanentes, XXE ou modelos DMN inválidos.
 */
@Configuration
public class KafkaKieRuntimeConfig {

    @Bean("kieRuntimeKafkaGroupId")
    String kieRuntimeKafkaGroupId(
        KieRuntimeIdentity identity,
        @Value("${app.kafka.consumer.group-prefix:plataforma-decisao.kie-engine-runtime}") String prefix
    ) {
        return prefix + "." + identity.configuredEngineKey().value() + "." + identity.instanceId();
    }

    @Bean
    CommonErrorHandler kafkaKieRuntimeErrorHandler(
        ObjectProvider<KafkaOperations<?, ?>> kafkaOperationsProvider,
        @Value("${app.kafka.topics.kie-rules-published-dlt:plataforma-decisao.kie.rules.published.v1-dlt}") String dltTopic,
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
            KieSnapshotDeserializationException.class,
            KieSnapshotIntegrityException.class,
            KieSnapshotSecurityException.class,
            KieSnapshotCompilationException.class,
            InvalidEngineKeyException.class,
            IllegalArgumentException.class
        );
        return errorHandler;
    }
}
