package com.plataformadecisao.controlplane.connector.domain.port;

import com.plataformadecisao.controlplane.connector.domain.model.ConnectorTestResult;
import com.plataformadecisao.core.enrichment.ConnectorDefinition;

import java.util.Map;

public interface ConnectorProbePort {
    ConnectorTestResult executeProbe(ConnectorDefinition definition, Map<String, Object> sampleInput);
}
