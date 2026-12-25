import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { JsonPipe } from '@angular/common';
import { ProblemDetailAlertComponent } from '../../../../shared/ui/problem-detail-alert/problem-detail-alert.component';
import { ConnectorsStore } from '../../data/connectors.store';
import {
  ConnectorAuthType,
  ConnectorHttpMethod,
  FallbackPolicy,
} from '../../models/connector.model';

@Component({
  selector: 'app-connectors-list-page',
  standalone: true,
  imports: [FormsModule, JsonPipe, ProblemDetailAlertComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section aria-labelledby="connectors-title">
      <header class="page-header">
        <div>
          <h1 id="connectors-title">Conectores de Enriquecimento</h1>
          <p>Catálogo governado HTTP/REST com proteção anti-SSRF, cache TTL e fallback explícito.</p>
        </div>
        <button
          type="button"
          class="btn btn--primary"
          data-testid="new-connector-btn"
          (click)="showForm.set(!showForm())"
        >
          {{ showForm() ? 'Fechar formulário' : 'Novo conector' }}
        </button>
      </header>

      <app-problem-detail-alert [problem]="store.error()" />

      @if (showForm()) {
        <form class="card" style="margin-bottom: 1.25rem;" (ngSubmit)="submit()" data-testid="connector-form">
          <h2>Cadastrar Conector</h2>
          <p style="margin: 0.25rem 0 1rem; color: #b45309; font-weight: 500;" data-testid="secret-warning">
            Informe apenas o nome da variável de ambiente/Secret — nunca cole tokens ou chaves reais aqui.
          </p>

          <div class="metadata-grid" style="margin-bottom: 1rem;">
            <label>
              Chave (kebab-case)
              <input name="connectorKey" [(ngModel)]="connectorKey" required data-testid="input-connector-key" placeholder="bureau-score" />
            </label>
            <label>
              Nome
              <input name="name" [(ngModel)]="name" required data-testid="input-connector-name" placeholder="Bureau de Score" />
            </label>
            <label>
              Base URL
              <input name="baseUrl" [(ngModel)]="baseUrl" required data-testid="input-connector-url" placeholder="https://api.vendor.com" />
            </label>
            <label>
              Path
              <input name="pathTemplate" [(ngModel)]="pathTemplate" required data-testid="input-connector-path" placeholder="/v1/score" />
            </label>
            <label>
              Método
              <select name="httpMethod" [(ngModel)]="httpMethod">
                <option value="GET">GET</option>
                <option value="POST">POST</option>
              </select>
            </label>
            <label>
              Autenticação
              <select name="authType" [(ngModel)]="authType">
                <option value="NONE">NONE</option>
                <option value="BEARER_ENV">BEARER_ENV</option>
                <option value="API_KEY_HEADER_ENV">API_KEY_HEADER_ENV</option>
              </select>
            </label>
            @if (authType !== 'NONE') {
              <label>
                Nome da env var / Secret
                <input name="secretEnvVarName" [(ngModel)]="secretEnvVarName" placeholder="BUREAU_API_TOKEN" />
              </label>
            }
            <label>
              Timeout (ms)
              <input name="timeoutMs" type="number" min="50" max="3000" [(ngModel)]="timeoutMs" />
            </label>
            <label>
              Cache TTL (s)
              <input name="cacheTtlSeconds" type="number" min="0" max="3600" [(ngModel)]="cacheTtlSeconds" />
            </label>
            <label>
              Política de Fallback
              <select name="fallbackPolicy" [(ngModel)]="fallbackPolicy">
                <option value="FAIL_OPEN_DEFAULT">FAIL_OPEN_DEFAULT</option>
                <option value="FAIL_CLOSED">FAIL_CLOSED</option>
              </select>
            </label>
          </div>

          <button type="submit" class="btn btn--primary" [disabled]="store.saving()" data-testid="save-connector-btn">
            Salvar conector
          </button>
        </form>
      }

      @if (store.lastTestResult(); as testResult) {
        <section class="card" style="margin-bottom: 1.25rem;" data-testid="connector-test-result">
          <h2>Resultado do Teste de Conectividade</h2>
          <p class="mono">
            Status: <strong>{{ testResult.status }}</strong> | HTTP: {{ testResult.httpStatus }} | Latência: {{ testResult.latencyMs }} ms
          </p>
          @if (testResult.warning) {
            <p style="color: #b42318;">{{ testResult.warning }}</p>
          }
          <pre class="mono">{{ testResult.mappedOutput | json }}</pre>
        </section>
      }

      <section class="card">
        @if (store.loading()) {
          <div class="state-box" aria-busy="true">Carregando conectores...</div>
        } @else if (store.items().length === 0) {
          <p>Nenhum conector cadastrado ainda.</p>
        } @else {
          <div class="data-table-wrap">
            <table class="data-table">
              <thead>
                <tr>
                  <th scope="col">Chave</th>
                  <th scope="col">Nome</th>
                  <th scope="col">Destino</th>
                  <th scope="col">Auth</th>
                  <th scope="col">Fallback</th>
                  <th scope="col">Timeout / TTL</th>
                  <th scope="col">Ações</th>
                </tr>
              </thead>
              <tbody>
                @for (item of store.items(); track item.connectorKey) {
                  <tr>
                    <td class="mono">{{ item.connectorKey }}</td>
                    <td>{{ item.name }}</td>
                    <td class="mono">{{ item.httpMethod }} {{ item.baseUrl }}{{ item.pathTemplate }}</td>
                    <td class="mono">{{ item.authType }}</td>
                    <td class="mono">{{ item.fallbackPolicy }}</td>
                    <td class="mono">{{ item.timeoutMs }} ms / {{ item.cacheTtlSeconds }} s</td>
                    <td>
                      <div class="row-actions">
                        <button
                          type="button"
                          class="btn btn--secondary btn--sm"
                          [disabled]="store.testing() === item.connectorKey"
                          [attr.data-testid]="'test-' + item.connectorKey"
                          (click)="test(item.connectorKey)"
                        >
                          Testar
                        </button>
                        <button
                          type="button"
                          class="btn btn--secondary btn--sm"
                          [disabled]="store.saving()"
                          [attr.data-testid]="'delete-' + item.connectorKey"
                          (click)="remove(item.connectorKey)"
                        >
                          Remover
                        </button>
                      </div>
                    </td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
        }
      </section>
    </section>
  `,
})
export class ConnectorsListPageComponent {
  readonly store = inject(ConnectorsStore);
  readonly showForm = signal(false);

  connectorKey = '';
  name = '';
  baseUrl = '';
  pathTemplate = '/';
  httpMethod: ConnectorHttpMethod = 'POST';
  authType: ConnectorAuthType = 'NONE';
  secretEnvVarName = '';
  timeoutMs = 500;
  cacheTtlSeconds = 60;
  fallbackPolicy: FallbackPolicy = 'FAIL_OPEN_DEFAULT';

  constructor() {
    void this.store.load();
  }

  async submit(): Promise<void> {
    const ok = await this.store.create({
      connectorKey: this.connectorKey.trim(),
      name: this.name.trim(),
      baseUrl: this.baseUrl.trim(),
      pathTemplate: this.pathTemplate.trim() || '/',
      httpMethod: this.httpMethod,
      authType: this.authType,
      secretEnvVarName: this.authType === 'NONE' ? null : this.secretEnvVarName.trim(),
      timeoutMs: Number(this.timeoutMs),
      cacheTtlSeconds: Number(this.cacheTtlSeconds),
      fallbackPolicy: this.fallbackPolicy,
      defaultValues: {},
      requestMapping: {},
      responseMapping: {},
    });
    if (ok) {
      this.showForm.set(false);
      this.connectorKey = '';
      this.name = '';
      this.baseUrl = '';
      this.pathTemplate = '/';
    }
  }

  test(connectorKey: string): void {
    void this.store.testConnector(connectorKey, {});
  }

  remove(connectorKey: string): void {
    void this.store.remove(connectorKey);
  }
}
