import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
import { HIT_POLICIES, HitPolicy } from '../../models/rule-draft.model';

@Component({
  selector: 'app-hit-policy-selector',
  standalone: true,
  template: `
    <div class="hit-policy card">
      <div class="form-field">
        <label class="form-label" for="hit-policy-select">Hit Policy *</label>
        <select
          id="hit-policy-select"
          class="form-select"
          [value]="value()"
          (change)="onSelectChange($event)"
        >
          @for (policy of policies; track policy) {
            <option [value]="policy" [selected]="policy === value()">{{ policy }}</option>
          }
        </select>
        <span class="form-hint">
          {{
            value() === 'FIRST'
              ? 'FIRST: vence a primeira regra satisfeita na ordem de cima para baixo (0..N-1).'
              : 'PRIORITY: vence a regra satisfeita de maior prioridade numérica (desempate pela menor ordem).'
          }}
        </span>
      </div>
    </div>
  `,
  styles: `
    .hit-policy {
      margin-bottom: 1.25rem;
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class HitPolicySelectorComponent {
  readonly value = input.required<HitPolicy>();
  readonly valueChange = output<HitPolicy>();

  protected readonly policies = HIT_POLICIES;

  protected onSelectChange(event: Event): void {
    const select = event.target as HTMLSelectElement;
    this.valueChange.emit(select.value as HitPolicy);
  }
}
