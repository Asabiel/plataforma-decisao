package com.plataformadecisao.controlplane.topology.adapter.out.persistence;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Documento MongoDB que representa o estado mais recente de uma instância em {@code runtime_instances},
 * segregado por {@code (engineType, engineKey, instanceId)} (RN-016).
 */
@Document(collection = "runtime_instances")
@CompoundIndex(
    name = "idx_runtime_instances_type_engine_instance_unique",
    def = "{'engineType': 1, 'engineKey': 1, 'instanceId': 1}",
    unique = true
)
@CompoundIndex(
    name = "idx_runtime_instances_type_engine_heartbeat_desc",
    def = "{'engineType': 1, 'engineKey': 1, 'lastHeartbeatAt': -1}"
)
public class RuntimeInstanceDocument {

    @Id
    private String id;
    private String engineType;
    private String engineKey;
    private String instanceId;
    private Integer activeVersion;
    private Instant startedAt;

    @Indexed(name = "idx_runtime_instances_ttl_24h", expireAfter = "24h")
    private Instant lastHeartbeatAt;

    private String hostAddress;
    private Long executionsLastMinute;
    private String nodeName;
    private String podNamespace;
    private Instant updatedAt;

    public RuntimeInstanceDocument() {
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getEngineType() {
        return engineType;
    }

    public void setEngineType(String engineType) {
        this.engineType = engineType;
    }

    public String getEngineKey() {
        return engineKey;
    }

    public void setEngineKey(String engineKey) {
        this.engineKey = engineKey;
    }

    public String getInstanceId() {
        return instanceId;
    }

    public void setInstanceId(String instanceId) {
        this.instanceId = instanceId;
    }

    public Integer getActiveVersion() {
        return activeVersion;
    }

    public void setActiveVersion(Integer activeVersion) {
        this.activeVersion = activeVersion;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(Instant startedAt) {
        this.startedAt = startedAt;
    }

    public Instant getLastHeartbeatAt() {
        return lastHeartbeatAt;
    }

    public void setLastHeartbeatAt(Instant lastHeartbeatAt) {
        this.lastHeartbeatAt = lastHeartbeatAt;
    }

    public String getHostAddress() {
        return hostAddress;
    }

    public void setHostAddress(String hostAddress) {
        this.hostAddress = hostAddress;
    }

    public Long getExecutionsLastMinute() {
        return executionsLastMinute;
    }

    public void setExecutionsLastMinute(Long executionsLastMinute) {
        this.executionsLastMinute = executionsLastMinute;
    }

    public String getNodeName() {
        return nodeName;
    }

    public void setNodeName(String nodeName) {
        this.nodeName = nodeName;
    }

    public String getPodNamespace() {
        return podNamespace;
    }

    public void setPodNamespace(String podNamespace) {
        this.podNamespace = podNamespace;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
