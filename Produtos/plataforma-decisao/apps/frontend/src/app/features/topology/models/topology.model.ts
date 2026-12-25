export type ConnectivityStatus = 'ONLINE' | 'OFFLINE';

export type VersionSyncStatus = 'SYNCHRONIZED' | 'OUT_OF_SYNC' | 'NO_PUBLISHED_VERSION';

export type TopologyEngineType = 'NATIVE' | 'APACHE_KIE_DMN';

export type AutoRefreshIntervalMs = 0 | 5000 | 10000;

export interface InstanceTopologyResponse {
  readonly instanceId: string;
  readonly engineType: TopologyEngineType;
  readonly engineKey: string;
  readonly activeVersion: number | null;
  readonly connectivityStatus: ConnectivityStatus;
  readonly syncStatus: VersionSyncStatus;
  readonly outdated: boolean;
  readonly hostAddress: string | null;
  readonly nodeName?: string | null;
  readonly podNamespace?: string | null;
  readonly executionsLastMinute: number;
  readonly startedAt: string;
  readonly lastHeartbeatAt: string;
}

export interface ActiveExperimentBadge {
  readonly experimentId: string;
  readonly mode: 'SHADOW' | 'SPLIT';
  readonly championVersion: number;
  readonly challengerVersion: number;
  readonly challengerPercentage: number;
}

export interface EngineTopologyResponse {
  readonly engineType: TopologyEngineType;
  readonly engineKey: string;
  readonly engineName: string;
  readonly registered: boolean;
  readonly latestPublishedVersion: number | null;
  readonly onlineCount: number;
  readonly offlineCount: number;
  readonly outOfSyncCount: number;
  readonly totalExecutionsLastMinute: number;
  readonly instances: readonly InstanceTopologyResponse[];
  readonly activeExperiment?: ActiveExperimentBadge | null;
}

export interface TopologyResponse {
  readonly evaluatedAt: string;
  readonly heartbeatTimeoutSeconds: number;
  readonly totalEngines: number;
  readonly totalOnlineInstances: number;
  readonly totalOfflineInstances: number;
  readonly totalOutOfSyncInstances: number;
  readonly totalExecutionsLastMinute: number;
  readonly engines: readonly EngineTopologyResponse[];
}

export interface TopologyFilterParams {
  readonly engineKey?: string;
  readonly engineType?: TopologyEngineType | '';
  readonly status?: ConnectivityStatus | '';
  readonly syncStatus?: VersionSyncStatus | '';
}
