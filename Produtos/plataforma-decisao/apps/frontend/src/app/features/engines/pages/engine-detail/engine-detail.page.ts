import { DatePipe, DecimalPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, effect, inject, input, untracked } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ProblemDetailAlertComponent } from '../../../../shared/ui/problem-detail-alert/problem-detail-alert.component';
import { TopologyStore } from '../../../topology/data/topology.store';
import { InstanceStatusBadgeComponent } from '../../../topology/ui/instance-status-badge/instance-status-badge.component';
import { EnginesStore } from '../../data/engines.store';
import { EngineStatusBadgeComponent } from '../../ui/engine-status-badge/engine-status-badge.component';
import { EngineMlBindingsComponent } from '../../../ml-models/engine-ml-bindings.component';

@Component({
  selector: 'app-engine-detail-page',
  standalone: true,
  imports: [
    DatePipe,
    DecimalPipe,
    RouterLink,
    ProblemDetailAlertComponent,
    EngineStatusBadgeComponent,
    InstanceStatusBadgeComponent,
    EngineMlBindingsComponent,
  ],
  templateUrl: './engine-detail.page.html',
  styleUrl: './engine-detail.page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class EngineDetailPageComponent {
  readonly engineKey = input<string>();
  protected readonly store = inject(EnginesStore);
  protected readonly topologyStore = inject(TopologyStore);

  constructor() {
    effect(() => {
      const key = this.engineKey();
      if (key) {
        untracked(() => {
          void this.store.loadEngineByKey(key);
        });
      }
    });

    effect(() => {
      const engine = this.store.selectedEngine();
      if (engine) {
        untracked(() => {
          void this.topologyStore.loadEngineInstances(engine.engineKey);
        });
      }
    });
  }

  protected refreshInstances(engineKey: string): void {
    void this.topologyStore.loadEngineInstances(engineKey);
  }
}
