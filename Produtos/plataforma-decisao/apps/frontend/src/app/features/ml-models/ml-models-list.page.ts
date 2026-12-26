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
        <p>Cadastre modelos e consulte as versões disponíveis para os motores de decisão.</p>
      </div>
    </section>

    @if (store.error(); as err) {
      <app-problem-detail-alert [problem]="err" />
    }

    <form class="card" (ngSubmit)="onCreate()" style="margin-bottom: 1.5rem; padding: 1rem;">
      <h2>Novo Modelo ML</h2>
      <div class="field-grid">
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
      <p class="state-box" data-testid="ml-empty-state">Nenhum modelo ML registrado neste tenant.</p>
    } @else {
      <div class="data-table-wrap panel-table"><table class="data-table responsive-table" data-testid="ml-models-table">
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
              <td data-label="Chave"><a [routerLink]="['/ml-models', m.modelKey]">{{ m.modelKey }}</a></td>
              <td data-label="Nome">{{ m.name }}</td>
              <td data-label="Formato">{{ m.format }}</td>
              <td data-label="Última Versão">v{{ m.latestVersion }}</td>
              <td data-label="Status">{{ m.status }}</td>
              <td data-label="Ações">
                <button type="button" class="btn btn--secondary" (click)="store.deprecate(m.modelKey)">
                  Depreciar
                </button>
              </td>
            </tr>
          }
        </tbody>
      </table></div>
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
