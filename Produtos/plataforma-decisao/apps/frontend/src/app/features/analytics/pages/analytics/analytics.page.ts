import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { ProblemDetailAlertComponent } from '../../../../shared/ui/problem-detail-alert/problem-detail-alert.component';
import { AnalyticsStore } from '../../data/analytics.store';
import { AnalyticsWindow } from '../../models/analytics.model';

interface ChartBar {
  readonly label: string;
  readonly count: number;
  readonly widthPercent: number;
}

@Component({
  selector: 'app-analytics-page',
  standalone: true,
  imports: [RouterLink, DatePipe, DecimalPipe, ProblemDetailAlertComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section aria-labelledby="analytics-title">
      <div class="breadcrumb">
        <a [routerLink]="[backLink(), engineKey()]">← Voltar para o motor</a>
      </div>

      <header class="page-header">
        <div>
          <h1 id="analytics-title">Decision Analytics &amp; Drift</h1>
          <p class="mono">{{ engineType() }} / {{ engineKey() }}</p>
        </div>

        <div class="row-actions" role="group" aria-label="Janela de tempo">
          @for (w of windows; track w) {
            <button
              type="button"
              class="btn"
              [class.btn--primary]="store.window() === w"
              [class.btn--secondary]="store.window() !== w"
              [attr.data-testid]="'window-' + w"
              (click)="selectWindow(w)"
            >
              {{ w }}
            </button>
          }
        </div>
      </header>

      <app-problem-detail-alert [problem]="store.error()" />

      @if (store.openAlertsCount() > 0) {
        <div class="card" role="alert" data-testid="drift-banner" style="border-left: 4px solid var(--color-danger, #b42318); margin-bottom: 1rem;">
          <strong>{{ store.openAlertsCount() }} alerta(s) de decision drift em aberto</strong>
          <p style="margin: 0.25rem 0 0;">Revise a distribuição atual comparada ao baseline abaixo.</p>
        </div>
      }

      @if (store.loading()) {
        <div class="state-box" aria-busy="true">Carregando métricas analíticas...</div>
      } @else if (store.summary(); as s) {
        <div class="metadata-grid" style="margin-bottom: 1.25rem;" data-testid="analytics-kpis">
          <div class="card">
            <dt>Avaliações produtivas</dt>
            <dd class="mono" style="font-size: 1.4rem;">{{ s.totalEvaluations | number: '1.0-0' }}</dd>
            @if (s.sampled) {
              <small>Estimado por amostragem</small>
            }
          </div>
          <div class="card">
            <dt>Execuções Shadow</dt>
            <dd class="mono" style="font-size: 1.4rem;">{{ s.shadowEvaluations | number: '1.0-0' }}</dd>
          </div>
          <div class="card">
            <dt>Taxa de Match</dt>
            <dd class="mono" style="font-size: 1.4rem;">{{ s.matchRatePercent | number: '1.1-2' }}%</dd>
          </div>
          <div class="card">
            <dt>Latência média</dt>
            <dd class="mono" style="font-size: 1.4rem;">{{ s.avgLatencyMs | number: '1.2-2' }} ms</dd>
          </div>
        </div>

        <section class="card" aria-labelledby="dist-heading" style="margin-bottom: 1.25rem;">
          <h2 id="dist-heading">Distribuição de saída @if (s.primaryOutputField) { ({{ s.primaryOutputField }}) }</h2>
          @if (chartBars().length === 0) {
            <p>Sem volume suficiente nesta janela.</p>
          } @else {
            <svg width="100%" [attr.height]="chartBars().length * 36 + 10" role="img" aria-label="Gráfico de distribuição de saídas">
              @for (bar of chartBars(); track bar.label; let idx = $index) {
                <g [attr.transform]="'translate(0,' + (idx * 36 + 4) + ')'">
                  <text x="0" y="18" font-size="13" fill="currentColor">{{ bar.label }}</text>
                  <rect x="160" y="6" width="320" height="18" rx="4" fill="#e5e7eb" />
                  <rect x="160" y="6" [attr.width]="bar.widthPercent * 3.2" height="18" rx="4" fill="#2563eb" />
                  <text x="492" y="19" font-size="13" fill="currentColor">{{ bar.count }}</text>
                </g>
              }
            </svg>
          }
        </section>

        <div class="row-actions" style="margin-bottom: 1rem;">
          <button
            type="button"
            class="btn"
            [class.btn--primary]="activeTab() === 'hit-rate'"
            [class.btn--secondary]="activeTab() !== 'hit-rate'"
            (click)="activeTab.set('hit-rate')"
          >
            Hit-Rate por Regra ({{ store.hitRates().length }})
          </button>
          <button
            type="button"
            class="btn"
            [class.btn--primary]="activeTab() === 'dead-rules'"
            [class.btn--secondary]="activeTab() !== 'dead-rules'"
            data-testid="tab-dead-rules"
            (click)="activeTab.set('dead-rules')"
          >
            Regras Mortas ({{ store.deadRules().length }})
          </button>
          <button
            type="button"
            class="btn"
            [class.btn--primary]="activeTab() === 'drift'"
            [class.btn--secondary]="activeTab() !== 'drift'"
            data-testid="tab-drift-alerts"
            (click)="activeTab.set('drift')"
          >
            Alertas de Drift ({{ store.driftAlerts().length }})
          </button>
        </div>

        @if (activeTab() === 'hit-rate') {
          <section class="card">
            <h2>Hit-Rate por Regra</h2>
            @if (store.hitRates().length === 0) {
              <p>Nenhum disparo registrado nesta janela.</p>
            } @else {
              <div class="data-table-wrap">
                <table class="data-table">
                  <thead>
                    <tr>
                      <th scope="col">Regra</th>
                      <th scope="col">Disparos</th>
                      <th scope="col">%</th>
                      <th scope="col">Status</th>
                    </tr>
                  </thead>
                  <tbody>
                    @for (row of store.hitRates(); track row.ruleId) {
                      <tr>
                        <td class="mono">{{ row.ruleId }}</td>
                        <td class="mono">{{ row.hitCount }}</td>
                        <td class="mono">{{ row.hitRatePercent | number: '1.1-2' }}%</td>
                        <td>{{ row.dead ? 'Morta' : 'Ativa' }}</td>
                      </tr>
                    }
                  </tbody>
                </table>
              </div>
            }
          </section>
        }

        @if (activeTab() === 'dead-rules') {
          <section class="card" data-testid="dead-rules-panel">
            <h2>Regras Mortas (últimos 30 dias)</h2>
            @if (store.deadRules().length === 0) {
              <p>Nenhuma regra morta detectada.</p>
            } @else {
              <div class="data-table-wrap">
                <table class="data-table">
                  <thead>
                    <tr>
                      <th scope="col">Regra</th>
                      <th scope="col">Descrição</th>
                      <th scope="col">Último Disparo</th>
                    </tr>
                  </thead>
                  <tbody>
                    @for (rule of store.deadRules(); track rule.ruleId) {
                      <tr>
                        <td class="mono">{{ rule.ruleId }}</td>
                        <td>{{ rule.ruleName }}</td>
                        <td>{{ rule.lastMatchedAt ? (rule.lastMatchedAt | date: 'dd/MM/yyyy HH:mm' : 'UTC') + ' UTC' : 'Nunca' }}</td>
                      </tr>
                    }
                  </tbody>
                </table>
              </div>
            }
          </section>
        }

        @if (activeTab() === 'drift') {
          <section class="card" data-testid="drift-alerts-panel">
            <h2>Alertas de Decision Drift</h2>
            @if (store.driftAlerts().length === 0) {
              <p>Nenhum alerta de drift registrado.</p>
            } @else {
              <div class="data-table-wrap">
                <table class="data-table">
                  <thead>
                    <tr>
                      <th scope="col">Campo / Valor</th>
                      <th scope="col">Baseline</th>
                      <th scope="col">Atual</th>
                      <th scope="col">Delta</th>
                      <th scope="col">Status</th>
                      <th scope="col">Ação</th>
                    </tr>
                  </thead>
                  <tbody>
                    @for (alert of store.driftAlerts(); track alert.id) {
                      <tr>
                        <td class="mono">{{ alert.metricName }} = {{ alert.fieldValue }}</td>
                        <td class="mono">{{ alert.baselinePercent | number: '1.1-2' }}%</td>
                        <td class="mono">{{ alert.currentPercent | number: '1.1-2' }}%</td>
                        <td class="mono">{{ alert.deltaPercent | number: '1.1-2' }}%</td>
                        <td>{{ alert.status }}</td>
                        <td>
                          @if (alert.status === 'OPEN') {
                            <button
                              type="button"
                              class="btn btn--secondary btn--sm"
                              [disabled]="store.acknowledging() === alert.id"
                              [attr.data-testid]="'ack-' + alert.id"
                              (click)="acknowledge(alert.id)"
                            >
                              Reconhecer
                            </button>
                          } @else {
                            <span class="mono">{{ alert.acknowledgedBy || '—' }}</span>
                          }
                        </td>
                      </tr>
                    }
                  </tbody>
                </table>
              </div>
            }
          </section>
        }
      }
    </section>
  `,
})
export class AnalyticsPageComponent {
  private readonly route = inject(ActivatedRoute);
  readonly store = inject(AnalyticsStore);

  readonly windows: readonly AnalyticsWindow[] = ['1h', '24h', '7d', '30d'];
  readonly activeTab = signal<'hit-rate' | 'dead-rules' | 'drift'>('hit-rate');
  readonly engineKey = signal(this.route.snapshot.paramMap.get('engineKey') ?? '');
  readonly engineType = signal<string>((this.route.snapshot.data['engineType'] as string) ?? 'NATIVE');
  readonly backLink = computed(() => (this.engineType() === 'APACHE_KIE_DMN' ? '/kie-engines' : '/engines'));

  readonly chartBars = computed<readonly ChartBar[]>(() => {
    const dist = this.store.summary()?.outputDistribution ?? {};
    const entries = Object.entries(dist);
    const max = Math.max(1, ...entries.map(([, v]) => v));
    return entries.map(([label, count]) => ({
      label,
      count,
      widthPercent: Math.round((count / max) * 100),
    }));
  });

  constructor() {
    void this.store.loadAll(this.engineType(), this.engineKey());
  }

  selectWindow(window: AnalyticsWindow): void {
    void this.store.loadAll(this.engineType(), this.engineKey(), window);
  }

  acknowledge(alertId: string): void {
    void this.store.acknowledge(this.engineType(), this.engineKey(), alertId, 'Reconhecido via Portal');
  }
}
