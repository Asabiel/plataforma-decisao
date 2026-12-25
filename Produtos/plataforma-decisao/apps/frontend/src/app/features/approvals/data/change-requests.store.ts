import { Injectable, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { ChangeRequestDto, ChangeRequestStatus } from '../models/change-request.model';
import { ChangeRequestsApiService } from './change-requests-api.service';

@Injectable({ providedIn: 'root' })
export class ChangeRequestsStore {
  private readonly api = inject(ChangeRequestsApiService);

  readonly items = signal<readonly ChangeRequestDto[]>([]);
  readonly selected = signal<ChangeRequestDto | null>(null);
  readonly pendingCount = signal(0);
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);

  async refreshPendingCount(): Promise<void> {
    try {
      const page = await firstValueFrom(this.api.list('PENDING_APPROVAL', 0, 1));
      this.pendingCount.set(page.totalElements);
    } catch {
      // ignora silenciosamente se não autenticado
    }
  }

  async loadList(status?: ChangeRequestStatus | null): Promise<void> {
    this.loading.set(true);
    this.error.set(null);
    try {
      const page = await firstValueFrom(this.api.list(status ?? null, 0, 50));
      this.items.set(page.items);
      if (status === 'PENDING_APPROVAL' || !status) {
        const pending = page.items.filter((i) => i.status === 'PENDING_APPROVAL').length;
        this.pendingCount.set(status === 'PENDING_APPROVAL' ? page.totalElements : pending);
      }
    } catch (err) {
      this.error.set(extractMessage(err, 'Falha ao carregar fila de aprovações.'));
    } finally {
      this.loading.set(false);
    }
  }

  async loadDetail(id: string): Promise<void> {
    this.loading.set(true);
    this.error.set(null);
    try {
      this.selected.set(await firstValueFrom(this.api.getById(id)));
    } catch (err) {
      this.error.set(extractMessage(err, 'Falha ao carregar solicitação de mudança.'));
    } finally {
      this.loading.set(false);
    }
  }

  async approve(id: string, comment?: string): Promise<ChangeRequestDto | null> {
    this.error.set(null);
    try {
      const updated = await firstValueFrom(this.api.approve(id, comment));
      this.selected.set(updated);
      await this.refreshPendingCount();
      return updated;
    } catch (err) {
      this.error.set(extractMessage(err, 'Falha ao aprovar solicitação.'));
      return null;
    }
  }

  async reject(id: string, reason: string): Promise<ChangeRequestDto | null> {
    this.error.set(null);
    try {
      const updated = await firstValueFrom(this.api.reject(id, reason));
      this.selected.set(updated);
      await this.refreshPendingCount();
      return updated;
    } catch (err) {
      this.error.set(extractMessage(err, 'Falha ao rejeitar solicitação.'));
      return null;
    }
  }

  async cancel(id: string): Promise<ChangeRequestDto | null> {
    this.error.set(null);
    try {
      const updated = await firstValueFrom(this.api.cancel(id));
      this.selected.set(updated);
      await this.refreshPendingCount();
      return updated;
    } catch (err) {
      this.error.set(extractMessage(err, 'Falha ao cancelar solicitação.'));
      return null;
    }
  }
}

function extractMessage(err: unknown, fallback: string): string {
  if (err && typeof err === 'object') {
    const e = err as { error?: { detail?: string; title?: string }; message?: string };
    return e.error?.detail ?? e.error?.title ?? e.message ?? fallback;
  }
  return fallback;
}
