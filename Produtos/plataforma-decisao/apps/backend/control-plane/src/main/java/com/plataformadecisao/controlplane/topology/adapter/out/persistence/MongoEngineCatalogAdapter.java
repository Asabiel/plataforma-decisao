package com.plataformadecisao.controlplane.topology.adapter.out.persistence;

import com.plataformadecisao.controlplane.engine.adapter.out.persistence.SpringDataEngineRepository;
import com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence.SpringDataKieEngineRepository;
import com.plataformadecisao.controlplane.tenant.application.service.TenantContextHolder;
import com.plataformadecisao.controlplane.topology.domain.model.TopologyEngineType;
import com.plataformadecisao.controlplane.topology.domain.port.out.EngineCatalogPort;
import com.plataformadecisao.core.engine.EngineKey;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;

/**
 * Adaptador de leitura do catálogo unificado de motores ({@code engines} como {@code NATIVE} e
 * {@code kie_engines} como {@code APACHE_KIE_DMN}) para o contexto de topologia (RN-016).
 */
@Component
public class MongoEngineCatalogAdapter implements EngineCatalogPort {

    private final SpringDataEngineRepository engineRepository;
    private final SpringDataKieEngineRepository kieEngineRepository;

    public MongoEngineCatalogAdapter(
        SpringDataEngineRepository engineRepository,
        SpringDataKieEngineRepository kieEngineRepository
    ) {
        this.engineRepository = engineRepository;
        this.kieEngineRepository = kieEngineRepository;
    }

    @Override
    public List<EngineSummaryInfo> findAllEngines() {
        String tenantId = TenantContextHolder.currentId();
        List<EngineSummaryInfo> all = new ArrayList<>();
        engineRepository.findByTenantId(tenantId, Pageable.unpaged()).forEach(doc -> all.add(new EngineSummaryInfo(
            TopologyEngineType.NATIVE,
            new EngineKey(doc.getEngineKey()),
            doc.getName(),
            doc.getLatestPublishedVersion()
        )));
        kieEngineRepository.findByTenantId(tenantId, Pageable.unpaged()).forEach(doc -> all.add(new EngineSummaryInfo(
            TopologyEngineType.APACHE_KIE_DMN,
            new EngineKey(doc.getEngineKey()),
            doc.getName(),
            doc.getLatestPublishedVersion()
        )));
        return all;
    }

    @Override
    public Optional<EngineSummaryInfo> findByEngineTypeAndKey(TopologyEngineType engineType, EngineKey engineKey) {
        String tenantId = TenantContextHolder.currentId();
        if (engineType == TopologyEngineType.APACHE_KIE_DMN) {
            return kieEngineRepository.findByTenantIdAndEngineKey(tenantId, engineKey.value())
                .map(doc -> new EngineSummaryInfo(
                    TopologyEngineType.APACHE_KIE_DMN,
                    new EngineKey(doc.getEngineKey()),
                    doc.getName(),
                    doc.getLatestPublishedVersion()
                ));
        }
        return engineRepository.findByTenantIdAndEngineKey(tenantId, engineKey.value())
            .map(doc -> new EngineSummaryInfo(
                TopologyEngineType.NATIVE,
                new EngineKey(doc.getEngineKey()),
                doc.getName(),
                doc.getLatestPublishedVersion()
            ));
    }
}
