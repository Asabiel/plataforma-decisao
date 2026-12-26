import { ChangeDetectionStrategy, Component, OnInit, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ProblemDetailAlertComponent } from '../../shared/ui/problem-detail-alert/problem-detail-alert.component';
import { TenantsStore } from './tenants.store';

@Component({
  selector: 'app-tenants-page',
  standalone: true,
  imports: [FormsModule, ProblemDetailAlertComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h1>Tenants Lógicos</h1>
    <p>Cadastre e gerencie os espaços de trabalho disponíveis no Portal.</p>

    @if (store.error(); as err) {
      <app-problem-detail-alert [problem]="err" />
    }

    <form class="card" (ngSubmit)="onCreate()" style="margin-bottom: 1rem; padding: 1rem;">
      <h2>Novo Tenant</h2>
      <div class="field-grid">
        <label>Identificador <input name="tenantId" [(ngModel)]="tenantId" required placeholder="credito-pj" /></label>
        <label>Nome de exibição <input name="displayName" [(ngModel)]="displayName" required placeholder="Crédito PJ" /></label>
        <label>Descrição <input name="description" [(ngModel)]="description" placeholder="Descrição opcional" /></label>
        <button type="submit" class="btn btn--primary" [disabled]="store.loading()">Criar Tenant</button>
      </div>
    </form>

    @if (store.tenants().length) {
    <div class="data-table-wrap panel-table"><table class="data-table responsive-table" data-testid="tenants-table">
      <thead>
        <tr>
          <th>Tenant ID</th>
          <th>Nome</th>
          <th>Descrição</th>
          <th>Status</th>
          <th>Ação</th>
        </tr>
      </thead>
      <tbody>
        @for (t of store.tenants(); track t.tenantId) {
          <tr>
            <td data-label="Tenant ID"><code>{{ t.tenantId }}</code></td>
            <td data-label="Nome">{{ t.displayName }}</td>
            <td data-label="Descrição">{{ t.description }}</td>
            <td data-label="Status">{{ t.active ? 'Ativo' : 'Inativo' }}</td>
            <td data-label="Ação">
              @if (t.tenantId !== 'default') {
                <button type="button" class="btn btn--secondary" (click)="store.toggleStatus(t.tenantId, !t.active)">
                  {{ t.active ? 'Desativar' : 'Reativar' }}
                </button>
              }
            </td>
          </tr>
        }
      </tbody>
    </table></div>
    } @else if(store.loading()){
      <p role="status" class="state-box">Carregando…</p>
    } @else if(!store.error()){
      <p class="state-box">Nenhum tenant disponível.</p>
    }
  `,
})
export class TenantsPage implements OnInit {
  protected readonly store = inject(TenantsStore);
  protected tenantId = '';
  protected displayName = '';
  protected description = '';

  ngOnInit(): void {
    void this.store.loadAll();
  }

  protected async onCreate(): Promise<void> {
    if (!this.tenantId.trim() || !this.displayName.trim()) {
      return;
    }
    const created = await this.store.create({
      tenantId: this.tenantId.trim(),
      displayName: this.displayName.trim(),
      description: this.description.trim(),
    });
    if (created) {
      this.tenantId = '';
      this.displayName = '';
      this.description = '';
    }
  }
}
