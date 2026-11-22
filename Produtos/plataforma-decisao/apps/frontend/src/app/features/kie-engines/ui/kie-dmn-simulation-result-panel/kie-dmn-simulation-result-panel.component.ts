import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { KieDmnDecisionResultDto, SimulateKieDmnResponse } from '../../models/kie-dmn-sandbox.model';

@Component({
  selector: 'app-kie-dmn-simulation-result-panel',
  standalone: true,
  templateUrl: './kie-dmn-simulation-result-panel.component.html',
  styleUrl: './kie-dmn-simulation-result-panel.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class KieDmnSimulationResultPanelComponent {
  readonly result = input.required<SimulateKieDmnResponse>();

  protected readonly formattedOutputs = computed(() =>
    JSON.stringify(this.result().outputs ?? {}, null, 2)
  );

  protected formatDecisionValue(value: unknown): string {
    if (value === undefined) {
      return '—';
    }
    if (value === null) {
      return 'null';
    }
    if (typeof value === 'string') {
      return value;
    }
    if (typeof value === 'number' || typeof value === 'boolean') {
      return String(value);
    }
    return JSON.stringify(value);
  }

  protected trackDecision(_index: number, item: KieDmnDecisionResultDto): string {
    return item.decisionId || item.decisionName;
  }
}
