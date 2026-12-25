import { DatePipe, JsonPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, OnInit, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { ProblemDetailAlertComponent } from '../../../../shared/ui/problem-detail-alert/problem-detail-alert.component';
import { ExperimentsStore } from '../../data/experiments.store';
import { divergenceRate, ExperimentMode } from '../../models/experiment.model';

@Component({
  selector: 'app-experiments-page',
  standalone: true,
  imports: [DatePipe, JsonPipe, FormsModule, RouterLink, ProblemDetailAlertComponent],
  template: `
    <section aria-labelledby="experiments-title">
      <div class="breadcrumb">
        <a [routerLink]="backRoute()">← Voltar para o motor</a>
      </div>

      <header class="page-header">
        <div>
          <h1 id="experiments-title">Experimentos (Shadow Mode &amp; Champion/Challenger)</h1>
          <p class="mono">{{ engineType() }} / {{ engineKey() }}</p>
        </div>
        <button type="button" class="btn btn--secondary" (click)="reload()">Atualizar</button>
      </header>

      <app-problem-detail-alert [problem]="store.error()" />

      @if (store.feedback(); as msg) {
        <div class="alert alert--success" role="status">{{ msg }}</div>
      }

      @if (store.loading()) {
        <div class="state-box" aria-busy="true" aria-live="polite"><p>Carregando experimentos...</p></div>
      } @else if (store.active(); as exp) {
        <article class="card" data-testid="active-experiment-card">
          <header class="page-header">
            <div>
              <h2>Experimento Ativo — {{ exp.mode }}</h2>
              <p class="mono">Champion v{{ exp.championVersion }} vs Challenger v{{ exp.challengerVersion }}</p>
            </div>
            <span class="status-pill">{{ exp.status }}</span>
          </header>

          <div class="split-bar" role="img" [attr.aria-label]="'Tráfego ' + (100 - exp.challengerPercentage) + '% Champion, ' + exp.challengerPercentage + '% Challenger'">
            <div class="split-bar__champ" [style.width.%]="exp.mode === 'SHADOW' ? 100 : 100 - exp.challengerPercentage">
              Champion {{ exp.mode === 'SHADOW' ? '100%' : (100 - exp.challengerPercentage) + '%' }}
            </div>
            @if (exp.mode === 'SPLIT') {
              <div class="split-bar__chall" [style.width.%]="exp.challengerPercentage">
                Challenger {{ exp.challengerPercentage }}%
              </div>
            }
          </div>

          <dl class="metrics-grid">
            <div><dt>Comparações</dt><dd class="mono">{{ exp.totalComparisons }}</dd></div>
            <div><dt>Divergências</dt><dd class="mono">{{ exp.divergentCount }} ({{ calcRate(exp) }}%)</dd></div>
            <div><dt>Policy Version</dt><dd class="mono">v{{ exp.policyVersion }}</dd></div>
            <div><dt>Chave de roteamento</dt><dd class="mono">{{ exp.routingKeyField || '—' }}</dd></div>
          </dl>

          <div class="actions-bar">
            @if (exp.mode === 'SPLIT') {
              <label for="pct-input">Challenger %</label>
              <input id="pct-input" type="number" min="1" max="99" [(ngModel)]="newPct" />
              <button type="button" class="btn btn--secondary" (click)="adjustPct()">Ajustar %</button>
            }
            <button type="button" class="btn btn--primary" (click)="promote()">Promover Challenger</button>
            <button type="button" class="btn btn--secondary" (click)="stop()">Encerrar</button>
          </div>
        </article>

        <section class="card" style="margin-top: 1rem;" aria-labelledby="divergences-heading">
          <h2 id="divergences-heading">Divergências Recentes ({{ store.divergences().length }})</h2>
          @if (store.divergences().length === 0) {
            <p>Nenhuma divergência registrada até o momento.</p>
          } @else {
            <div class="data-table-wrap">
              <table class="data-table">
                <thead>
                  <tr>
                    <th scope="col">Data</th>
                    <th scope="col">Campos divergentes</th>
                    <th scope="col">Champion</th>
                    <th scope="col">Challenger</th>
                  </tr>
                </thead>
                <tbody>
                  @for (d of store.divergences(); track d.id) {
                    <tr>
                      <td>{{ d.occurredAt | date: 'dd/MM/yyyy HH:mm:ss' : 'UTC' }} UTC</td>
                      <td class="mono">{{ d.diffFields.join(', ') }}</td>
                      <td class="mono">{{ d.championSummary | json }}</td>
                      <td class="mono">{{ d.challengerSummary | json }}</td>
                    </tr>
                  }
                </tbody>
              </table>
            </div>
          }
        </section>
      } @else {
        <section class="card" aria-labelledby="create-exp-heading">
          <h2 id="create-exp-heading">Novo Experimento</h2>
          <form (ngSubmit)="create()" class="exp-form">
            <div>
              <label for="exp-mode">Modo</label>
              <select id="exp-mode" [(ngModel)]="mode" name="mode">
                <option value="SHADOW">SHADOW (risco zero)</option>
                <option value="SPLIT">SPLIT (Champion/Challenger)</option>
              </select>
            </div>
            <div>
              <label for="champ-ver">Versão Champion</label>
              <input id="champ-ver" type="number" min="1" [(ngModel)]="championVersion" name="championVersion" required />
            </div>
            <div>
              <label for="chall-ver">Versão Challenger</label>
              <input id="chall-ver" type="number" min="1" [(ngModel)]="challengerVersion" name="challengerVersion" required />
            </div>
            @if (mode === 'SPLIT') {
              <div>
                <label for="chall-pct">Percentual Challenger (1–99%)</label>
                <input id="chall-pct" type="number" min="1" max="99" [(ngModel)]="challengerPercentage" name="challengerPercentage" />
              </div>
              <div>
                <label for="routing-field">Campo routingKey (opcional)</label>
                <input id="routing-field" type="text" [(ngModel)]="routingKeyField" name="routingKeyField" placeholder="ex.: clienteId" />
              </div>
            }
            <button type="submit" class="btn btn--primary">Ativar experimento</button>
          </form>
        </section>
      }

      <section class="card" style="margin-top: 1rem;" aria-labelledby="exp-history-heading">
        <h2 id="exp-history-heading">Histórico ({{ store.history().length }})</h2>
        @if (store.history().length === 0) {
          <p>Nenhum experimento anterior encontrado.</p>
        } @else {
          <div class="data-table-wrap">
            <table class="data-table">
              <thead>
                <tr>
                  <th scope="col">Modo</th>
                  <th scope="col">Versões</th>
                  <th scope="col">Status</th>
                  <th scope="col">Promovida</th>
                  <th scope="col">Criado em</th>
                </tr>
              </thead>
              <tbody>
                @for (item of store.history(); track item.id) {
                  <tr>
                    <td>{{ item.mode }}</td>
                    <td class="mono">v{{ item.championVersion }} vs v{{ item.challengerVersion }}</td>
                    <td>{{ item.status }}</td>
                    <td class="mono">{{ item.promotedVersionNumber !== null ? 'v' + item.promotedVersionNumber : '—' }}</td>
                    <td>{{ item.createdAt | date: 'dd/MM/yyyy HH:mm:ss' : 'UTC' }} UTC</td>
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
    .split-bar { display: flex; width: 100%; height: 2rem; border-radius: 6px; overflow: hidden; margin: 1rem 0; font-size: 0.8rem; font-weight: 600; color: #fff; }
    .split-bar__champ { background: #1d4ed8; display: flex; align-items: center; justify-content: center; }
    .split-bar__chall { background: #7c3aed; display: flex; align-items: center; justify-content: center; }
    .metrics-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(150px, 1fr)); gap: 0.75rem; margin: 1rem 0; }
    .actions-bar { display: flex; flex-wrap: wrap; align-items: center; gap: 0.5rem; margin-top: 1rem; }
    .exp-form { display: grid; grid-template-columns: repeat(auto-fit, minmax(180px, 1fr)); gap: 0.75rem; align-items: end; }
    .exp-form label { display: block; font-size: 0.85rem; margin-bottom: 0.25rem; font-weight: 600; }
    .exp-form input, .exp-form select { width: 100%; padding: 0.45rem; }
    .status-pill { padding: 0.2rem 0.6rem; border-radius: 999px; background: #ede9fe; color: #5b21b6; font-weight: 700; font-size: 0.75rem; }
    .alert--success { padding: 0.75rem 1rem; border-radius: 6px; background: #dcfce7; color: #166534; margin-bottom: 1rem; }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ExperimentsPageComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  protected readonly store = inject(ExperimentsStore);

  protected readonly engineKey = signal('');
  protected readonly engineType = signal<'NATIVE' | 'APACHE_KIE_DMN'>('NATIVE');

  protected mode: ExperimentMode = 'SHADOW';
  protected championVersion = 1;
  protected challengerVersion = 2;
  protected challengerPercentage = 10;
  protected routingKeyField = '';
  protected newPct = 20;

  protected readonly calcRate = divergenceRate;

  protected backRoute(): string[] {
    return this.engineType() === 'APACHE_KIE_DMN'
      ? ['/kie-engines', this.engineKey()]
      : ['/engines', this.engineKey()];
  }

  ngOnInit(): void {
    const type = (this.route.snapshot.data['engineType'] as 'NATIVE' | 'APACHE_KIE_DMN') ?? 'NATIVE';
    this.engineType.set(type);
    this.engineKey.set(this.route.snapshot.paramMap.get('engineKey') ?? '');
    void this.reload();
  }

  async reload(): Promise<void> {
    await this.store.load(this.engineType(), this.engineKey());
    const active = this.store.active();
    if (active && active.challengerPercentage > 0) {
      this.newPct = active.challengerPercentage;
    }
  }

  async create(): Promise<void> {
    await this.store.create(this.engineType(), this.engineKey(), {
      mode: this.mode,
      championVersion: this.championVersion,
      challengerVersion: this.challengerVersion,
      challengerPercentage: this.mode === 'SHADOW' ? 0 : this.challengerPercentage,
      routingKeyField: this.routingKeyField || null,
    });
  }

  async adjustPct(): Promise<void> {
    const exp = this.store.active();
    if (exp) {
      await this.store.adjustPercentage(this.engineType(), this.engineKey(), exp, this.newPct);
    }
  }

  async promote(): Promise<void> {
    const exp = this.store.active();
    if (exp) {
      await this.store.promote(this.engineType(), this.engineKey(), exp, 'Promoção via Portal');
    }
  }

  async stop(): Promise<void> {
    const exp = this.store.active();
    if (exp) {
      await this.store.stop(this.engineType(), this.engineKey(), exp, 'Encerramento via Portal');
    }
  }
}
