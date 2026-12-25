import { ChangeDetectionStrategy, Component, OnInit, computed, inject, input, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../../../core/auth/auth.service';
import { VersionDiffViewerComponent } from '../../../../shared/ui/version-diff-viewer/version-diff-viewer.component';
import { KieVersionsApiService } from '../../../kie-engines/data/kie-versions-api.service';
import { KieDmnDiffResponse } from '../../../kie-engines/models/kie-dmn-version.model';
import { VersionsApiService } from '../../../versions/data/versions-api.service';
import { NativeVersionDiffResponse } from '../../../versions/models/version.model';
import { ChangeRequestsStore } from '../../data/change-requests.store';
import { isSelfApproval } from '../../models/change-request.model';
import { firstValueFrom } from 'rxjs';

@Component({
  selector: 'app-approval-detail-page',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink, VersionDiffViewerComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <a routerLink="/approvals">&larr; Voltar para fila de aprovações</a>

    @if (store.error(); as err) {
      <div class="alert alert--error" role="alert">{{ err }}</div>
    }

    @if (store.selected(); as cr) {
      <section class="card">
        <header class="head">
          <div>
            <h1>Solicitação {{ cr.id }}</h1>
            <p>{{ cr.type }} — Motor <strong>{{ cr.engineKey }}</strong> ({{ cr.engineType }})</p>
          </div>
          <span class="badge" [attr.data-status]="cr.status">{{ cr.status }}</span>
        </header>

        <dl class="meta">
          <div><dt>Solicitante</dt><dd>{{ cr.requesterName }} ({{ cr.requesterId }})</dd></div>
          <div><dt>Aprovador</dt><dd>{{ cr.approverName ?? '—' }}</dd></div>
          <div><dt>Versão alvo / rollback</dt><dd>{{ cr.targetRollbackVersion ? 'Rollback para v' + cr.targetRollbackVersion : 'Draft v' + cr.targetDraftVersion }}</dd></div>
          <div><dt>Versão publicada</dt><dd>{{ cr.resultVersionNumber ? 'v' + cr.resultVersionNumber : '—' }}</dd></div>
          <div><dt>Justificativa</dt><dd>{{ cr.reason ?? '—' }}</dd></div>
          <div><dt>Regressão</dt><dd>{{ cr.regressionRunId ?? 'Não vinculada' }}</dd></div>
        </dl>

        @if (cr.status === 'PENDING_APPROVAL') {
          <div class="decision-box">
            @if (selfApprovalBlocked()) {
              <p class="warn-text" data-testid="self-approval-warning">
                Autoaprovação proibida (RN-022): outro usuário com papel APPROVER deve aprovar esta solicitação.
              </p>
            }
            <label>Comentário / Justificativa
              <textarea [(ngModel)]="comment" rows="2" placeholder="Obrigatório para rejeição"></textarea>
            </label>
            <div class="decision-actions">
              <button
                class="btn btn--primary"
                type="button"
                (click)="approve(cr.id)"
                [disabled]="selfApprovalBlocked()"
                [title]="selfApprovalBlocked() ? 'Você não pode aprovar sua própria solicitação (RN-022)' : ''"
                data-testid="approve-btn"
              >
                Aprovar e Executar
              </button>
              <button class="btn btn--danger" type="button" (click)="reject(cr.id)" [disabled]="!comment.trim()">
                Rejeitar
              </button>
              <button class="btn btn--ghost" type="button" (click)="cancel(cr.id)">
                Cancelar
              </button>
            </div>
          </div>
        }
      </section>

      @if (nativeDiff() || kieDiff()) {
        <app-version-diff-viewer [nativeDiff]="nativeDiff()" [kieDiff]="kieDiff()" />
      }
    }
  `,
  styles: [`
    .card { border: 1px solid #d0d7de; border-radius: 8px; padding: 1rem; background: #fff; margin: 1rem 0; }
    .head { display: flex; justify-content: space-between; align-items: flex-start; }
    .meta { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 0.75rem; }
    .meta dt { font-size: 0.78rem; color: #64748b; }
    .meta dd { margin: 0.15rem 0 0; font-weight: 500; }
    .decision-box { margin-top: 1rem; padding-top: 1rem; border-top: 1px solid #e5e7eb; display: grid; gap: 0.75rem; }
    .decision-box textarea { width: 100%; border: 1px solid #cbd5e1; border-radius: 6px; padding: 0.5rem; }
    .decision-actions { display: flex; gap: 0.5rem; }
    .warn-text { color: #92400e; background: #fffbeb; padding: 0.5rem 0.75rem; border-radius: 6px; margin: 0; }
    .alert--error { padding: 0.65rem 0.85rem; border-radius: 6px; margin: 0.75rem 0; background: #fef2f2; color: #991b1b; }
    .badge { padding: 0.25rem 0.6rem; border-radius: 999px; font-size: 0.75rem; font-weight: 700; background: #e2e8f0; }
    .badge[data-status='PENDING_APPROVAL'] { background: #fef3c7; color: #92400e; }
    .badge[data-status='EXECUTED'] { background: #d1fae5; color: #065f46; }
  `],
})
export class ApprovalDetailPageComponent implements OnInit {
  readonly id = input.required<string>();
  protected readonly store = inject(ChangeRequestsStore);
  private readonly auth = inject(AuthService);
  private readonly versionsApi = inject(VersionsApiService);
  private readonly kieVersionsApi = inject(KieVersionsApiService);

  readonly nativeDiff = signal<NativeVersionDiffResponse | null>(null);
  readonly kieDiff = signal<KieDmnDiffResponse | null>(null);
  readonly selfApprovalBlocked = computed(() => {
    const cr = this.store.selected();
    return cr ? isSelfApproval(cr, this.auth.actorId()) : false;
  });

  comment = '';

  async ngOnInit(): Promise<void> {
    await this.store.loadDetail(this.id());
    await this.loadDiffPreview();
  }

  private async loadDiffPreview(): Promise<void> {
    const cr = this.store.selected();
    if (!cr || cr.targetRollbackVersion == null) {
      return;
    }
    const from = String(cr.targetRollbackVersion);
    const to = cr.targetDraftVersion ? String(cr.targetDraftVersion) : 'DRAFT';
    if (from === to) {
      return;
    }
    try {
      if (cr.engineType === 'NATIVE') {
        this.nativeDiff.set(await firstValueFrom(this.versionsApi.getDiff(cr.engineKey, from, to)));
      } else {
        this.kieDiff.set(await firstValueFrom(this.kieVersionsApi.getDiff(cr.engineKey, from, to)));
      }
    } catch {
      // preview de diff é opcional caso versão não exista mais
    }
  }

  async approve(id: string): Promise<void> {
    await this.store.approve(id, this.comment);
  }

  async reject(id: string): Promise<void> {
    if (!this.comment.trim()) {
      return;
    }
    await this.store.reject(id, this.comment);
  }

  async cancel(id: string): Promise<void> {
    await this.store.cancel(id);
  }
}
