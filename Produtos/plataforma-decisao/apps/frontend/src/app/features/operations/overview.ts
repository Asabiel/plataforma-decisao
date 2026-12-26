import { ChangeDetectionStrategy, Component, computed, inject, LOCALE_ID, viewChild } from '@angular/core';
import { DatePipe, DecimalPipe, registerLocaleData } from '@angular/common';
import pt from '@angular/common/locales/pt';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { TopologyStore } from '../topology/data/topology.store';
import { AutoRefreshControlsComponent } from '../topology/ui/auto-refresh-controls/auto-refresh-controls.component';
import { RunComponent } from './run';

registerLocaleData(pt, 'pt-BR');
@Component({
  imports: [DatePipe, DecimalPipe, RouterLink, AutoRefreshControlsComponent, RunComponent],
  providers: [TopologyStore, { provide: LOCALE_ID, useValue: 'pt-BR' }],
  templateUrl: './overview.html',
  styleUrl: './overview.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class OverviewPage {
  readonly store = inject(TopologyStore);
  readonly continuity = inject(ActivatedRoute).snapshot.routeConfig?.path === 'continuity';
  private readonly run = viewChild(RunComponent);
  readonly rows = computed(() =>
    this.store
      .engines()
      .map((engine) => {
        const issues = engine.instances.filter(
          (i) => i.connectivityStatus === 'OFFLINE' || i.outdated,
        ).length;
        const nodes = new Set(
          engine.instances
            .filter((i) => i.nodeName && i.connectivityStatus === 'ONLINE')
            .map((i) => i.nodeName),
        ).size;
        return { engine, issues, nodes };
      })
      .sort(
        (a, b) =>
          b.issues - a.issues || b.engine.totalExecutionsLastMinute - a.engine.totalExecutionsLastMinute,
      ),
  );
  readonly issues = computed(() => this.rows().reduce((n, r) => n + r.issues, 0));
  readonly peak = computed(() =>
    this.rows().reduce((n, r) => Math.max(n, r.engine.totalExecutionsLastMinute), 1),
  );
  ngOnInit() {
    this.refresh();
  }
  refresh() {
    void this.store.loadTopology();
    this.run()?.refresh();
  }
}
