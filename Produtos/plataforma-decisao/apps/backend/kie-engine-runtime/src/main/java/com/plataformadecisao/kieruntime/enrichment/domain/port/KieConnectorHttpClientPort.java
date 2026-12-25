package com.plataformadecisao.kieruntime.enrichment.domain.port;

import com.plataformadecisao.core.enrichment.ConnectorDefinition;

import java.util.Map;

public interface KieConnectorHttpClientPort {
    Map<String, Object> fetch(ConnectorDefinition definition, Map<String, Object> requestPayload);
}
