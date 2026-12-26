import { Injectable, computed, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { ProblemDetail, normalizeHttpError } from '../../../core/models/problem-detail.model';
import {
  AutoRefreshIntervalMs,
  ConnectivityStatus,
  EngineTopologyResponse,
  TopologyEngineType,
  TopologyResponse,
  VersionSyncStatus,
} from '../models/topology.model';
import { TopologyApiService } from './topology-api.service';

@Injectable({ providedIn: 'root' })
export class TopologyStore {
  private readonly api = inject(TopologyApiService);

  private readonly _topology = signal<TopologyResponse | null>(null);
  private readonly _engineTopology = signal<EngineTopologyResponse | null>(null);
  private readonly _filterEngineKey = signal('');
  private readonly _filterEngineType = signal<TopologyEngineType | ''>('');
  private readonly _filterStatus = signal<ConnectivityStatus | ''>('');
  private readonly _filterSyncStatus = signal<VersionSyncStatus | ''>('');
  private readonly _autoRefreshIntervalMs = signal<AutoRefreshIntervalMs>(10000);
  private readonly _loading = signal(false);
  private readonly _loadingEngineInstances = signal(false);
  private readonly _error = signal<ProblemDetail | null>(null);
  private readonly _engineInstancesError = signal<ProblemDetail | null>(null);
  private readonly _lastUpdatedAt = signal<string | null>(null);

  readonly topology = this._topology.asReadonly();
  readonly engineTopology = this._engineTopology.asReadonly();
  readonly filterEngineKey = this._filterEngineKey.asReadonly();
  readonly filterEngineType = this._filterEngineType.asReadonly();
  readonly filterStatus = this._filterStatus.asReadonly();
  readonly filterSyncStatus = this._filterSyncStatus.asReadonly();
  readonly autoRefreshIntervalMs = this._autoRefreshIntervalMs.asReadonly();
  readonly loading = this._loading.asReadonly();
  readonly loadingEngineInstances = this._loadingEngineInstances.asReadonly();
  readonly error = this._error.asReadonly();
  readonly engineInstancesError = this._engineInstancesError.asReadonly();
  readonly lastUpdatedAt = this._lastUpdatedAt.asReadonly();

  readonly engines = computed<readonly EngineTopologyResponse[]>(
    () => this._topology()?.engines ?? []
  );

  readonly totalDetectedInstances = computed(() => {
    const topo = this._topology();
    if (!topo) {
      return 0;
    }
    return topo.totalOnlineInstances + topo.totalOfflineInstances;
  });

  readonly hasOutdatedOrOfflineAlerts = computed(() => {
    const topo = this._topology();
    return Boolean(topo && (topo.totalOfflineInstances > 0 || topo.totalOutOfSyncInstances > 0));
  });

  readonly isEmpty = computed(
    () => !this._loading() && !this._error() && this.totalDetectedInstances() === 0
  );

  private requestId = 0;

  async loadTopology(overrideEngineType?: TopologyEngineType | ''): Promise<void> {
    const id = ++this.requestId;
    this._loading.set(true);
    this._error.set(null);
    const engineType = overrideEngineType !== undefined ? overrideEngineType : this._filterEngineType();
    try {
      const response = await firstValueFrom(
        this.api.getTopology({
          engineKey: this._filterEngineKey(),
          engineType,
          status: this._filterStatus(),
          syncStatus: this._filterSyncStatus(),
        })
      );
      if (id !== this.requestId) return;
      this._topology.set(response);
      this._lastUpdatedAt.set(response.evaluatedAt);
    } catch (err) {
      if (id === this.requestId) this._error.set(normalizeHttpError(err));
    } finally {
      if (id === this.requestId) this._loading.set(false);
    }
  }

  async loadEngineInstances(engineKey: string): Promise<void> {
    this._loadingEngineInstances.set(true);
    this._engineInstancesError.set(null);
    try {
      const response = await firstValueFrom(this.api.getEngineInstances(engineKey));
      this._engineTopology.set(response);
    } catch (err) {
      this._engineTopology.set(null);
      this._engineInstancesError.set(normalizeHttpError(err));
    } finally {
      this._loadingEngineInstances.set(false);
    }
  }

  async loadKieEngineInstances(engineKey: string): Promise<void> {
    this._loadingEngineInstances.set(true);
    this._engineInstancesError.set(null);
    try {
      const response = await firstValueFrom(this.api.getKieEngineInstances(engineKey));
      this._engineTopology.set(response);
    } catch (err) {
      this._engineTopology.set(null);
      this._engineInstancesError.set(normalizeHttpError(err));
    } finally {
      this._loadingEngineInstances.set(false);
    }
  }

  setFilterEngineKey(value: string): void {
    this._filterEngineKey.set(value);
  }

  setFilterEngineType(value: TopologyEngineType | ''): void {
    this._filterEngineType.set(value);
  }

  setFilterStatus(value: ConnectivityStatus | ''): void {
    this._filterStatus.set(value);
  }

  setFilterSyncStatus(value: VersionSyncStatus | ''): void {
    this._filterSyncStatus.set(value);
  }

  setAutoRefreshInterval(intervalMs: AutoRefreshIntervalMs): void {
    this._autoRefreshIntervalMs.set(intervalMs);
  }

  clearFilters(): void {
    this._filterEngineKey.set('');
    this._filterEngineType.set('');
    this._filterStatus.set('');
    this._filterSyncStatus.set('');
  }
}
