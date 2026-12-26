import { DatePipe, DecimalPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, effect, inject, input, untracked } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ProblemDetailAlertComponent } from '../../../../shared/ui/problem-detail-alert/problem-detail-alert.component';
import { TopologyStore } from '../../../topology/data/topology.store';
import { InstanceStatusBadgeComponent } from '../../../topology/ui/instance-status-badge/instance-status-badge.component';
import { KieDmnDraftStore } from '../../data/kie-dmn-draft.store';
import { KieEnginesStore } from '../../data/kie-engines.store';
import { EngineMlBindingsComponent } from '../../../ml-models/engine-ml-bindings.component';

@Component({
  selector: 'app-kie-engine-detail-page',
  standalone: true,
  imports: [DatePipe, DecimalPipe, RouterLink, ProblemDetailAlertComponent, InstanceStatusBadgeComponent, EngineMlBindingsComponent],
  templateUrl: './kie-engine-detail.page.html',
  styleUrl: './kie-engine-detail.page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class KieEngineDetailPageComponent {
  readonly engineKey = input<string>();
  protected readonly store = inject(KieEnginesStore);
  protected readonly draftStore = inject(KieDmnDraftStore);
  protected readonly topologyStore = inject(TopologyStore);

  constructor() {
    effect(() => {
      const key = this.engineKey();
      if (key) {
        untracked(() => {
          this.draftStore.reset();
          void this.store.loadEngineByKey(key);
        });
      }
    });

    effect(() => {
      const engine = this.store.selectedEngine();
      if (engine) {
        untracked(() => {
          void this.draftStore.loadOptionalDraft(engine.engineKey);
          void this.topologyStore.loadKieEngineInstances(engine.engineKey);
        });
      }
    });
  }

  protected refreshInstances(engineKey: string): void {
    void this.topologyStore.loadKieEngineInstances(engineKey);
  }
}
