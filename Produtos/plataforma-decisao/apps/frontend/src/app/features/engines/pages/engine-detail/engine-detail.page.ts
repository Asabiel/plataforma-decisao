import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, effect, inject, input, untracked } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ProblemDetailAlertComponent } from '../../../../shared/ui/problem-detail-alert/problem-detail-alert.component';
import { EnginesStore } from '../../data/engines.store';
import { EngineStatusBadgeComponent } from '../../ui/engine-status-badge/engine-status-badge.component';

@Component({
  selector: 'app-engine-detail-page',
  standalone: true,
  imports: [DatePipe, RouterLink, ProblemDetailAlertComponent, EngineStatusBadgeComponent],
  templateUrl: './engine-detail.page.html',
  styleUrl: './engine-detail.page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class EngineDetailPageComponent {
  readonly engineKey = input<string>();
  protected readonly store = inject(EnginesStore);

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
