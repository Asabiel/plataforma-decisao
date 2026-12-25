import { Injectable, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { ProblemDetail, normalizeHttpError } from '../../core/models/problem-detail.model';
import { CreateMlModelRequest, MlModel, MlModelVersion, MlModelsApiService } from './ml-models-api.service';

@Injectable({ providedIn: 'root' })
export class MlModelsStore {
  private readonly api = inject(MlModelsApiService);

  readonly models = signal<MlModel[]>([]);
  readonly selectedModel = signal<MlModel | null>(null);
  readonly versions = signal<MlModelVersion[]>([]);
  readonly loading = signal(false);
  readonly error = signal<ProblemDetail | null>(null);

  async loadAll(): Promise<void> {
    this.loading.set(true);
    this.error.set(null);
    try {
      this.models.set(await firstValueFrom(this.api.list()));
    } catch (err) {
      this.error.set(normalizeHttpError(err));
    } finally {
      this.loading.set(false);
    }
  }

  async create(req: CreateMlModelRequest): Promise<MlModel | null> {
    this.loading.set(true);
    this.error.set(null);
    try {
      const created = await firstValueFrom(this.api.create(req));
      this.models.update((list) => [...list, created]);
      return created;
    } catch (err) {
      this.error.set(normalizeHttpError(err));
      return null;
    } finally {
      this.loading.set(false);
    }
  }

  async loadDetail(modelKey: string): Promise<void> {
    this.loading.set(true);
    this.error.set(null);
    try {
      const [model, versions] = await Promise.all([
        firstValueFrom(this.api.get(modelKey)),
        firstValueFrom(this.api.listVersions(modelKey)),
      ]);
      this.selectedModel.set(model);
      this.versions.set(versions);
    } catch (err) {
      this.error.set(normalizeHttpError(err));
    } finally {
      this.loading.set(false);
    }
  }

  async uploadVersion(modelKey: string, file: File, releaseNotes = ''): Promise<MlModelVersion | null> {
    this.loading.set(true);
    this.error.set(null);
    try {
      const uploaded = await firstValueFrom(this.api.uploadVersion(modelKey, file, releaseNotes));
      this.versions.update((list) => [uploaded, ...list]);
      return uploaded;
    } catch (err) {
      this.error.set(normalizeHttpError(err));
      return null;
    } finally {
      this.loading.set(false);
    }
  }

  async deprecate(modelKey: string): Promise<boolean> {
    this.error.set(null);
    try {
      const updated = await firstValueFrom(this.api.deprecate(modelKey));
      this.models.update((list) => list.map((m) => (m.modelKey === modelKey ? updated : m)));
      return true;
    } catch (err) {
      this.error.set(normalizeHttpError(err));
      return false;
    }
  }
}
