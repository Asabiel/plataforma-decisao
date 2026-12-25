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
import { VersionsApiService } from '../../data/versions-api.service';
import { VersionsStore } from '../../data/versions.store';
import { generateIdempotencyKey } from '../../models/version.model';
import { PublishVersionDialogComponent } from '../../ui/publish-version-dialog/publish-version-dialog.component';
import { VersionHistoryTableComponent } from '../../ui/version-history-table/version-history-table.component';
import { VersionSnapshotDrawerComponent } from '../../ui/version-snapshot-drawer/version-snapshot-drawer.component';

@Component({
  selector: 'app-versions-history-page',
  standalone: true,
  imports: [
    RouterLink,
    FormsModule,
    ProblemDetailAlertComponent,
    PublishVersionDialogComponent,
    VersionHistoryTableComponent,
    VersionSnapshotDrawerComponent,
  ],
  templateUrl: './versions-history.page.html',
  styleUrl: './versions-history.page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class VersionsHistoryPageComponent {
  readonly engineKey = input.required<string>();

  protected readonly store = inject(VersionsStore);
  private readonly versionsApi = inject(VersionsApiService);
  protected readonly dialogOpen = signal(false);
  protected readonly rollbackTarget = signal<number | null>(null);
  protected readonly rollbackFeedback = signal<string | null>(null);
  protected readonly rollbackError = signal<string | null>(null);
  protected rollbackReason = '';
  private readonly publishKey = signal(generateIdempotencyKey());

  protected readonly canOpenPublishDialog = computed(
    () => !this.store.loading() && !this.store.publishing() && this.store.engine() !== null
  );

  constructor() {
    effect(() => {
      const key = this.engineKey();
      untracked(() => {
        if (key) {
          this.dialogOpen.set(false);
          void this.store.loadContext(key);
        }
      });
    });
  }

  protected openPublishDialog(): void {
    this.store.clearPublishError();
    this.publishKey.set(generateIdempotencyKey());
    this.dialogOpen.set(true);
  }

  protected closePublishDialog(): void {
    if (this.store.publishing()) {
      return;
    }
    this.store.clearPublishError();
    this.dialogOpen.set(false);
  }

  protected async onConfirmPublish(releaseNotes: string | null): Promise<void> {
    const published = await this.store.publish(
      this.engineKey(),
      releaseNotes,
      this.publishKey()
    );
    if (published) {
      this.dialogOpen.set(false);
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
        this.versionsApi.rollback(
          this.engineKey(),
          target,
          { reason, expectedLatestVersion: this.store.activeVersionNumber() },
          generateIdempotencyKey()
        )
      );
      if ('changeRequestId' in res) {
        this.rollbackFeedback.set(
          `Solicitação de aprovação 4-olhos criada (${res.changeRequestId}) para restaurar v${target}.`
        );
      } else {
        this.rollbackFeedback.set(
          `Rollback concluído: versão imutável v${res.versionNumber} publicada restaurando v${target}.`
        );
        await this.store.loadContext(this.engineKey());
      }
      this.rollbackTarget.set(null);
    } catch (err) {
      const detail = (err as { error?: { detail?: string } })?.error?.detail;
      this.rollbackError.set(detail ?? 'Falha ao executar rollback.');
    }
  }

  protected onCloseDrawer(): void {
    this.store.closeSnapshotDrawer();
  }

  protected async onChangePage(nextPage: number): Promise<void> {
    await this.store.loadPage(this.engineKey(), nextPage);
  }
}
