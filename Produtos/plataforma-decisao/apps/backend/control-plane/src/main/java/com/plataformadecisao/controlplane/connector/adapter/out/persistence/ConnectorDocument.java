package com.plataformadecisao.controlplane.connector.adapter.out.persistence;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.Map;

@Document(collection = "data_connectors")
@CompoundIndex(name = "idx_data_connectors_tenant_key_unique", def = "{'tenantId': 1, 'connectorKey': 1}", unique = true)
@CompoundIndex(name = "idx_data_connectors_dispatch", def = "{'dispatchStatus': 1, 'claimUntil': 1}")
public class ConnectorDocument {

    @Id
    private String id;

    private String tenantId = "default";

    private String connectorKey;

    private String name;
    private String baseUrl;
    private String pathTemplate;
    private String httpMethod;
    private String authType;
    private String secretEnvVarName;
    private int timeoutMs;
    private int cacheTtlSeconds;
    private String fallbackPolicy;
    private Map<String, Object> defaultValues;
    private Map<String, String> requestMapping;
    private Map<String, String> responseMapping;
    private long configVersion;

    private String dispatchStatus;
    private int dispatchAttempts;
    private Instant claimUntil;
    private String claimOwner;

    @Version
    private Long version;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;

    public ConnectorDocument() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }
    public String getConnectorKey() { return connectorKey; }
    public void setConnectorKey(String connectorKey) { this.connectorKey = connectorKey; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getBaseUrl() { return baseUrl; }
    public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
    public String getPathTemplate() { return pathTemplate; }
    public void setPathTemplate(String pathTemplate) { this.pathTemplate = pathTemplate; }
    public String getHttpMethod() { return httpMethod; }
    public void setHttpMethod(String httpMethod) { this.httpMethod = httpMethod; }
    public String getAuthType() { return authType; }
    public void setAuthType(String authType) { this.authType = authType; }
    public String getSecretEnvVarName() { return secretEnvVarName; }
    public void setSecretEnvVarName(String secretEnvVarName) { this.secretEnvVarName = secretEnvVarName; }
    public int getTimeoutMs() { return timeoutMs; }
    public void setTimeoutMs(int timeoutMs) { this.timeoutMs = timeoutMs; }
    public int getCacheTtlSeconds() { return cacheTtlSeconds; }
    public void setCacheTtlSeconds(int cacheTtlSeconds) { this.cacheTtlSeconds = cacheTtlSeconds; }
    public String getFallbackPolicy() { return fallbackPolicy; }
    public void setFallbackPolicy(String fallbackPolicy) { this.fallbackPolicy = fallbackPolicy; }
    public Map<String, Object> getDefaultValues() { return defaultValues; }
    public void setDefaultValues(Map<String, Object> defaultValues) { this.defaultValues = defaultValues; }
    public Map<String, String> getRequestMapping() { return requestMapping; }
    public void setRequestMapping(Map<String, String> requestMapping) { this.requestMapping = requestMapping; }
    public Map<String, String> getResponseMapping() { return responseMapping; }
    public void setResponseMapping(Map<String, String> responseMapping) { this.responseMapping = responseMapping; }
    public long getConfigVersion() { return configVersion; }
    public void setConfigVersion(long configVersion) { this.configVersion = configVersion; }
    public String getDispatchStatus() { return dispatchStatus; }
    public void setDispatchStatus(String dispatchStatus) { this.dispatchStatus = dispatchStatus; }
    public int getDispatchAttempts() { return dispatchAttempts; }
    public void setDispatchAttempts(int dispatchAttempts) { this.dispatchAttempts = dispatchAttempts; }
    public Instant getClaimUntil() { return claimUntil; }
    public void setClaimUntil(Instant claimUntil) { this.claimUntil = claimUntil; }
    public String getClaimOwner() { return claimOwner; }
    public void setClaimOwner(String claimOwner) { this.claimOwner = claimOwner; }
    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
