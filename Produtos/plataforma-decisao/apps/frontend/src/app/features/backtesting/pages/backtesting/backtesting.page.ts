import { DatePipe, JsonPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { ProblemDetailAlertComponent } from '../../../../shared/ui/problem-detail-alert/problem-detail-alert.component';
import { BacktestingStore } from '../../data/backtesting.store';
import { BacktestSourceType, progressPercent } from '../../models/backtest.model';

@Component({
  selector: 'app-backtesting-page',
  standalone: true,
  imports: [DatePipe, JsonPipe, FormsModule, RouterLink, ProblemDetailAlertComponent],
  template: `
    <section aria-labelledby="backtesting-title">
      <div class="breadcrumb">
        <a [routerLink]="backRoute()">← Voltar para o motor</a>
      </div>

      <header class="page-header">
        <div>
          <h1 id="backtesting-title">Backtesting &amp; Simulação em Lote (What-If)</h1>
          <p class="mono">{{ engineType() }} / {{ engineKey() }}</p>
        </div>
        <button type="button" class="btn btn--secondary" (click)="reload()">Atualizar</button>
      </header>

      <app-problem-detail-alert [problem]="store.error()" />

      <section class="card" aria-labelledby="submit-bt-heading">
        <h2 id="submit-bt-heading">Nova Simulação</h2>
        <form (ngSubmit)="submit()" class="bt-form">
          <div>
            <label for="bt-name">Nome da simulação</label>
            <input id="bt-name" type="text" [(ngModel)]="name" name="name" required placeholder="Ex.: Ajuste score v2" />
          </div>
          <div>
            <label for="bt-baseline">Baseline (PUBLISHED)</label>
            <input id="bt-baseline" type="number" min="1" [(ngModel)]="baselineVersion" name="baselineVersion" required />
          </div>
          <div>
            <label for="bt-target">Candidata</label>
            <select id="bt-target" [(ngModel)]="candidateTarget" name="candidateTarget">
              <option value="DRAFT">DRAFT</option>
              <option value="PUBLISHED">PUBLISHED</option>
            </select>
          </div>
          @if (candidateTarget === 'PUBLISHED') {
            <div>
              <label for="bt-cand-ver">Versão candidata</label>
              <input id="bt-cand-ver" type="number" min="1" [(ngModel)]="candidateVersion" name="candidateVersion" />
            </div>
          }
          <div>
            <label for="bt-out">Campo principal de saída</label>
            <input id="bt-out" type="text" [(ngModel)]="primaryOutputField" name="primaryOutputField" required placeholder="decisao" />
          </div>
          <div>
            <label for="bt-src">Origem dos dados</label>
            <select id="bt-src" [(ngModel)]="sourceType" name="sourceType">
              <option value="UPLOAD_CSV">Upload CSV (&le; 20 MB)</option>
              <option value="UPLOAD_JSON">Upload JSON (&le; 20 MB)</option>
              <option value="AUDIT_SAMPLE">Amostra da Auditoria (LGPD)</option>
            </select>
          </div>
          @if (sourceType === 'AUDIT_SAMPLE') {
            <div>
              <label for="bt-limit">Limite de registros</label>
              <input id="bt-limit" type="number" min="1" max="50000" [(ngModel)]="sampleLimit" name="sampleLimit" />
            </div>
          } @else {
            <div>
              <label for="bt-file">Arquivo de entrada</label>
              <input id="bt-file" type="file" (change)="onFile($event)" accept=".csv,.json" />
            </div>
          }
          <button type="submit" class="btn btn--primary">Executar Backtesting</button>
        </form>
      </section>

      @if (store.selected(); as job) {
        <section class="card" style="margin-top: 1rem;" data-testid="backtest-detail-card">
          <header class="page-header">
            <div>
              <h2>{{ job.name }}</h2>
              <p class="mono">{{ job.status }} — {{ job.processedRows }} / {{ job.totalRows }} ({{ calcPct(job) }}%)</p>
            </div>
            <div class="row-actions">
              @if (job.status === 'QUEUED' || job.status === 'RUNNING') {
                <button type="button" class="btn btn--secondary" (click)="cancel(job.id)">Cancelar</button>
              }
              @if (job.status === 'COMPLETED') {
                <a class="btn btn--secondary" [href]="store.exportUrl(engineType(), engineKey(), job.id, 'csv')">Exportar CSV</a>
                <a class="btn btn--secondary" [href]="store.exportUrl(engineType(), engineKey(), job.id, 'json')">Exportar JSON</a>
              }
            </div>
          </header>

          @if (job.impactSummary; as sum) {
            <dl class="metrics-grid">
              <div><dt>Total Avaliado</dt><dd class="mono">{{ sum.totalRows }}</dd></div>
              <div><dt>Inalterados</dt><dd class="mono">{{ sum.unchangedRows }}</dd></div>
              <div><dt>Alterados</dt><dd class="mono">{{ sum.changedRows }} ({{ sum.changedPercentage }}%)</dd></div>
              <div><dt>Erros</dt><dd class="mono">{{ sum.errorRows }}</dd></div>
              <div><dt>Latência Baseline (avg / p95)</dt><dd class="mono">{{ sum.avgBaselineMs }} / {{ sum.p95BaselineMs }} ms</dd></div>
              <div><dt>Latência Candidata (avg / p95)</dt><dd class="mono">{{ sum.avgCandidateMs }} / {{ sum.p95CandidateMs }} ms</dd></div>
            </dl>

            <h3>Matriz de Transição (De → Para)</h3>
            <div class="data-table-wrap">
              <table class="data-table" data-testid="impact-matrix-table">
                <thead><tr><th scope="col">Baseline</th><th scope="col">Candidata</th><th scope="col">Quantidade</th><th scope="col">Ação</th></tr></thead>
                <tbody>
                  @for (row of sum.transitionMatrix; track row.fromValue + ':' + row.toValue) {
                    <tr>
                      <td class="mono">{{ row.fromValue }}</td>
                      <td class="mono">{{ row.toValue }}</td>
                      <td class="mono">{{ row.count }}</td>
                      <td>
                        <button type="button" class="btn btn--secondary btn--sm" (click)="filterTransition(row.fromValue, row.toValue)">
                          Filtrar casos
                        </button>
                      </td>
                    </tr>
                  }
                </tbody>
              </table>
            </div>

            <h3 style="margin-top: 1rem;">Divergências ({{ store.divergences().length }})</h3>
            <div class="data-table-wrap">
              <table class="data-table">
                <thead><tr><th scope="col">Linha</th><th scope="col">Transição</th><th scope="col">Input Mascarado</th><th scope="col">Baseline</th><th scope="col">Candidata</th></tr></thead>
                <tbody>
                  @for (d of store.divergences(); track d.id) {
                    <tr>
                      <td class="mono">{{ d.rowIndex }}</td>
                      <td class="mono">{{ d.fromValue }} → {{ d.toValue }}</td>
                      <td class="mono">{{ d.inputMasked | json }}</td>
                      <td class="mono">{{ d.baselineOutput | json }}</td>
                      <td class="mono">{{ d.candidateOutput | json }}</td>
                    </tr>
                  }
                </tbody>
              </table>
            </div>
          }
        </section>
      }

      <section class="card" style="margin-top: 1rem;" aria-labelledby="bt-history-heading">
        <h2 id="bt-history-heading">Execuções ({{ store.jobs().length }})</h2>
        @if (store.jobs().length === 0) {
          <p>Nenhum job de backtesting submetido para este motor.</p>
        } @else {
          <div class="data-table-wrap">
            <table class="data-table">
              <thead><tr><th scope="col">Nome</th><th scope="col">Status</th><th scope="col">Origem</th><th scope="col">Alterados</th><th scope="col">Criado em</th><th scope="col">Ação</th></tr></thead>
              <tbody>
                @for (item of store.jobs(); track item.id) {
                  <tr>
                    <td>{{ item.name }}</td>
                    <td>{{ item.status }}</td>
                    <td class="mono">{{ item.sourceType }}</td>
                    <td class="mono">{{ item.changedRows }} / {{ item.processedRows }}</td>
                    <td>{{ item.createdAt | date: 'dd/MM/yyyy HH:mm:ss' : 'UTC' }} UTC</td>
                    <td><button type="button" class="btn btn--secondary btn--sm" (click)="openJob(item.id)">Abrir</button></td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
        }
      </section>
    </section>
  `,
  styles: `
    .bt-form { display: grid; grid-template-columns: repeat(auto-fit, minmax(180px, 1fr)); gap: 0.75rem; align-items: end; }
    .bt-form label { display: block; font-size: 0.85rem; margin-bottom: 0.25rem; font-weight: 600; }
    .bt-form input, .bt-form select { width: 100%; padding: 0.45rem; }
    .metrics-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(160px, 1fr)); gap: 0.75rem; margin: 1rem 0; }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class BacktestingPageComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  protected readonly store = inject(BacktestingStore);

  protected readonly engineKey = signal('');
  protected readonly engineType = signal<'NATIVE' | 'APACHE_KIE_DMN'>('NATIVE');

  protected name = '';
  protected baselineVersion = 1;
  protected candidateTarget: 'DRAFT' | 'PUBLISHED' = 'DRAFT';
  protected candidateVersion = 2;
  protected primaryOutputField = 'decisao';
  protected sourceType: BacktestSourceType = 'UPLOAD_CSV';
  protected sampleLimit = 500;
  private selectedFile: File | null = null;

  protected readonly calcPct = progressPercent;

  protected backRoute(): string[] {
    return this.engineType() === 'APACHE_KIE_DMN'
      ? ['/kie-engines', this.engineKey()]
      : ['/engines', this.engineKey()];
  }

  ngOnInit(): void {
    this.engineType.set((this.route.snapshot.data['engineType'] as 'NATIVE' | 'APACHE_KIE_DMN') ?? 'NATIVE');
    this.engineKey.set(this.route.snapshot.paramMap.get('engineKey') ?? '');
    void this.reload();
  }

  async reload(): Promise<void> {
    await this.store.loadJobs(this.engineType(), this.engineKey());
  }

  onFile(event: Event): void {
    const input = event.target as HTMLInputElement;
    this.selectedFile = input.files?.[0] ?? null;
  }

  async submit(): Promise<void> {
    await this.store.submit(
      this.engineType(),
      this.engineKey(),
      {
        name: this.name,
        baselineVersion: this.baselineVersion,
        candidateTarget: this.candidateTarget,
        candidateVersion: this.candidateTarget === 'PUBLISHED' ? this.candidateVersion : null,
        primaryOutputField: this.primaryOutputField,
        sourceType: this.sourceType,
        sampleLimit: this.sourceType === 'AUDIT_SAMPLE' ? this.sampleLimit : null,
      },
      this.sourceType === 'AUDIT_SAMPLE' ? null : this.selectedFile
    );
  }

  async openJob(jobId: string): Promise<void> {
    await this.store.selectJob(this.engineType(), this.engineKey(), jobId);
  }

  async filterTransition(from: string, to: string): Promise<void> {
    await this.store.filterByTransition(this.engineType(), this.engineKey(), from, to);
  }

  async cancel(jobId: string): Promise<void> {
    await this.store.cancel(this.engineType(), this.engineKey(), jobId);
  }
}
