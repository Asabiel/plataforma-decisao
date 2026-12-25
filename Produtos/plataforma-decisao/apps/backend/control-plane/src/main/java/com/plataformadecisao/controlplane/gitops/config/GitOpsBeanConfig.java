package com.plataformadecisao.controlplane.gitops.config;

import com.plataformadecisao.controlplane.gitops.application.service.GitOpsService;
import com.plataformadecisao.controlplane.gitops.domain.port.out.GitOpsPorts.GitOpsArtifactApplierPort;
import com.plataformadecisao.controlplane.gitops.domain.port.out.GitOpsPorts.GitOpsConfigRepositoryPort;
import com.plataformadecisao.controlplane.gitops.domain.port.out.GitOpsPorts.GitOpsSecretResolverPort;
import com.plataformadecisao.controlplane.gitops.domain.port.out.GitOpsPorts.GitOpsSyncRunRepositoryPort;
import java.time.Clock;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class GitOpsBeanConfig {

    @Bean
    GitOpsSecretResolverPort gitOpsSecretResolverPort() {
        return envVarName -> Optional.ofNullable(System.getenv(envVarName));
    }

    @Bean
    GitOpsService gitOpsService(
        GitOpsConfigRepositoryPort configRepo,
        GitOpsSyncRunRepositoryPort syncRunRepo,
        GitOpsSecretResolverPort secretResolver,
        GitOpsArtifactApplierPort artifactApplier,
        @Value("${app.connectors.allow-http-local:false}") boolean allowHttpLocal,
        Clock clock
    ) {
        return new GitOpsService(configRepo, syncRunRepo, secretResolver, artifactApplier, allowHttpLocal, clock);
    }
}
