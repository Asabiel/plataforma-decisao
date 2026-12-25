import { DatePipe, JsonPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, OnInit, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { ProblemDetailAlertComponent } from '../../../../shared/ui/problem-detail-alert/problem-detail-alert.component';
import { AuditStore } from '../../data/audit.store';

@Component({
  selector: 'app-audit-detail-page',
  standalone: true,
  imports: [DatePipe, JsonPipe, RouterLink, ProblemDetailAlertComponent],
  template: `
    <section aria-labelledby="audit-detail-title">
      <div class="breadcrumb">
        <a routerLink="/audit">← Voltar para Auditoria</a>
      </div>

      <app-problem-detail-alert [problem]="store.error()" />

      @if (store.loading()) {
        <p aria-busy="true">Carregando Decision Trace...</p>
      } @else if (store.detail(); as d) {
        <header class="page-header">
          <div>
            <h1 id="audit-detail-title">Decision Trace</h1>
            <p class="mono">{{ d.decisionId }}</p>
            <p class="lgpd-banner" role="note">Campos sensíveis mascarados (LGPD)</p>
          </div>
          <button type="button" class="btn btn--secondary" (click)="copy(d.decisionId)">
            {{ copied() ? 'Copiado!' : 'Copiar decisionId' }}
          </button>
        </header>

        <section class="card">
          <dl class="metrics-grid">
            <div><dt>Motor</dt><dd class="mono">{{ d.engineType }} / {{ d.engineKey }}</dd></div>
            <div><dt>Versão</dt><dd class="mono">v{{ d.ruleVersion }}</dd></div>
            <div><dt>Variante</dt><dd>{{ d.variant }}</dd></div>
            <div><dt>Correlation ID</dt><dd class="mono">{{ d.correlationId || '—' }}</dd></div>
            <div><dt>Avaliada em</dt><dd>{{ d.evaluatedAt | date: 'dd/MM/yyyy HH:mm:ss' : 'UTC' }} UTC</dd></div>
            <div><dt>Expira em (TTL)</dt><dd>{{ d.expiresAt | date: 'dd/MM/yyyy' : 'UTC' }} UTC</dd></div>
          </dl>
        </section>

        <div class="io-grid">
          <section class="card">
            <h2>Entrada (Mascarada)</h2>
            <pre class="mono">{{ d.inputMasked | json }}</pre>
          </section>
          <section class="card">
            <h2>Saída (Mascarada)</h2>
            <pre class="mono">{{ d.outputMasked | json }}</pre>
          </section>
        </div>

        <section class="card" style="margin-top: 1rem;" data-testid="decision-trace-section">
          <h2>{{ d.engineType === 'APACHE_KIE_DMN' ? 'Cadeia de Decisões DRD (KIE DMN)' : 'Regras Avaliadas (Tabela de Decisão)' }}</h2>
          @if (d.trace.length === 0) {
            <p>Nenhum passo de trace capturado para esta decisão.</p>
          } @else {
            <div class="data-table-wrap">
              <table class="data-table">
                <thead>
                  <tr>
                    <th scope="col">{{ d.engineType === 'APACHE_KIE_DMN' ? 'Decisão' : 'Regra' }}</th>
                    <th scope="col">Status</th>
                    <th scope="col">Detalhes</th>
                  </tr>
                </thead>
                <tbody>
                  @for (step of d.trace; track $index) {
                    <tr>
                      <td class="mono">{{ step['decisionName'] || step['ruleId'] || ('#' + ($index + 1)) }}</td>
                      <td>{{ step['status'] }}</td>
                      <td class="mono"><pre class="inline-pre">{{ (step['conditions'] || step['messages'] || step) | json }}</pre></td>
                    </tr>
                  }
                </tbody>
              </table>
            </div>
          }
        </section>
      }
    </section>
  `,
  styles: `
    .lgpd-banner { display: inline-block; padding: 0.25rem 0.65rem; border-radius: 6px; background: #e0f2fe; color: #075985; font-size: 0.85rem; font-weight: 600; margin-top: 0.25rem; }
    .metrics-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(180px, 1fr)); gap: 0.75rem; }
    .io-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(260px, 1fr)); gap: 1rem; margin-top: 1rem; }
    .inline-pre { margin: 0; white-space: pre-wrap; font-size: 0.78rem; }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AuditDetailPageComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  protected readonly store = inject(AuditStore);
  protected readonly copied = signal(false);

  ngOnInit(): void {
    const decisionId = this.route.snapshot.paramMap.get('decisionId') ?? '';
    if (decisionId) {
      void this.store.loadDetail(decisionId);
    }
  }

  async copy(text: string): Promise<void> {
    try {
      await navigator.clipboard?.writeText(text);
      this.copied.set(true);
      setTimeout(() => this.copied.set(false), 1500);
    } catch {
      // ambiente sem clipboard
    }
  }
}
