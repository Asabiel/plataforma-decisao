import { ChangeDetectionStrategy, Component, inject, input } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ProblemDetailAlertComponent } from '../../shared/ui/problem-detail-alert/problem-detail-alert.component';
import { AiAssistantStore } from './ai-assistant.store';

@Component({
  selector: 'app-counterfactual-panel',
  standalone: true,
  imports: [FormsModule, ProblemDetailAlertComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="card" style="padding:1rem; margin-top:1rem;" data-testid="counterfactual-panel">
      <h3>Análise Contrafactual Determinística (Read-Only)</h3>
      @if (store.error(); as err) {
        <app-problem-detail-alert [problem]="err" />
      }
      <div style="display:flex; gap:0.5rem; flex-wrap:wrap; align-items:flex-end;">
        <label>Campo Alvo <input [(ngModel)]="targetOutputField" placeholder="decisao" /></label>
        <label>Valor Desejado <input [(ngModel)]="desiredOutputValue" placeholder="APROVADO" /></label>
        <label>Campo Mutável <input [(ngModel)]="mutableField" placeholder="score" /></label>
        <label>Mín <input type="number" [(ngModel)]="minValue" /></label>
        <label>Máx <input type="number" [(ngModel)]="maxValue" /></label>
        <button type="button" class="btn btn--primary" (click)="onRun()" [disabled]="store.loading()">
          Calcular Contrafactual
        </button>
      </div>
      @if (store.counterfactual(); as cf) {
        <div style="margin-top:0.75rem;" data-testid="counterfactual-result">
          <p><strong>{{ cf.achieved ? 'Solução encontrada' : 'Não atingível' }}</strong> ({{ cf.iterationsExecuted }} iterações) — {{ cf.summary }}</p>
          @if (cf.changes.length > 0) {
            <table class="data-table">
              <thead><tr><th>Campo</th><th>Original</th><th>Sugerido</th><th>Delta L1</th></tr></thead>
              <tbody>
                @for (c of cf.changes; track c.fieldName) {
                  <tr><td>{{ c.fieldName }}</td><td>{{ c.originalValue }}</td><td>{{ c.suggestedValue }}</td><td>{{ c.normalizedDelta }}</td></tr>
                }
              </tbody>
            </table>
          }
        </div>
      }
    </section>
  `,
})
export class CounterfactualPanelComponent {
  readonly engineType = input.required<'NATIVE' | 'APACHE_KIE_DMN'>();
  readonly engineKey = input.required<string>();
  readonly currentInput = input<Record<string, unknown>>({});

  protected readonly store = inject(AiAssistantStore);
  protected targetOutputField = 'decisao';
  protected desiredOutputValue = 'APROVADO';
  protected mutableField = 'score';
  protected minValue = 0;
  protected maxValue = 1000;

  protected async onRun(): Promise<void> {
    await this.store.runCounterfactual(this.engineType(), this.engineKey(), {
      target: 'DRAFT',
      input: this.currentInput(),
      targetOutputField: this.targetOutputField.trim(),
      desiredOutputValue: this.desiredOutputValue,
      mutableFields: [
        {
          fieldName: this.mutableField.trim(),
          fieldType: 'NUMBER',
          minValue: this.minValue,
          maxValue: this.maxValue,
          step: 10,
        },
      ],
      maxIterations: 200,
      maxFieldsToChange: 1,
    });
  }
}
