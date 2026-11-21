import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { SimulationResponse } from '../../models/sandbox.model';

@Component({
  selector: 'app-simulation-result-panel',
  standalone: true,
  template: `
    @let res = result();
    <section class="card result-panel" aria-labelledby="sandbox-result-heading">
      <header class="result-panel__header">
        <div>
          <h2 id="sandbox-result-heading">Resultado da Simulação</h2>
          <p class="result-panel__meta">
            Alvo: <strong class="mono">{{ res.target }}</strong>
            @if (res.ruleVersion !== null) {
              — Versão: <span class="mono">v{{ res.ruleVersion }}</span>
            }
            — Tempo: <span class="mono">{{ res.evaluationTimeMs }} ms</span>
          </p>
        </div>

        <div class="result-panel__badges">
          <span
            class="badge"
            [class.badge--success]="res.matched"
            [class.badge--neutral]="!res.matched"
          >
            {{ res.matched ? 'Match encontrado' : 'Sem match' }}
          </span>
          @if (res.fallbackApplied) {
            <span class="badge badge--warning">Fallback aplicado</span>
          }
        </div>
      </header>

      <dl class="result-summary">
        <div>
          <dt>Regra aplicada</dt>
          <dd class="mono">{{ res.appliedRuleId ?? '—' }}</dd>
        </div>
        <div>
          <dt>Descrição da regra</dt>
          <dd>{{ res.appliedRuleDescription ?? '—' }}</dd>
        </div>
      </dl>

      <div class="result-output">
        <h3>Saída produzida (output)</h3>
        <pre class="json-preview mono">{{ formattedOutput() }}</pre>
      </div>

      <div class="result-trace">
        <h3>Regras avaliadas ({{ res.evaluatedRules.length }})</h3>
        @if (res.evaluatedRules.length === 0) {
          <p class="form-hint">Nenhuma linha avaliada na tabela de decisão.</p>
        } @else {
          <div class="data-table-wrap">
            <table class="data-table">
              <thead>
                <tr>
                  <th scope="col">Ordem</th>
                  <th scope="col">Regra</th>
                  <th scope="col">Prioridade</th>
                  <th scope="col">Status</th>
                  <th scope="col">Condições avaliadas</th>
                </tr>
              </thead>
              <tbody>
                @for (rule of res.evaluatedRules; track rule.ruleId) {
                  <tr>
                    <td class="mono">#{{ rule.order + 1 }}</td>
                    <td>
                      <div class="mono">{{ rule.ruleId }}</div>
                      @if (rule.fallback) {
                        <span class="badge badge--warning badge--xs">Fallback</span>
                      }
                      @if (rule.description) {
                        <div class="rule-desc">{{ rule.description }}</div>
                      }
                    </td>
                    <td class="mono">{{ rule.priority }}</td>
                    <td>
                      <span class="mono status-pill" [attr.data-status]="rule.status">
                        {{ rule.status }}
                      </span>
                    </td>
                    <td>
                      @if (rule.conditionResults.length === 0) {
                        <span class="form-hint">—</span>
                      } @else {
                        <ul class="condition-trace-list">
                          @for (cond of rule.conditionResults; track $index) {
                            <li
                              class="mono"
                              [class.cond--ok]="cond.satisfied"
                              [class.cond--fail]="!cond.satisfied"
                            >
                              <span>{{ cond.satisfied ? '[OK]' : '[FALHOU]' }}</span>
                              {{ cond.field }} {{ cond.operator }} {{ formatVal(cond.expectedValue) }}
                              (atual: {{ formatVal(cond.actualValue) }})
                            </li>
                          }
                        </ul>
                      }
                    </td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
        }
      </div>
    </section>
  `,
  styles: `
    .result-panel {
      display: flex;
      flex-direction: column;
      gap: 1.25rem;
    }

    .result-panel__header {
      display: flex;
      flex-wrap: wrap;
      justify-content: space-between;
      align-items: flex-start;
      gap: 1rem;
    }

    .result-panel__meta {
      margin: 0.25rem 0 0;
      color: var(--color-text-muted);
      font-size: 0.9rem;
    }

    .result-panel__badges {
      display: flex;
      flex-wrap: wrap;
      gap: 0.5rem;
    }

    .badge {
      display: inline-flex;
      align-items: center;
      padding: 0.25rem 0.65rem;
      border-radius: 999px;
      font-size: 0.8rem;
      font-weight: 700;
      border: 1px solid transparent;

      &--success {
        background: var(--color-success-bg);
        color: var(--color-success);
        border-color: var(--color-success-border);
      }

      &--neutral {
        background: var(--color-surface-alt);
        color: var(--color-text-muted);
        border-color: var(--color-border);
      }

      &--warning {
        background: var(--color-warning-bg);
        color: var(--color-warning);
        border-color: var(--color-warning-border);
      }

      &--xs {
        margin-top: 0.25rem;
        font-size: 0.72rem;
        padding: 0.1rem 0.45rem;
      }
    }

    .result-summary {
      display: grid;
      grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
      gap: 1rem;
      margin: 0;

      dt {
        font-size: 0.8rem;
        font-weight: 600;
        color: var(--color-text-muted);
      }

      dd {
        margin: 0.2rem 0 0;
      }
    }

    .json-preview {
      margin: 0.5rem 0 0;
      padding: 1rem;
      border-radius: var(--radius-sm);
      background: var(--color-surface-alt);
      border: 1px solid var(--color-border);
      overflow-x: auto;
      font-size: 0.875rem;
    }

    .rule-desc {
      font-size: 0.8rem;
      color: var(--color-text-muted);
    }

    .condition-trace-list {
      margin: 0;
      padding-left: 1rem;
      font-size: 0.82rem;
    }

    .cond--ok {
      color: var(--color-success);
    }

    .cond--fail {
      color: var(--color-danger-text);
    }

    .mono {
      font-family: var(--font-mono);
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SimulationResultPanelComponent {
  readonly result = input.required<SimulationResponse>();

  protected readonly formattedOutput = computed(() =>
    JSON.stringify(this.result().output, null, 2)
  );

  protected formatVal(value: unknown): string {
    if (value === undefined) {
      return 'ausente';
    }
    if (value === null) {
      return 'null';
    }
    return JSON.stringify(value);
  }
}
