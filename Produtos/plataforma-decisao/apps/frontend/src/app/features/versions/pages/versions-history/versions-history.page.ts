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
import { ProblemDetailAlertComponent } from '../../../../shared/ui/problem-detail-alert/problem-detail-alert.component';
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
  protected readonly dialogOpen = signal(false);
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

  protected onCloseDrawer(): void {
    this.store.closeSnapshotDrawer();
  }

  protected async onChangePage(nextPage: number): Promise<void> {
    await this.store.loadPage(this.engineKey(), nextPage);
  }
}
