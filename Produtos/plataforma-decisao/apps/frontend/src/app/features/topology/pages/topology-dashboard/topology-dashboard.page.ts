import { RunComponent } from '../../../operations/run';
import { ActivatedRoute, ParamMap, Router, RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DatePipe, DecimalPipe, registerLocaleData } from '@angular/common';
import pt from '@angular/common/locales/pt';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  OnInit,
  inject,
  viewChild,
  computed,
  signal,
  LOCALE_ID,
} from '@angular/core';
import { ProblemDetailAlertComponent } from '../../../../shared/ui/problem-detail-alert/problem-detail-alert.component';
import { TopologyStore } from '../../data/topology.store';
import {
  AutoRefreshIntervalMs,
  ConnectivityStatus,
  EngineTopologyResponse,
  TopologyEngineType,
  VersionSyncStatus,
} from '../../models/topology.model';
import { AutoRefreshControlsComponent } from '../../ui/auto-refresh-controls/auto-refresh-controls.component';
import { EngineTopologyGroupCardComponent } from '../../ui/engine-topology-group-card/engine-topology-group-card.component';
import { TopologySummaryCardsComponent } from '../../ui/topology-summary-cards/topology-summary-cards.component';

registerLocaleData(pt, 'pt-BR');

@Component({
  selector: 'app-topology-dashboard-page',
  standalone: true,
  providers: [{ provide: LOCALE_ID, useValue: 'pt-BR' }],
  imports: [
    DatePipe,
    DecimalPipe,
    RouterLink,
    RunComponent,
    ProblemDetailAlertComponent,
    TopologySummaryCardsComponent,
    AutoRefreshControlsComponent,
    EngineTopologyGroupCardComponent,
  ],
  templateUrl: './topology-dashboard.page.html',
  styleUrl: './topology-dashboard.page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class TopologyDashboardPageComponent implements OnInit {
  protected readonly store = inject(TopologyStore);

  private readonly run = viewChild(RunComponent);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly destroyRef = inject(DestroyRef);
  protected readonly moreOpen = signal(false);
  protected readonly problemsOnly = signal(false);
  private readonly expanded = signal(new Set<string>());
  protected readonly incidents = computed(() =>
    this.store.engines().flatMap((group) => {
      const instances = group.instances.filter((i) => i.connectivityStatus === 'OFFLINE' || i.outdated);
      if (!instances.length) return [];
      const onlineCount = instances.filter((i) => i.connectivityStatus === 'ONLINE').length;
      return [
        {
          ...group,
          instances,
          onlineCount,
          offlineCount: instances.length - onlineCount,
          outOfSyncCount: instances.filter((i) => i.outdated).length,
          totalExecutionsLastMinute: instances.reduce((sum, i) => sum + i.executionsLastMinute, 0),
        },
      ];
    }),
  );
  protected readonly incidentCount = computed(() =>
    this.incidents().reduce((sum, group) => sum + group.instances.length, 0),
  );
  protected readonly groups = computed(() =>
    this.problemsOnly() ? this.incidents() : this.store.engines(),
  );

  protected key(motor: Pick<EngineTopologyResponse, 'engineType' | 'engineKey'>): string {
    return motor.engineType + ':' + motor.engineKey;
  }

  protected isExpanded(group: EngineTopologyResponse): boolean {
    return this.expanded().has(this.key(group));
  }

  protected toggle(group: EngineTopologyResponse): void {
    const next = new Set(this.expanded());
    const key = this.key(group);
    if (!next.delete(key)) next.add(key);
    this.expanded.set(next);
  }

  ngOnInit(): void {
    this.route.queryParamMap
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((p) => this.applyLocation(p));
  }

  private initialized = false;
  private applyLocation(p: ParamMap): void {
    if (
      this.initialized &&
      (p.get('motor') ?? '') === this.store.filterEngineKey() &&
      (p.get('tipo') ?? '') === this.store.filterEngineType() &&
      (p.get('estado') ?? '') === this.store.filterStatus() &&
      (p.get('sync') ?? '') === this.store.filterSyncStatus() &&
      (p.get('problemas') === '1') === this.problemsOnly()
    )
      return;
    this.initialized = true;
    const type = p.get('tipo');
    this.store.clearFilters();
    if (type === 'NATIVE' || type === 'APACHE_KIE_DMN') this.store.setFilterEngineType(type);
    this.store.setFilterEngineKey(p.get('motor') ?? '');
    const status = p.get('estado'),
      sync = p.get('sync');
    if (status === 'ONLINE' || status === 'OFFLINE') this.store.setFilterStatus(status);
    if (sync === 'OUT_OF_SYNC' || sync === 'SYNCHRONIZED' || sync === 'NO_PUBLISHED_VERSION')
      this.store.setFilterSyncStatus(sync);
    this.problemsOnly.set(p.get('problemas') === '1');
    if ((type === 'NATIVE' || type === 'APACHE_KIE_DMN') && p.get('motor'))
      this.expanded.set(new Set([type + ':' + p.get('motor')]));

    void this.store.loadTopology();
  }

  protected saveFilters(): void {
    if (!this.router.navigated) return;
    void this.router.navigate([], {
      replaceUrl: true,
      queryParamsHandling: 'merge',
      queryParams: {
        motor: this.store.filterEngineKey() || null,
        tipo: this.store.filterEngineType() || null,
        estado: this.store.filterStatus() || null,
        sync: this.store.filterSyncStatus() || null,
        problemas: this.problemsOnly() ? '1' : null,
      },
    });
  }

  protected onEngineKeyInput(event: Event): void {
    const value = (event.target as HTMLInputElement).value;
    this.store.setFilterEngineKey(value);
  }

  protected onEngineTypeChange(event: Event): void {
    const value = (event.target as HTMLSelectElement).value as TopologyEngineType | '';
    this.store.setFilterEngineType(value);
    this.saveFilters();
    void this.store.loadTopology();
  }

  protected onStatusChange(event: Event): void {
    const value = (event.target as HTMLSelectElement).value as ConnectivityStatus | '';
    this.store.setFilterStatus(value);
    this.saveFilters();
    void this.store.loadTopology();
  }

  protected onSyncStatusChange(event: Event): void {
    const value = (event.target as HTMLSelectElement).value as VersionSyncStatus | '';
    this.store.setFilterSyncStatus(value);
    this.saveFilters();
    void this.store.loadTopology();
  }

  protected applyFilters(event: Event): void {
    event.preventDefault();
    this.saveFilters();
    void this.store.loadTopology();
  }

  protected resetFilters(): void {
    this.problemsOnly.set(false);
    this.store.clearFilters();
    this.saveFilters();
    void this.store.loadTopology();
  }

  protected refreshNow(): void {
    if (!this.store.loading()) void this.store.loadTopology();
    this.run()?.refresh();
  }

  protected onAutoRefreshIntervalChange(intervalMs: AutoRefreshIntervalMs): void {
    this.store.setAutoRefreshInterval(intervalMs);
  }
}
