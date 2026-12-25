import { ChangeDetectionStrategy, Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ChangeRequestsStore } from '../../data/change-requests.store';
import { ChangeRequestStatus } from '../../models/change-request.model';

@Component({
  selector: 'app-approvals-list-page',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="page-head">
      <div>
        <h1>Fila de Aprovações (4-Olhos)</h1>
        <p class="subtitle">Gerencie publicações e rollbacks pendentes de revisão Maker-Checker (RN-022).</p>
      </div>
      <div class="filters">
        <label>Status
          <select [(ngModel)]="selectedStatus" (ngModelChange)="reload()">
            <option value="">Todos</option>
            <option value="PENDING_APPROVAL">Pendentes</option>
            <option value="EXECUTED">Executados</option>
            <option value="REJECTED">Rejeitados</option>
            <option value="CANCELLED">Cancelados</option>
            <option value="FAILED">Falhos</option>
          </select>
        </label>
      </div>
    </section>

    @if (store.error(); as err) {
      <div class="alert alert--error" role="alert">{{ err }}</div>
    }

    <section class="card">
      @if (store.loading()) {
        <p>Carregando solicitações...</p>
      } @else if (store.items().length === 0) {
        <p>Nenhuma solicitação de mudança encontrada.</p>
      } @else {
        <table class="table">
          <thead>
            <tr>
              <th>Motor</th>
              <th>Tipo</th>
              <th>Solicitante</th>
              <th>Status</th>
              <th>Versão Gerada</th>
              <th></th>
            </tr>
          </thead>
          <tbody>
            @for (cr of store.items(); track cr.id) {
              <tr>
                <td><strong>{{ cr.engineKey }}</strong> <small>({{ cr.engineType }})</small></td>
                <td>{{ cr.type }}</td>
                <td>{{ cr.requesterName }}</td>
                <td><span class="badge" [attr.data-status]="cr.status">{{ cr.status }}</span></td>
                <td>{{ cr.resultVersionNumber ? 'v' + cr.resultVersionNumber : '—' }}</td>
                <td><a [routerLink]="['/approvals', cr.id]">Revisar &rarr;</a></td>
              </tr>
            }
          </tbody>
        </table>
      }
    </section>
  `,
  styles: [`
    .page-head { display: flex; justify-content: space-between; align-items: flex-end; gap: 1rem; margin-bottom: 1rem; }
    .subtitle { margin: 0.25rem 0 0; color: #475569; }
    .card { border: 1px solid #d0d7de; border-radius: 8px; padding: 1rem; background: #fff; }
    .table { width: 100%; border-collapse: collapse; }
    .table th, .table td { text-align: left; padding: 0.55rem; border-bottom: 1px solid #e5e7eb; }
    .badge { padding: 0.2rem 0.55rem; border-radius: 999px; font-size: 0.75rem; font-weight: 700; background: #e2e8f0; }
    .badge[data-status='PENDING_APPROVAL'] { background: #fef3c7; color: #92400e; }
    .badge[data-status='EXECUTED'] { background: #d1fae5; color: #065f46; }
    .badge[data-status='REJECTED'], .badge[data-status='FAILED'] { background: #fee2e2; color: #991b1b; }
    .alert--error { padding: 0.65rem 0.85rem; border-radius: 6px; margin-bottom: 0.75rem; background: #fef2f2; color: #991b1b; border: 1px solid #fecaca; }
  `],
})
export class ApprovalsListPageComponent implements OnInit {
  protected readonly store = inject(ChangeRequestsStore);
  selectedStatus: ChangeRequestStatus | '' = 'PENDING_APPROVAL';

  ngOnInit(): void {
    this.reload();
  }

  reload(): void {
    void this.store.loadList(this.selectedStatus || null);
  }
}
