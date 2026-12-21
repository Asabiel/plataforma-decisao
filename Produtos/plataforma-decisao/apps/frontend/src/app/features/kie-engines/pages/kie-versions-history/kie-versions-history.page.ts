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
import { KieVersionsStore } from '../../data/kie-versions.store';
import { KiePublishVersionDialogComponent } from '../../ui/kie-publish-version-dialog/kie-publish-version-dialog.component';
import { KieVersionHistoryTableComponent } from '../../ui/kie-version-history-table/kie-version-history-table.component';
import { KieVersionSnapshotDrawerComponent } from '../../ui/kie-version-snapshot-drawer/kie-version-snapshot-drawer.component';

@Component({
  selector: 'app-kie-versions-history-page',
  standalone: true,
  imports: [
    RouterLink,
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
  protected readonly publishDialogOpen = signal(false);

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

  protected async onChangePage(nextPage: number): Promise<void> {
    await this.store.loadPage(this.engineKey(), nextPage);
  }
}
