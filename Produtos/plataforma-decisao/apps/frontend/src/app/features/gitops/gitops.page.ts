import { ChangeDetectionStrategy, Component, OnInit, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { TenantContextService } from '../../core/tenant/tenant-context.service';
import { ProblemDetailAlertComponent } from '../../shared/ui/problem-detail-alert/problem-detail-alert.component';
import { GitOpsStore } from './gitops.store';

@Component({
  selector: 'app-gitops-page',
  standalone: true,
  imports: [FormsModule, ProblemDetailAlertComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h1>Sincronização GitOps ({{ tenant.activeTenantId() }})</h1>
    <p>Configure o repositório e acompanhe a criação de rascunhos e solicitações de mudança.</p>

    @if (store.error(); as err) {
      <app-problem-detail-alert [problem]="err" />
    }

    <form class="card" (ngSubmit)="onSave()" style="margin-bottom: 1rem; padding: 1rem;">
      <h2>Configuração do Repositório</h2>
      <div class="field-grid">
        <label>URL do Repositório <input name="repositoryUrl" [(ngModel)]="repositoryUrl" required placeholder="https://github.com/org/rules.git" /></label>
        <label>Branch <input name="branch" [(ngModel)]="branch" required /></label>
        <label>Prefixo de Caminho <input name="pathPrefix" [(ngModel)]="pathPrefix" placeholder="tenants/default/" /></label>
        <label>Variável de ambiente do segredo HMAC <input name="secretEnv" [(ngModel)]="webhookSecretEnvVarName" required /></label>
      </div>
      <div style="display:flex; flex-wrap:wrap; gap:1rem; margin-top:0.75rem; align-items:center;">
        <label><input type="checkbox" name="autoCr" [(ngModel)]="autoCreateChangeRequest" /> Abrir Change Request</label>
        <label><input type="checkbox" name="enabled" [(ngModel)]="enabled" /> Habilitado</label>
        <button type="submit" class="btn btn--primary" [disabled]="store.loading()">Salvar</button>
      </div>
    </form>

    <h2>Histórico de Sincronizações</h2>
    @if (store.syncRuns().length) {
    <div class="data-table-wrap panel-table"><table class="data-table responsive-table" data-testid="gitops-runs-table">
      <thead>
        <tr>
          <th>Commit</th>
          <th>Branch</th>
          <th>Status</th>
          <th>Arquivos</th>
          <th>CRs</th>
        </tr>
      </thead>
      <tbody>
        @for (r of store.syncRuns(); track r.id || r.commitSha) {
          <tr>
            <td data-label="Commit"><code>{{ r.commitSha.slice(0, 8) }}</code></td>
            <td data-label="Branch">{{ r.branch }}</td>
            <td data-label="Status">{{ r.status }}</td>
            <td data-label="Arquivos">{{ r.appliedFiles.length }}</td>
            <td data-label="CRs">{{ r.createdChangeRequestIds.length }}</td>
          </tr>
        }
      </tbody>
    </table></div>
    } @else if(store.loading()){
      <p role="status" class="state-box">Carregando…</p>
    } @else if(!store.error()){
      <p class="state-box">Nenhuma sincronização registrada neste tenant.</p>
    }
  `,
})
export class GitOpsPage implements OnInit {
  protected readonly store = inject(GitOpsStore);
  protected readonly tenant = inject(TenantContextService);

  protected repositoryUrl = '';
  protected branch = 'main';
  protected pathPrefix = '';
  protected webhookSecretEnvVarName = 'GITOPS_WEBHOOK_SECRET';
  protected autoCreateChangeRequest = true;
  protected enabled = true;

  ngOnInit(): void {
    void this.store.load(this.tenant.activeTenantId()).then(() => {
      const cfg = this.store.config();
      if (cfg) {
        this.repositoryUrl = cfg.repositoryUrl;
        this.branch = cfg.branch;
        this.pathPrefix = cfg.pathPrefix;
        this.webhookSecretEnvVarName = cfg.webhookSecretEnvVarName;
        this.autoCreateChangeRequest = cfg.autoCreateChangeRequest;
        this.enabled = cfg.enabled;
      }
    });
  }

  protected async onSave(): Promise<void> {
    await this.store.saveConfig(this.tenant.activeTenantId(), {
      repositoryUrl: this.repositoryUrl.trim(),
      branch: this.branch.trim(),
      pathPrefix: this.pathPrefix.trim(),
      webhookSecretEnvVarName: this.webhookSecretEnvVarName.trim(),
      autoCreateChangeRequest: this.autoCreateChangeRequest,
      enabled: this.enabled,
    });
  }
}
