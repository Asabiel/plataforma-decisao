package com.plataformadecisao.gateway.routing.domain.port;

import com.plataformadecisao.gateway.routing.domain.model.GatewayEngineType;
import com.plataformadecisao.gateway.routing.domain.model.GatewayRouteTarget;

import java.util.List;
import java.util.Optional;

public interface RouteResolverPort {
    Optional<GatewayRouteTarget> resolve(GatewayEngineType engineType, String engineKey);

    List<GatewayRouteTarget> listRoutes();
}
