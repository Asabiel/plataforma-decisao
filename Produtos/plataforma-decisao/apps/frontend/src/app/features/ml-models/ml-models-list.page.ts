import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ProblemDetailAlertComponent } from '../../shared/ui/problem-detail-alert/problem-detail-alert.component';
import { MlModelsStore } from './ml-models.store';

@Component({
  selector: 'app-ml-models-list-page',
  standalone: true,
  imports: [FormsModule, RouterLink, ProblemDetailAlertComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="page-header">
      <div>
        <h1>Modelos Preditivos ML (PMML / ONNX)</h1>
        <p>Registro versionado imutável com validação anti-XXE, SHA-256 e execução híbrida em memória.</p>
      </div>
    </section>

    @if (store.error(); as err) {
      <app-problem-detail-alert [problem]="err" />
    }

    <form class="card" (ngSubmit)="onCreate()" style="margin-bottom: 1.5rem; padding: 1rem;">
      <h2>Novo Modelo ML</h2>
      <div style="display:flex; gap:0.75rem; flex-wrap:wrap; align-items:flex-end;">
        <label>
          Chave (kebab-case)
          <input name="modelKey" [(ngModel)]="modelKey" required placeholder="score-credito-onnx" />
        </label>
        <label>
          Nome
          <input name="name" [(ngModel)]="name" required placeholder="Score de Crédito" />
        </label>
        <label>
          Formato
          <select name="format" [(ngModel)]="format">
            <option value="ONNX">ONNX</option>
            <option value="PMML">PMML (DMN)</option>
          </select>
        </label>
        <button type="submit" class="btn btn--primary" [disabled]="store.loading()">Registrar</button>
      </div>
    </form>

    @if (store.loading()) {
      <p>Carregando modelos...</p>
    } @else if (store.models().length === 0) {
      <p data-testid="ml-empty-state">Nenhum modelo ML registrado neste tenant.</p>
    } @else {
      <table class="data-table" data-testid="ml-models-table">
        <thead>
          <tr>
            <th>Chave</th>
            <th>Nome</th>
            <th>Formato</th>
            <th>Última Versão</th>
            <th>Status</th>
            <th>Ações</th>
          </tr>
        </thead>
        <tbody>
          @for (m of store.models(); track m.modelKey) {
            <tr>
              <td><a [routerLink]="['/ml-models', m.modelKey]">{{ m.modelKey }}</a></td>
              <td>{{ m.name }}</td>
              <td>{{ m.format }}</td>
              <td>v{{ m.latestVersion }}</td>
              <td>{{ m.status }}</td>
              <td>
                <button type="button" class="btn btn--secondary" (click)="store.deprecate(m.modelKey)">
                  Depreciar
                </button>
              </td>
            </tr>
          }
        </tbody>
      </table>
    }
  `,
})
export class MlModelsListPage implements OnInit {
  protected readonly store = inject(MlModelsStore);
  protected modelKey = '';
  protected name = '';
  protected format = signal<'PMML' | 'ONNX'>('ONNX');

  ngOnInit(): void {
    void this.store.loadAll();
  }

  protected async onCreate(): Promise<void> {
    if (!this.modelKey.trim() || !this.name.trim()) {
      return;
    }
    const created = await this.store.create({
      modelKey: this.modelKey.trim(),
      name: this.name.trim(),
      format: this.format(),
    });
    if (created) {
      this.modelKey = '';
      this.name = '';
    }
  }
}
