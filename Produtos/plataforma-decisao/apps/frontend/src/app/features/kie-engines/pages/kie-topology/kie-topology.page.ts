import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ProblemDetailAlertComponent } from '../../../../shared/ui/problem-detail-alert/problem-detail-alert.component';
import { TopologyStore } from '../../../topology/data/topology.store';
import {
  AutoRefreshIntervalMs,
  ConnectivityStatus,
  VersionSyncStatus,
} from '../../../topology/models/topology.model';
import { AutoRefreshControlsComponent } from '../../../topology/ui/auto-refresh-controls/auto-refresh-controls.component';
import { EngineTopologyGroupCardComponent } from '../../../topology/ui/engine-topology-group-card/engine-topology-group-card.component';
import { TopologySummaryCardsComponent } from '../../../topology/ui/topology-summary-cards/topology-summary-cards.component';

@Component({
  selector: 'app-kie-topology-page',
  standalone: true,
  imports: [
    DatePipe,
    RouterLink,
    ProblemDetailAlertComponent,
    TopologySummaryCardsComponent,
    AutoRefreshControlsComponent,
    EngineTopologyGroupCardComponent,
  ],
  templateUrl: './kie-topology.page.html',
  styleUrl: './kie-topology.page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class KieTopologyPageComponent implements OnInit {
  protected readonly store = inject(TopologyStore);

  ngOnInit(): void {
    this.store.clearFilters();
    this.store.setFilterEngineType('APACHE_KIE_DMN');
    void this.store.loadTopology('APACHE_KIE_DMN');
  }

  protected onEngineKeyInput(event: Event): void {
    const value = (event.target as HTMLInputElement).value;
    this.store.setFilterEngineKey(value);
  }

  protected onStatusChange(event: Event): void {
    const value = (event.target as HTMLSelectElement).value as ConnectivityStatus | '';
    this.store.setFilterStatus(value);
    void this.store.loadTopology('APACHE_KIE_DMN');
  }

  protected onSyncStatusChange(event: Event): void {
    const value = (event.target as HTMLSelectElement).value as VersionSyncStatus | '';
    this.store.setFilterSyncStatus(value);
    void this.store.loadTopology('APACHE_KIE_DMN');
  }

  protected applyFilters(event: Event): void {
    event.preventDefault();
    void this.store.loadTopology('APACHE_KIE_DMN');
  }

  protected resetFilters(): void {
    this.store.clearFilters();
    this.store.setFilterEngineType('APACHE_KIE_DMN');
    void this.store.loadTopology('APACHE_KIE_DMN');
  }

  protected refreshNow(): void {
    void this.store.loadTopology('APACHE_KIE_DMN');
  }

  protected onAutoRefreshIntervalChange(intervalMs: AutoRefreshIntervalMs): void {
    this.store.setAutoRefreshInterval(intervalMs);
  }
}
