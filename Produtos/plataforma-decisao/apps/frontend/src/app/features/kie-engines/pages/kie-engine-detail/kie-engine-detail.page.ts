import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, effect, inject, input, untracked } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ProblemDetailAlertComponent } from '../../../../shared/ui/problem-detail-alert/problem-detail-alert.component';
import { KieEnginesStore } from '../../data/kie-engines.store';

@Component({
  selector: 'app-kie-engine-detail-page',
  standalone: true,
  imports: [DatePipe, RouterLink, ProblemDetailAlertComponent],
  templateUrl: './kie-engine-detail.page.html',
  styleUrl: './kie-engine-detail.page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class KieEngineDetailPageComponent {
  readonly engineKey = input<string>();
  protected readonly store = inject(KieEnginesStore);

  constructor() {
    effect(() => {
      const key = this.engineKey();
      if (key) {
        untracked(() => {
          void this.store.loadEngineByKey(key);
        });
      }
    });
  }
}
