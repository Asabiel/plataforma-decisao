package com.plataformadecisao.gateway.routing.domain.port;

import com.plataformadecisao.gateway.routing.domain.model.GatewayForwardRequest;
import com.plataformadecisao.gateway.routing.domain.model.GatewayForwardResponse;
import com.plataformadecisao.gateway.routing.domain.model.GatewayRouteTarget;

public interface UpstreamEvaluationClientPort {
    GatewayForwardResponse forward(GatewayRouteTarget target, GatewayForwardRequest request);
}
