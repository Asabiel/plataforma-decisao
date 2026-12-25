import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, OnInit } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ProblemDetailAlertComponent } from '../../../../shared/ui/problem-detail-alert/problem-detail-alert.component';
import { AuditStore } from '../../data/audit.store';

@Component({
  selector: 'app-audit-list-page',
  standalone: true,
  imports: [DatePipe, FormsModule, RouterLink, ProblemDetailAlertComponent],
  template: `
    <section aria-labelledby="audit-title">
      <header class="page-header">
        <div>
          <h1 id="audit-title">Auditoria &amp; Decision Trace</h1>
          <p class="lgpd-banner" role="note">Campos sensíveis mascarados (LGPD) — janela máxima de 31 dias.</p>
        </div>
      </header>

      <app-problem-detail-alert [problem]="store.error()" />

      <section class="card" aria-label="Filtros de auditoria">
        <form (ngSubmit)="search()" class="audit-form">
          <div>
            <label for="f-type">Tipo</label>
            <select id="f-type" [(ngModel)]="engineType" name="engineType">
              <option value="">Todos</option>
              <option value="NATIVE">NATIVE</option>
              <option value="APACHE_KIE_DMN">APACHE_KIE_DMN</option>
            </select>
          </div>
          <div>
            <label for="f-key">engineKey</label>
            <input id="f-key" type="text" [(ngModel)]="engineKey" name="engineKey" placeholder="ex.: credito-pf" />
          </div>
          <div>
            <label for="f-corr">correlationId</label>
            <input id="f-corr" type="text" [(ngModel)]="correlationId" name="correlationId" />
          </div>
          <div>
            <label for="f-var">Variante</label>
            <select id="f-var" [(ngModel)]="variant" name="variant">
              <option value="">Todas</option>
              <option value="CHAMPION">CHAMPION</option>
              <option value="CHALLENGER">CHALLENGER</option>
              <option value="SHADOW">SHADOW</option>
            </select>
          </div>
          <button type="submit" class="btn btn--primary">Pesquisar</button>
        </form>
      </section>

      <section class="card" style="margin-top: 1rem;">
        @if (store.loading()) {
          <p aria-busy="true">Consultando trilha de auditoria...</p>
        } @else if (store.items().length === 0) {
          <p>Nenhum registro de auditoria encontrado para os filtros informados.</p>
        } @else {
          <div class="data-table-wrap">
            <table class="data-table">
              <thead>
                <tr>
                  <th scope="col">Decision ID</th>
                  <th scope="col">Motor</th>
                  <th scope="col">Versão</th>
                  <th scope="col">Variante</th>
                  <th scope="col">Match</th>
                  <th scope="col">Tempo (ms)</th>
                  <th scope="col">Avaliada em</th>
                  <th scope="col">Trace</th>
                </tr>
              </thead>
              <tbody>
                @for (item of store.items(); track item.decisionId) {
                  <tr>
                    <td class="mono">{{ item.decisionId }}</td>
                    <td class="mono">{{ item.engineType }} / {{ item.engineKey }}</td>
                    <td class="mono">v{{ item.ruleVersion }}</td>
                    <td>{{ item.variant }}</td>
                    <td>{{ item.matched ? 'MATCH' : 'NO_MATCH' }}</td>
                    <td class="mono">{{ item.evaluationTimeMs }}</td>
                    <td>{{ item.evaluatedAt | date: 'dd/MM/yyyy HH:mm:ss' : 'UTC' }} UTC</td>
                    <td><a class="btn btn--secondary btn--sm" [routerLink]="['/audit', item.decisionId]">Ver trace</a></td>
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
    .lgpd-banner { display: inline-block; padding: 0.25rem 0.65rem; border-radius: 6px; background: #e0f2fe; color: #075985; font-size: 0.85rem; font-weight: 600; margin-top: 0.25rem; }
    .audit-form { display: grid; grid-template-columns: repeat(auto-fit, minmax(160px, 1fr)); gap: 0.75rem; align-items: end; }
    .audit-form label { display: block; font-size: 0.85rem; margin-bottom: 0.25rem; font-weight: 600; }
    .audit-form input, .audit-form select { width: 100%; padding: 0.45rem; }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AuditListPageComponent implements OnInit {
  protected readonly store = inject(AuditStore);
  protected engineType = '';
  protected engineKey = '';
  protected correlationId = '';
  protected variant = '';

  ngOnInit(): void {
    void this.search();
  }

  async search(): Promise<void> {
    await this.store.search({
      engineType: this.engineType || undefined,
      engineKey: this.engineKey || undefined,
      correlationId: this.correlationId || undefined,
      variant: this.variant || undefined,
      page: 0,
      size: 20,
    });
  }
}
