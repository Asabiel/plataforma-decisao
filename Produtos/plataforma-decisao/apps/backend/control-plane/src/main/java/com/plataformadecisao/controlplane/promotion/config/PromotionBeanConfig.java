package com.plataformadecisao.controlplane.promotion.config;

import com.plataformadecisao.controlplane.promotion.application.service.PromotionBundleService;
import com.plataformadecisao.controlplane.promotion.domain.port.out.PromotionPorts.PromotionBundleSignerPort;
import com.plataformadecisao.controlplane.promotion.domain.port.out.PromotionPorts.PromotionEngineGatewayPort;
import com.plataformadecisao.controlplane.promotion.domain.port.out.PromotionPorts.PromotionRecordRepositoryPort;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

@Configuration
public class PromotionBeanConfig {

    @Bean
    PromotionBundleService promotionBundleService(
        PromotionRecordRepositoryPort recordRepo,
        PromotionBundleSignerPort signer,
        PromotionEngineGatewayPort engineGateway,
        JsonMapper jsonMapper,
        @Value("${app.promotion.environment-name:DEV}") String environmentName,
        Clock clock
    ) {
        return new PromotionBundleService(recordRepo, signer, engineGateway, jsonMapper, environmentName, clock);
    }
}
