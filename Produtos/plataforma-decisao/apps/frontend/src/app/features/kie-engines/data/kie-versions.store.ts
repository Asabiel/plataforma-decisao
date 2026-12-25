import { Injectable, computed, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { ProblemDetail, normalizeHttpError } from '../../../core/models/problem-detail.model';
import { KieDmnDraftResponse } from '../models/kie-dmn-draft.model';
import { KieEngineResponse } from '../models/kie-engine.model';
import {
  KieDmnSnapshotResponse,
  KieDmnVersionSummaryResponse,
  generateKieIdempotencyKey,
  summarizeKieDraft,
} from '../models/kie-dmn-version.model';
import { KieDmnDraftApiService } from './kie-dmn-draft-api.service';
import { KieEnginesApiService } from './kie-engines-api.service';
import { KieEnginesStore } from './kie-engines.store';
import { KieVersionsApiService } from './kie-versions-api.service';

@Injectable({ providedIn: 'root' })
export class KieVersionsStore {
  private readonly versionsApi = inject(KieVersionsApiService);
  private readonly enginesApi = inject(KieEnginesApiService);
  private readonly enginesStore = inject(KieEnginesStore);
  private readonly draftApi = inject(KieDmnDraftApiService);

  private readonly _engine = signal<KieEngineResponse | null>(null);
  private readonly _draft = signal<KieDmnDraftResponse | null>(null);
  private readonly _versions = signal<readonly KieDmnVersionSummaryResponse[]>([]);
  private readonly _selectedSnapshot = signal<KieDmnSnapshotResponse | null>(null);
  private readonly _page = signal(0);
  private readonly _size = signal(20);
  private readonly _totalElements = signal(0);
  private readonly _totalPages = signal(0);
  private readonly _loading = signal(false);
  private readonly _loadingSnapshot = signal(false);
  private readonly _publishing = signal(false);
  private readonly _error = signal<ProblemDetail | null>(null);
  private readonly _publishError = signal<ProblemDetail | null>(null);
  private readonly _lastPublishedVersion = signal<number | null>(null);
  private readonly _pendingApprovalId = signal<string | null>(null);

  readonly engine = this._engine.asReadonly();
  readonly draft = this._draft.asReadonly();
  readonly versions = this._versions.asReadonly();
  readonly selectedSnapshot = this._selectedSnapshot.asReadonly();
  readonly page = this._page.asReadonly();
  readonly size = this._size.asReadonly();
  readonly totalElements = this._totalElements.asReadonly();
  readonly totalPages = this._totalPages.asReadonly();
  readonly loading = this._loading.asReadonly();
  readonly loadingSnapshot = this._loadingSnapshot.asReadonly();
  readonly publishing = this._publishing.asReadonly();
  readonly error = this._error.asReadonly();
  readonly publishError = this._publishError.asReadonly();
  readonly lastPublishedVersion = this._lastPublishedVersion.asReadonly();
  readonly pendingApprovalId = this._pendingApprovalId.asReadonly();

  readonly activeVersionNumber = computed<number | null>(() => {
    const engineVersion = this._engine()?.latestPublishedVersion;
    if (engineVersion !== null && engineVersion !== undefined) {
      return engineVersion;
    }
    const items = this._versions();
    return items.length > 0 ? items[0].versionNumber : null;
  });

  readonly draftSummary = computed(() => summarizeKieDraft(this._draft()));
  readonly canPublish = computed(
    () => !this._loading() && !this._publishing() && this._draft() !== null
  );
  readonly isEmpty = computed(() => !this._loading() && !this._error() && this._versions().length === 0);
  readonly hasPreviousPage = computed(() => this._page() > 0);
  readonly hasNextPage = computed(() => this._page() + 1 < this._totalPages());

  async loadContext(engineKey: string, page = 0): Promise<void> {
    this._loading.set(true);
    this._error.set(null);
    this._publishError.set(null);
    this._selectedSnapshot.set(null);

    try {
      const [engine, draft, versionsPage] = await Promise.all([
        firstValueFrom(this.enginesApi.getByKey(engineKey)),
        this.loadDraftOptional(engineKey),
        firstValueFrom(this.versionsApi.listVersions(engineKey, page, this._size())),
      ]);
      this._engine.set(engine);
      this._draft.set(draft);
      this._versions.set(versionsPage.items);
      this._page.set(versionsPage.page);
      this._size.set(versionsPage.size);
      this._totalElements.set(versionsPage.totalElements);
      this._totalPages.set(versionsPage.totalPages);
    } catch (err: unknown) {
      this._error.set(normalizeHttpError(err));
    } finally {
      this._loading.set(false);
    }
  }

  async loadPage(engineKey: string, page: number): Promise<void> {
    this._loading.set(true);
    this._error.set(null);

    try {
      const versionsPage = await firstValueFrom(
        this.versionsApi.listVersions(engineKey, page, this._size())
      );
      this._versions.set(versionsPage.items);
      this._page.set(versionsPage.page);
      this._size.set(versionsPage.size);
      this._totalElements.set(versionsPage.totalElements);
      this._totalPages.set(versionsPage.totalPages);
    } catch (err: unknown) {
      this._error.set(normalizeHttpError(err));
    } finally {
      this._loading.set(false);
    }
  }

  async publish(
    engineKey: string,
    releaseNotes: string | null,
    idempotencyKey = generateKieIdempotencyKey()
  ): Promise<KieDmnSnapshotResponse | null> {
    if (this._publishing()) {
      return null;
    }

    const currentDraft = this._draft();
    if (!currentDraft) {
      this._publishError.set({
        type: 'about:blank',
        title: 'Rascunho DMN ausente',
        status: 404,
        detail: 'Salve um modelo DMN válido no Editor DMN antes de publicar.',
        code: 'KIE_DRAFT_NOT_FOUND',
      });
      return null;
    }

    this._publishing.set(true);
    this._publishError.set(null);
    this._lastPublishedVersion.set(null);
    this._pendingApprovalId.set(null);

    try {
      const trimmedNotes = releaseNotes?.trim() ?? '';
      const response = (await firstValueFrom(
        this.versionsApi.publish(
          engineKey,
          {
            expectedDraftVersion: currentDraft.version,
            releaseNotes: trimmedNotes.length > 0 ? trimmedNotes : null,
          },
          idempotencyKey
        )
      )) as KieDmnSnapshotResponse & { changeRequestId?: string };

      if (response.changeRequestId) {
        this._pendingApprovalId.set(response.changeRequestId);
        return null;
      }

      this._lastPublishedVersion.set(response.versionNumber);
      await this.refreshAfterPublish(engineKey);
      return response;
    } catch (err: unknown) {
      this._publishError.set(normalizeHttpError(err));
      return null;
    } finally {
      this._publishing.set(false);
    }
  }

  async inspectVersion(engineKey: string, versionNumber: number): Promise<KieDmnSnapshotResponse | null> {
    this._loadingSnapshot.set(true);
    this._error.set(null);

    try {
      const snapshot = await firstValueFrom(
        this.versionsApi.getVersion(engineKey, versionNumber)
      );
      this._selectedSnapshot.set(snapshot);
      return snapshot;
    } catch (err: unknown) {
      this._error.set(normalizeHttpError(err));
      return null;
    } finally {
      this._loadingSnapshot.set(false);
    }
  }

  closeSnapshot(): void {
    this._selectedSnapshot.set(null);
  }

  clearPublishError(): void {
    this._publishError.set(null);
  }

  clearErrors(): void {
    this._error.set(null);
    this._publishError.set(null);
  }

  reset(): void {
    this._engine.set(null);
    this._draft.set(null);
    this._versions.set([]);
    this._selectedSnapshot.set(null);
    this._page.set(0);
    this._totalElements.set(0);
    this._totalPages.set(0);
    this._loading.set(false);
    this._loadingSnapshot.set(false);
    this._publishing.set(false);
    this._error.set(null);
    this._publishError.set(null);
    this._lastPublishedVersion.set(null);
  }

  private async refreshAfterPublish(engineKey: string): Promise<void> {
    const [engine, draft, versionsPage] = await Promise.all([
      firstValueFrom(this.enginesApi.getByKey(engineKey)),
      this.loadDraftOptional(engineKey),
      firstValueFrom(this.versionsApi.listVersions(engineKey, 0, this._size())),
    ]);
    this._engine.set(engine);
    this._draft.set(draft);
    this._versions.set(versionsPage.items);
    this._page.set(versionsPage.page);
    this._size.set(versionsPage.size);
    this._totalElements.set(versionsPage.totalElements);
    this._totalPages.set(versionsPage.totalPages);
    await this.enginesStore.loadEngineByKey(engineKey);
  }

  private async loadDraftOptional(engineKey: string): Promise<KieDmnDraftResponse | null> {
    try {
      return await firstValueFrom(this.draftApi.getDraft(engineKey));
    } catch (err: unknown) {
      const problem = normalizeHttpError(err);
      if (problem.status === 404 && problem.code === 'KIE_DRAFT_NOT_FOUND') {
        return null;
      }
      throw err;
    }
  }
}
