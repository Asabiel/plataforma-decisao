import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject } from '@angular/core';
import { ProblemDetailAlertComponent } from '../../../../shared/ui/problem-detail-alert/problem-detail-alert.component';
import { TopologyStore } from '../../data/topology.store';
import {
  AutoRefreshIntervalMs,
  ConnectivityStatus,
  TopologyEngineType,
  VersionSyncStatus,
} from '../../models/topology.model';
import { AutoRefreshControlsComponent } from '../../ui/auto-refresh-controls/auto-refresh-controls.component';
import { EngineTopologyGroupCardComponent } from '../../ui/engine-topology-group-card/engine-topology-group-card.component';
import { TopologySummaryCardsComponent } from '../../ui/topology-summary-cards/topology-summary-cards.component';

@Component({
  selector: 'app-topology-dashboard-page',
  standalone: true,
  imports: [
    DatePipe,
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

  ngOnInit(): void {
    void this.store.loadTopology();
  }

  protected onEngineKeyInput(event: Event): void {
    const value = (event.target as HTMLInputElement).value;
    this.store.setFilterEngineKey(value);
  }

  protected onEngineTypeChange(event: Event): void {
    const value = (event.target as HTMLSelectElement).value as TopologyEngineType | '';
    this.store.setFilterEngineType(value);
    void this.store.loadTopology();
  }

  protected onStatusChange(event: Event): void {
    const value = (event.target as HTMLSelectElement).value as ConnectivityStatus | '';
    this.store.setFilterStatus(value);
    void this.store.loadTopology();
  }

  protected onSyncStatusChange(event: Event): void {
    const value = (event.target as HTMLSelectElement).value as VersionSyncStatus | '';
    this.store.setFilterSyncStatus(value);
    void this.store.loadTopology();
  }

  protected applyFilters(event: Event): void {
    event.preventDefault();
    void this.store.loadTopology();
  }

  protected resetFilters(): void {
    this.store.clearFilters();
    void this.store.loadTopology();
  }

  protected refreshNow(): void {
    void this.store.loadTopology();
  }

  protected onAutoRefreshIntervalChange(intervalMs: AutoRefreshIntervalMs): void {
    this.store.setAutoRefreshInterval(intervalMs);
  }
}
