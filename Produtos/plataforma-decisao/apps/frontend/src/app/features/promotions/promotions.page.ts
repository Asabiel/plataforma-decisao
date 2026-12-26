import { ChangeDetectionStrategy, Component, OnInit, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ProblemDetailAlertComponent } from '../../shared/ui/problem-detail-alert/problem-detail-alert.component';
import { PromotionsStore } from './promotions.store';

@Component({
  selector: 'app-promotions-page',
  standalone: true,
  imports: [FormsModule, ProblemDetailAlertComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h1>Promoções Multi-Ambiente (DEV → HML → PRD)</h1>
    <p>Transfira versões de motores entre ambientes usando pacotes assinados.</p>

    @if (store.error(); as err) {
      <app-problem-detail-alert [problem]="err" />
    }

    <form class="card" (ngSubmit)="onExport()" style="margin-bottom: 1rem; padding: 1rem;">
      <h2>Exportar Pacote Assinado</h2>
      <div class="field-grid">
        <label>
          Tipo
          <select name="engineType" [(ngModel)]="engineType">
            <option value="NATIVE">NATIVE</option>
            <option value="APACHE_KIE_DMN">APACHE_KIE_DMN</option>
          </select>
        </label>
        <label>
          Motor
          <input name="engineKey" [(ngModel)]="engineKey" required placeholder="credito-pf" />
        </label>
        <label>
          Versão
          <input name="version" type="number" min="1" [(ngModel)]="version" required />
        </label>
        <button type="submit" class="btn btn--primary" [disabled]="store.loading()">Exportar</button>
      </div>
      @if (store.exportedBundle(); as b) {
        <div style="margin-top: 0.75rem;" data-testid="exported-bundle-box">
          <strong>{{ b.signatureAlgorithm }}</strong> — SHA-256: <code>{{ b.checksumSha256.slice(0, 16) }}…</code>
        </div>
      }
    </form>

    <form class="card" (ngSubmit)="onImport()" style="margin-bottom: 1rem; padding: 1rem;">
      <h2>Importar Pacote Assinado</h2>
      <textarea aria-label="Pacote JSON" name="bundleJson" [(ngModel)]="bundleJson" rows="4" style="width:100%;" placeholder="Cole o JSON do pacote assinado"></textarea>
      <div style="display:flex; flex-wrap:wrap; gap:0.75rem; margin-top:0.5rem; align-items:center;">
        <select aria-label="Modo de importação" name="importMode" [(ngModel)]="importMode">
          <option value="AS_DRAFT">AS_DRAFT</option>
          <option value="PROMOTE">PROMOTE</option>
        </select>
        <label>Justificativa <input name="reason" [(ngModel)]="reason" placeholder="Justificativa" /></label>
        <button type="submit" class="btn btn--primary" [disabled]="store.loading()">Importar</button>
      </div>
    </form>

    <h2>Histórico de Promoções</h2>
    @if (store.history().length) {
    <div class="data-table-wrap panel-table"><table class="data-table responsive-table" data-testid="promotions-table">
      <thead>
        <tr>
          <th>Bundle</th>
          <th>Motor</th>
          <th>Origem → Destino</th>
          <th>Modo</th>
          <th>Status</th>
        </tr>
      </thead>
      <tbody>
        @for (r of store.history(); track r.bundleId + r.importedAt) {
          <tr>
            <td data-label="Bundle"><code>{{ r.bundleId.slice(0, 8) }}</code></td>
            <td data-label="Motor">{{ r.engineKey }}</td>
            <td data-label="Origem → Destino">{{ r.sourceEnvironment }} → {{ r.targetEnvironment }}</td>
            <td data-label="Modo">{{ r.mode }}</td>
            <td data-label="Status">{{ r.status }}</td>
          </tr>
        }
      </tbody>
    </table></div>
    } @else if(store.loading()){
      <p role="status" class="state-box">Carregando…</p>
    } @else if(!store.error()){
      <p class="state-box">Nenhuma promoção registrada neste tenant.</p>
    }
  `,
})
export class PromotionsPage implements OnInit {
  protected readonly store = inject(PromotionsStore);
  protected engineType: 'NATIVE' | 'APACHE_KIE_DMN' = 'NATIVE';
  protected engineKey = '';
  protected version = 1;
  protected bundleJson = '';
  protected importMode: 'AS_DRAFT' | 'PROMOTE' = 'AS_DRAFT';
  protected reason = '';

  ngOnInit(): void {
    void this.store.loadHistory();
  }

  protected async onExport(): Promise<void> {
    if (!this.engineKey.trim()) {
      return;
    }
    const b = await this.store.exportBundle(this.engineType, this.engineKey.trim(), this.version);
    if (b) {
      this.bundleJson = JSON.stringify(b, null, 2);
    }
  }

  protected async onImport(): Promise<void> {
    if (!this.bundleJson.trim()) {
      return;
    }
    const parsed = JSON.parse(this.bundleJson);
    await this.store.importBundle(parsed, this.importMode, this.reason, `ui-${Date.now()}`);
  }
}
