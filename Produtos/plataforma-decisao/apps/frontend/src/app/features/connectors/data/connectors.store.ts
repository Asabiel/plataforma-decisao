import { Injectable, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { ProblemDetail, normalizeHttpError } from '../../../core/models/problem-detail.model';
import { ConnectorDto, ConnectorTestResultDto, UpsertConnectorRequest } from '../models/connector.model';
import { ConnectorsApiService } from './connectors-api.service';

@Injectable({ providedIn: 'root' })
export class ConnectorsStore {
  private readonly api = inject(ConnectorsApiService);

  private readonly _loading = signal(false);
  private readonly _saving = signal(false);
  private readonly _testing = signal<string | null>(null);
  private readonly _error = signal<ProblemDetail | null>(null);
  private readonly _items = signal<readonly ConnectorDto[]>([]);
  private readonly _lastTestResult = signal<ConnectorTestResultDto | null>(null);

  readonly loading = this._loading.asReadonly();
  readonly saving = this._saving.asReadonly();
  readonly testing = this._testing.asReadonly();
  readonly error = this._error.asReadonly();
  readonly items = this._items.asReadonly();
  readonly lastTestResult = this._lastTestResult.asReadonly();

  async load(search?: string): Promise<void> {
    this._loading.set(true);
    this._error.set(null);
    try {
      const res = await firstValueFrom(this.api.list(search));
      this._items.set(res.items ?? []);
    } catch (err) {
      this._error.set(normalizeHttpError(err));
    } finally {
      this._loading.set(false);
    }
  }

  async create(payload: UpsertConnectorRequest): Promise<boolean> {
    this._saving.set(true);
    this._error.set(null);
    try {
      const created = await firstValueFrom(this.api.create(payload));
      this._items.update((list) => [...list, created]);
      return true;
    } catch (err) {
      this._error.set(normalizeHttpError(err));
      return false;
    } finally {
      this._saving.set(false);
    }
  }

  async update(connectorKey: string, payload: UpsertConnectorRequest): Promise<boolean> {
    this._saving.set(true);
    this._error.set(null);
    try {
      const updated = await firstValueFrom(this.api.update(connectorKey, payload));
      this._items.update((list) =>
        list.map((item) => (item.connectorKey === connectorKey ? updated : item)),
      );
      return true;
    } catch (err) {
      this._error.set(normalizeHttpError(err));
      return false;
    } finally {
      this._saving.set(false);
    }
  }

  async remove(connectorKey: string): Promise<boolean> {
    this._saving.set(true);
    this._error.set(null);
    try {
      await firstValueFrom(this.api.remove(connectorKey));
      this._items.update((list) => list.filter((item) => item.connectorKey !== connectorKey));
      return true;
    } catch (err) {
      this._error.set(normalizeHttpError(err));
      return false;
    } finally {
      this._saving.set(false);
    }
  }

  async testConnector(connectorKey: string, sampleInput: Record<string, unknown> = {}): Promise<ConnectorTestResultDto | null> {
    this._testing.set(connectorKey);
    this._error.set(null);
    this._lastTestResult.set(null);
    try {
      const res = await firstValueFrom(this.api.test(connectorKey, sampleInput));
      this._lastTestResult.set(res);
      return res;
    } catch (err) {
      this._error.set(normalizeHttpError(err));
      return null;
    } finally {
      this._testing.set(null);
    }
  }
}
