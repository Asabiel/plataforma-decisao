import {
  ChangeDetectionStrategy,
  Component,
  computed,
  effect,
  inject,
  input,
  signal,
  untracked,
} from '@angular/core';
import { RouterLink } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { firstValueFrom } from 'rxjs';
import { ProblemDetailAlertComponent } from '../../../../shared/ui/problem-detail-alert/problem-detail-alert.component';
import { KieVersionsApiService } from '../../data/kie-versions-api.service';
import { KieVersionsStore } from '../../data/kie-versions.store';
import { generateKieIdempotencyKey } from '../../models/kie-dmn-version.model';
import { KiePublishVersionDialogComponent } from '../../ui/kie-publish-version-dialog/kie-publish-version-dialog.component';
import { KieVersionHistoryTableComponent } from '../../ui/kie-version-history-table/kie-version-history-table.component';
import { KieVersionSnapshotDrawerComponent } from '../../ui/kie-version-snapshot-drawer/kie-version-snapshot-drawer.component';

@Component({
  selector: 'app-kie-versions-history-page',
  standalone: true,
  imports: [
    RouterLink,
    FormsModule,
    ProblemDetailAlertComponent,
    KiePublishVersionDialogComponent,
    KieVersionHistoryTableComponent,
    KieVersionSnapshotDrawerComponent,
  ],
  templateUrl: './kie-versions-history.page.html',
  styleUrl: './kie-versions-history.page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class KieVersionsHistoryPageComponent {
  readonly engineKey = input.required<string>();

  protected readonly store = inject(KieVersionsStore);
  private readonly kieVersionsApi = inject(KieVersionsApiService);
  protected readonly publishDialogOpen = signal(false);
  protected readonly rollbackTarget = signal<number | null>(null);
  protected readonly rollbackFeedback = signal<string | null>(null);
  protected readonly rollbackError = signal<string | null>(null);
  protected rollbackReason = '';

  protected readonly canOpenPublishDialog = computed(
    () => !this.store.loading() && !this.store.publishing() && Boolean(this.store.engine())
  );

  constructor() {
    effect(() => {
      const key = this.engineKey();
      untracked(() => {
        this.publishDialogOpen.set(false);
        this.store.reset();
        if (key) {
          void this.store.loadContext(key);
        }
      });
    });
  }

  protected openPublishDialog(): void {
    this.store.clearPublishError();
    this.publishDialogOpen.set(true);
  }

  protected closePublishDialog(): void {
    this.publishDialogOpen.set(false);
    this.store.clearPublishError();
  }

  protected async onConfirmPublish(releaseNotes: string | null): Promise<void> {
    const published = await this.store.publish(this.engineKey(), releaseNotes);
    if (published) {
      this.publishDialogOpen.set(false);
    }
  }

  protected async onInspectVersion(versionNumber: number): Promise<void> {
    await this.store.inspectVersion(this.engineKey(), versionNumber);
  }

  protected onOpenRollback(versionNumber: number): void {
    this.rollbackTarget.set(versionNumber);
    this.rollbackReason = '';
    this.rollbackError.set(null);
    this.rollbackFeedback.set(null);
  }

  protected onCancelRollback(): void {
    this.rollbackTarget.set(null);
  }

  protected async onConfirmRollback(): Promise<void> {
    const target = this.rollbackTarget();
    const reason = this.rollbackReason.trim();
    if (!target || reason.length < 5) {
      this.rollbackError.set('Informe uma justificativa entre 5 e 500 caracteres.');
      return;
    }
    this.rollbackError.set(null);
    try {
      const res = await firstValueFrom(
        this.kieVersionsApi.rollback(
          this.engineKey(),
          target,
          { reason, expectedLatestVersion: this.store.activeVersionNumber() },
          generateKieIdempotencyKey()
        )
      );
      if ('changeRequestId' in res) {
        this.rollbackFeedback.set(
          `Solicitação de aprovação 4-olhos criada (${res.changeRequestId}) para restaurar v${target}.`
        );
      } else {
        this.rollbackFeedback.set(
          `Rollback DMN concluído: versão imutável v${res.versionNumber} publicada restaurando v${target}.`
        );
        await this.store.loadContext(this.engineKey());
      }
      this.rollbackTarget.set(null);
    } catch (err) {
      const detail = (err as { error?: { detail?: string } })?.error?.detail;
      this.rollbackError.set(detail ?? 'Falha ao executar rollback DMN.');
    }
  }

  protected async onChangePage(nextPage: number): Promise<void> {
    await this.store.loadPage(this.engineKey(), nextPage);
  }
}
