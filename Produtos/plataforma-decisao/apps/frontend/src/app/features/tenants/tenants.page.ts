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
    <p>Isolamento lógico multi-tenant retrocompatível com <code>default</code>.</p>

    @if (store.error(); as err) {
      <app-problem-detail-alert [problem]="err" />
    }

    <form class="card" (ngSubmit)="onCreate()" style="margin-bottom: 1rem; padding: 1rem;">
      <h2>Novo Tenant</h2>
      <div style="display:flex; gap:0.75rem; flex-wrap:wrap; align-items:flex-end;">
        <input name="tenantId" [(ngModel)]="tenantId" required placeholder="credito-pj" />
        <input name="displayName" [(ngModel)]="displayName" required placeholder="Crédito PJ" />
        <input name="description" [(ngModel)]="description" placeholder="Descrição opcional" />
        <button type="submit" class="btn btn--primary" [disabled]="store.loading()">Criar Tenant</button>
      </div>
    </form>

    <table class="data-table" data-testid="tenants-table">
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
            <td><code>{{ t.tenantId }}</code></td>
            <td>{{ t.displayName }}</td>
            <td>{{ t.description }}</td>
            <td>{{ t.active ? 'Ativo' : 'Inativo' }}</td>
            <td>
              @if (t.tenantId !== 'default') {
                <button type="button" class="btn btn--secondary" (click)="store.toggleStatus(t.tenantId, !t.active)">
                  {{ t.active ? 'Desativar' : 'Reativar' }}
                </button>
              }
            </td>
          </tr>
        }
      </tbody>
    </table>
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
