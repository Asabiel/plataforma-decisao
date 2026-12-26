import { ChangeDetectionStrategy, Component, OnInit, inject, input, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { AiAssistantApiService, SuggestedScenario } from '../../../ai-assistant/ai-assistant-api.service';
import { RegressionStore } from '../../data/regression.store';
import { RegressionEngineType } from '../../models/regression.model';

@Component({
  selector: 'app-regression-suite-page',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  providers: [RegressionStore],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="page-head">
      <div>
        <a [routerLink]="engineType() === 'APACHE_KIE_DMN' ? ['/kie-engines', engineKey()] : ['/engines', engineKey()]">
          &larr; Voltar para {{ engineKey() }}
        </a>
        <h1>Suíte de Testes de Regressão</h1>
        <p class="subtitle">Motor {{ engineType() === 'APACHE_KIE_DMN' ? 'DMN (KIE)' : 'Nativo' }}: <strong>{{ engineKey() }}</strong></p>
      </div>
      <div class="actions">
        <a class="btn btn--secondary" [href]="store.exportUrl(engineType(), engineKey(), 'json')" target="_blank">Exportar JSON</a>
        <a class="btn btn--secondary" [href]="store.exportUrl(engineType(), engineKey(), 'csv')" target="_blank">Exportar CSV</a>
        <label class="btn btn--secondary file-btn">
          Importar arquivo
          <input
            type="file"
            [attr.accept]="engineType() === 'APACHE_KIE_DMN' ? '.json,.csv,.scesim' : '.json,.csv'"
            (change)="onImport($event)"
            hidden
          />
        </label>
        <button class="btn btn--secondary" type="button" (click)="showAiScenarios.set(!showAiScenarios())" data-testid="toggle-ai-scenarios-btn">
          {{ showAiScenarios() ? 'Fechar IA' : 'Gerar cenários com IA' }}
        </button>
        <button class="btn btn--primary" type="button" (click)="runSuite('DRAFT')" [disabled]="store.running()">
          {{ store.running() ? 'Executando...' : 'Executar Suíte (DRAFT)' }}
        </button>
      </div>
    </section>

    @if (store.error(); as err) {
      <div class="alert alert--error" role="alert">{{ err }}</div>
    }
    @if (store.importResult(); as imp) {
      <div class="alert alert--ok">
        Importação concluída: {{ imp.importedCount }} importado(s), {{ imp.skippedCount }} ignorado(s).
      </div>
    }

    @if (showAiScenarios()) {
      <section class="card" data-testid="ai-scenarios-panel">
        <h2>Gerar cenários com IA (somente sugestão — RN-030)</h2>
        <div class="form-grid">
          <label>Descrição dos casos desejados
            <input [(ngModel)]="aiPrompt" placeholder="Ex.: casos de aprovação, limite e negação" />
          </label>
          <div>
            <button type="button" class="btn btn--primary" (click)="generateAiScenarios()" [disabled]="aiLoading() || !aiPrompt.trim()">
              {{ aiLoading() ? 'Gerando...' : 'Sugerir cenários' }}
            </button>
          </div>
        </div>
        @if (aiSuggestions().length > 0) {
          <table class="table">
            <thead><tr><th>Nome</th><th>Descrição</th><th>Ação</th></tr></thead>
            <tbody>
              @for (s of aiSuggestions(); track s.name) {
                <tr>
                  <td>{{ s.name }}</td>
                  <td>{{ s.description }}</td>
                  <td>
                    <button type="button" class="btn btn--secondary" (click)="importAiScenario(s)">Importar</button>
                  </td>
                </tr>
              }
            </tbody>
          </table>
        }
      </section>
    }

    <section class="card">
      <h2>Novo cenário manual</h2>
      <form class="form-grid" (ngSubmit)="createScenario()">
        <label>Nome
          <input name="name" [(ngModel)]="formName" required maxlength="120" />
        </label>
        <label>Descrição
          <input name="description" [(ngModel)]="formDescription" maxlength="300" />
        </label>
        <label>Input (JSON)
          <textarea name="inputJson" [(ngModel)]="formInputJson" rows="3"></textarea>
        </label>
        <label>Output esperado (JSON)
          <textarea name="expectedJson" [(ngModel)]="formExpectedJson" rows="3"></textarea>
        </label>
        <div class="form-actions">
          <button class="btn btn--primary" type="submit">Salvar cenário</button>
        </div>
      </form>
    </section>

    <section class="card">
      <h2>Cenários cadastrados ({{ store.scenarios().length }})</h2>
      @if (store.loading()) {
        <p>Carregando cenários...</p>
      } @else if (store.scenarios().length === 0) {
        <p>Nenhum cenário cadastrado ainda. Crie um acima, importe um arquivo ou salve direto do Sandbox.</p>
      } @else {
        <table class="table">
          <thead>
            <tr>
              <th>Nome</th>
              <th>Origem</th>
              <th>Status</th>
              <th>Ações</th>
            </tr>
          </thead>
          <tbody>
            @for (sc of store.scenarios(); track sc.id) {
              <tr>
                <td>
                  <strong>{{ sc.name }}</strong>
                  @if (sc.description) {
                    <div class="muted">{{ sc.description }}</div>
                  }
                </td>
                <td>{{ sc.sourceFormat }}</td>
                <td>{{ sc.enabled ? 'Ativo' : 'Desativado' }}</td>
                <td>
                  <button class="btn btn--ghost" type="button" (click)="store.remove(engineType(), engineKey(), sc.id)">Excluir</button>
                </td>
              </tr>
            }
          </tbody>
        </table>
      }
    </section>

    @if (store.latestRun(); as run) {
      <section class="card" data-testid="latest-regression-run">
        <header class="run-head">
          <h2>Última execução ({{ run.target }})</h2>
          <span class="badge" [class.badge--ok]="run.status === 'PASSED'" [class.badge--error]="run.status === 'FAILED'">
            {{ run.status }} — {{ run.passedCount }}/{{ run.totalScenarios }} passaram ({{ run.durationMs }} ms)
          </span>
        </header>
        <table class="table">
          <thead>
            <tr>
              <th>Cenário</th>
              <th>Resultado</th>
              <th>Divergências / Erro</th>
            </tr>
          </thead>
          <tbody>
            @for (r of run.results; track r.scenarioId) {
              <tr>
                <td>{{ r.scenarioName }}</td>
                <td>
                  <span class="badge" [class.badge--ok]="r.passed" [class.badge--error]="!r.passed">
                    {{ r.passed ? 'PASS' : 'FAIL' }}
                  </span>
                </td>
                <td>
                  @if (r.errorMessage) {
                    <span class="err-text">{{ r.errorMessage }}</span>
                  } @else {
                    @for (entry of objectEntries(r.fieldDiffs); track entry[0]) {
                      <div><code>{{ entry[0] }}</code>: {{ entry[1] }}</div>
                    }
                  }
                </td>
              </tr>
            }
          </tbody>
        </table>
      </section>
    }
  `,
  styles: [`
    .page-head { display: flex; justify-content: space-between; align-items: flex-end; gap: 1rem; flex-wrap: wrap; margin-bottom: 1rem; }
    .subtitle { margin: 0.25rem 0 0; color: #475569; }
    .actions { display: flex; gap: 0.5rem; flex-wrap: wrap; }
    .card { border: 1px solid #d0d7de; border-radius: 8px; padding: 1rem; background: #fff; margin-bottom: 1rem; }
    .form-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 0.75rem; }
    .form-grid label { display: grid; gap: 0.25rem; font-size: 0.9rem; font-weight: 500; }
    .form-grid input, .form-grid textarea { border: 1px solid #cbd5e1; border-radius: 6px; padding: 0.45rem 0.6rem; font-family: inherit; }
    .form-actions { grid-column: 1 / -1; }
    .table { width: 100%; border-collapse: collapse; }
    .table th, .table td { text-align: left; padding: 0.5rem; border-bottom: 1px solid #e5e7eb; }
    .run-head { display: flex; justify-content: space-between; align-items: center; }
    .alert { padding: 0.65rem 0.85rem; border-radius: 6px; margin-bottom: 0.75rem; }
    .alert--error { background: #fef2f2; color: #991b1b; border: 1px solid #fecaca; }
    .alert--ok { background: #ecfdf5; color: #065f46; border: 1px solid #a7f3d0; }
    .badge { padding: 0.2rem 0.55rem; border-radius: 999px; font-size: 0.75rem; font-weight: 700; }
    .badge--ok { background: #d1fae5; color: #065f46; }
    .badge--error { background: #fee2e2; color: #991b1b; }
    .muted { color: #64748b; font-size: 0.82rem; }
    .err-text { color: #b91c1c; }
    .file-btn { cursor: pointer; display: inline-flex; align-items: center; }
  `],
})
export class RegressionSuitePageComponent implements OnInit {
  readonly engineKey = input.required<string>();
  protected readonly store = inject(RegressionStore);
  private readonly route = inject(ActivatedRoute);
  private readonly aiApi = inject(AiAssistantApiService);

  readonly engineType = signal<RegressionEngineType>('NATIVE');
  readonly showAiScenarios = signal(false);
  readonly aiLoading = signal(false);
  readonly aiSuggestions = signal<SuggestedScenario[]>([]);
  aiPrompt = '';

  formName = '';
  formDescription = '';
  formInputJson = '{}';
  formExpectedJson = '{}';

  ngOnInit(): void {
    const typeFromData = this.route.snapshot.data['engineType'] as RegressionEngineType | undefined;
    if (typeFromData) {
      this.engineType.set(typeFromData);
    }
    void this.store.load(this.engineType(), this.engineKey());
  }

  async createScenario(): Promise<void> {
    try {
      const inputPayload = JSON.parse(this.formInputJson || '{}') as Record<string, unknown>;
      const expectedPayload = JSON.parse(this.formExpectedJson || '{}') as Record<string, unknown>;
      const ok = await this.store.create(this.engineType(), this.engineKey(), {
        name: this.formName,
        description: this.formDescription || null,
        input: inputPayload,
        expectedOutput: expectedPayload,
        expectedMatched: true,
        enabled: true,
      });
      if (ok) {
        this.formName = '';
        this.formDescription = '';
      }
    } catch {
      this.store.error.set('JSON inválido nos campos de entrada ou saída esperada.');
    }
  }

  async onImport(event: Event): Promise<void> {
    const inputEl = event.target as HTMLInputElement;
    const file = inputEl.files?.[0];
    if (!file) {
      return;
    }
    await this.store.importFile(this.engineType(), this.engineKey(), file);
    inputEl.value = '';
  }

  async runSuite(target: 'DRAFT' | 'PUBLISHED'): Promise<void> {
    await this.store.runSuite(this.engineType(), this.engineKey(), target);
  }

  async generateAiScenarios(): Promise<void> {
    this.aiLoading.set(true);
    this.store.error.set(null);
    try {
      const res = await firstValueFrom(
        this.aiApi.generateScenarios(this.engineType(), this.engineKey(), this.aiPrompt.trim(), 5),
      );
      this.aiSuggestions.set(res.scenarios ?? []);
    } catch (err) {
      const detail = (err as { error?: { detail?: string } })?.error?.detail;
      this.store.error.set(detail ?? 'Assistente de IA indisponível no ambiente atual.');
    } finally {
      this.aiLoading.set(false);
    }
  }

  async importAiScenario(s: SuggestedScenario): Promise<void> {
    await this.store.create(this.engineType(), this.engineKey(), {
      name: s.name,
      description: s.description || null,
      input: s.input ?? {},
      expectedOutput: s.expectedOutput ?? {},
      expectedMatched: true,
      enabled: true,
    });
  }

  objectEntries(map: Readonly<Record<string, string>>): [string, string][] {
    return Object.entries(map ?? {});
  }
}
