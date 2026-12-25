package com.plataformadecisao.runtime.enrichment.domain.port;

import com.plataformadecisao.core.enrichment.ConnectorDefinition;

import java.util.Map;

public interface ConnectorHttpClientPort {
    Map<String, Object> fetch(ConnectorDefinition definition, Map<String, Object> requestPayload);
}
