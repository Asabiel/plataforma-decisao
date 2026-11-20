package com.plataformadecisao.controlplane.engine.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.config.EnableMongoAuditing;

/**
 * Habilita auditoria automática de datas ({@code @CreatedDate} e {@code @LastModifiedDate}) no MongoDB.
 */
@Configuration
@EnableMongoAuditing
public class MongoAuditingConfig {
}
