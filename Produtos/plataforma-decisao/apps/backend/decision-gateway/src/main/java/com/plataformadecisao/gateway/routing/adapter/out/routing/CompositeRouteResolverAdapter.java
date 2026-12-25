package com.plataformadecisao.gateway.routing.adapter.out.routing;

import com.plataformadecisao.gateway.infrastructure.GatewayProperties;
import com.plataformadecisao.gateway.routing.domain.model.GatewayEngineType;
import com.plataformadecisao.gateway.routing.domain.model.GatewayRouteTarget;
import com.plataformadecisao.gateway.routing.domain.port.RouteResolverPort;

import java.net.URI;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Resolvedor composto: consulta rotas estáticas configuradas e, opcionalmente, DNS Kubernetes.
 */
public class CompositeRouteResolverAdapter implements RouteResolverPort {

    private final Map<String, GatewayRouteTarget> staticRoutes = new ConcurrentHashMap<>();
    private final boolean kubernetesDnsEnabled;
    private final String kubernetesNamespace;
    private final String nativeSuffix;
    private final String kieSuffix;
    private final int servicePort;

    public CompositeRouteResolverAdapter(GatewayProperties properties) {
        this.kubernetesDnsEnabled = properties.kubernetesDnsEnabled();
        this.kubernetesNamespace = properties.kubernetesNamespace();
        this.nativeSuffix = properties.kubernetesServiceSuffix();
        this.kieSuffix = properties.kubernetesKieServiceSuffix();
        this.servicePort = properties.kubernetesServicePort();

        properties.staticRoutes().forEach((rawKey, rawUri) -> {
            if (rawKey == null || rawUri == null || rawUri.isBlank()) {
                return;
            }
            int sep = rawKey.indexOf(':');
            if (sep <= 0 || sep >= rawKey.length() - 1) {
                return;
            }
            GatewayEngineType engineType = GatewayEngineType.parse(rawKey.substring(0, sep));
            String engineKey = rawKey.substring(sep + 1).trim();
            URI baseUri = URI.create(rawUri.trim());
            staticRoutes.put(engineType.name() + ":" + engineKey,
                    new GatewayRouteTarget(engineType, engineKey, baseUri, "static"));
        });
    }

    @Override
    public Optional<GatewayRouteTarget> resolve(GatewayEngineType engineType, String engineKey) {
        String key = engineType.name() + ":" + engineKey;
        GatewayRouteTarget configured = staticRoutes.get(key);
        if (configured != null) {
            return Optional.of(configured);
        }
        if (kubernetesDnsEnabled) {
            String suffix = engineType == GatewayEngineType.APACHE_KIE_DMN ? kieSuffix : nativeSuffix;
            URI uri = URI.create("http://" + engineKey + suffix + "." + kubernetesNamespace + ".svc.cluster.local:" + servicePort);
            return Optional.of(new GatewayRouteTarget(engineType, engineKey, uri, "kubernetes-dns"));
        }
        return Optional.empty();
    }

    @Override
    public List<GatewayRouteTarget> listRoutes() {
        return staticRoutes.values().stream()
                .sorted(Comparator.comparing(GatewayRouteTarget::routeKey))
                .toList();
    }
}
