import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { Subject, of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ConnectorsApiService } from './connectors-api.service';
import { ConnectorsStore } from './connectors.store';

describe('ConnectorsStore', () => {
  const apiMock = {
    list: vi.fn(),
    create: vi.fn(),
    update: vi.fn(),
    remove: vi.fn(),
    test: vi.fn(),
  };

  const samplePayload = {
    connectorKey: 'bureau-score',
    name: 'Bureau Score',
    baseUrl: 'https://api.vendor.com',
    pathTemplate: '/v1/score',
    httpMethod: 'POST' as const,
    authType: 'NONE' as const,
    secretEnvVarName: null,
    timeoutMs: 500,
    cacheTtlSeconds: 60,
    fallbackPolicy: 'FAIL_OPEN_DEFAULT' as const,
    defaultValues: {},
    requestMapping: {},
    responseMapping: {},
  };

  beforeEach(() => {
    vi.resetAllMocks();
    TestBed.configureTestingModule({
      providers: [ConnectorsStore, { provide: ConnectorsApiService, useValue: apiMock }],
    });
  });

  it('loads connectors, tracks loading/error state, and handles null items', async () => {
    const subject = new Subject<unknown>();
    apiMock.list.mockReturnValue(subject.asObservable());
    const store = TestBed.inject(ConnectorsStore);
    const loadPromise = store.load('bureau');
    expect(store.loading()).toBe(true);
    subject.next({ items: [{ connectorKey: 'bureau-score', name: 'Bureau' }, { connectorKey: 'other', name: 'Outro' }] });
    subject.complete();
    await loadPromise;

    expect(store.items()).toHaveLength(2);
    expect(store.loading()).toBe(false);
    expect(store.error()).toBeNull();

    apiMock.list.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 500, error: { detail: 'Falha' } })));
    await store.load();
    expect(store.error()?.detail).toBe('Falha');
    expect(store.loading()).toBe(false);

    apiMock.list.mockReturnValue(of({ items: null }));
    await store.load();
    expect(store.error()).toBeNull();
    expect(store.items()).toEqual([]);
  });

  it('creates, updates, tests and removes connectors with full state transitions', async () => {
    const store = TestBed.inject(ConnectorsStore);

    // Create tracks saving flag and appends item
    const createSubj = new Subject<unknown>();
    apiMock.create.mockReturnValue(createSubj.asObservable());
    const createPromise = store.create(samplePayload);
    expect(store.saving()).toBe(true);
    createSubj.next({ ...samplePayload, id: '1', version: 0 });
    createSubj.complete();
    expect(await createPromise).toBe(true);
    expect(store.saving()).toBe(false);
    expect(store.items()).toHaveLength(1);

    // Add second item so update/remove preserve non-matching entries
    apiMock.create.mockReturnValue(of({ ...samplePayload, connectorKey: 'other', name: 'Outro', id: '2', version: 0 }));
    await store.create({ ...samplePayload, connectorKey: 'other' });
    expect(store.items()).toHaveLength(2);

    // Create error sets error and resets saving
    apiMock.create.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 422, error: { detail: 'SSRF' } })));
    expect(await store.create(samplePayload)).toBe(false);
    expect(store.error()?.detail).toBe('SSRF');
    expect(store.saving()).toBe(false);

    // Update clears previous error, updates matching item only, keeps other
    const updSubj = new Subject<unknown>();
    apiMock.update.mockReturnValue(updSubj.asObservable());
    const updPromise = store.update('bureau-score', { ...samplePayload, name: 'Atualizado', version: 0 });
    expect(store.saving()).toBe(true);
    expect(store.error()).toBeNull();
    updSubj.next({ ...samplePayload, name: 'Atualizado', id: '1', version: 1 });
    updSubj.complete();
    expect(await updPromise).toBe(true);
    expect(store.saving()).toBe(false);
    expect(store.items().find((i) => i.connectorKey === 'bureau-score')?.name).toBe('Atualizado');
    expect(store.items().find((i) => i.connectorKey === 'other')?.name).toBe('Outro');

    // Update error
    apiMock.update.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 409, error: { detail: 'Conflito' } })));
    expect(await store.update('bureau-score', { ...samplePayload, version: 0 })).toBe(false);
    expect(store.error()?.detail).toBe('Conflito');
    expect(store.saving()).toBe(false);

    // Test clears previous error and lastTestResult, tracks testing flag
    const testSubj = new Subject<unknown>();
    apiMock.test.mockReturnValue(testSubj.asObservable());
    const testPromise = store.testConnector('bureau-score', { cpf: '123' });
    expect(store.testing()).toBe('bureau-score');
    expect(store.error()).toBeNull();
    expect(store.lastTestResult()).toBeNull();
    testSubj.next({ status: 'OK', latencyMs: 14, httpStatus: 200, mappedOutput: { score: 780 }, warning: null });
    testSubj.complete();
    expect((await testPromise)?.status).toBe('OK');
    expect(store.lastTestResult()?.httpStatus).toBe(200);
    expect(store.testing()).toBeNull();

    // Test error clears previous lastTestResult
    apiMock.test.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 502, error: { detail: 'Erro' } })));
    expect(await store.testConnector('bureau-score')).toBeNull();
    expect(store.lastTestResult()).toBeNull();
    expect(store.error()?.detail).toBe('Erro');
    expect(store.testing()).toBeNull();

    // Remove clears error, removes only matching item, keeps other
    const remSubj = new Subject<void>();
    apiMock.remove.mockReturnValue(remSubj.asObservable());
    const remPromise = store.remove('bureau-score');
    expect(store.saving()).toBe(true);
    expect(store.error()).toBeNull();
    remSubj.next(undefined);
    remSubj.complete();
    expect(await remPromise).toBe(true);
    expect(store.saving()).toBe(false);
    expect(store.items().map((i) => i.connectorKey)).toEqual(['other']);

    // Remove error
    apiMock.remove.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 409, error: { detail: 'Em uso' } })));
    expect(await store.remove('other')).toBe(false);
    expect(store.error()?.detail).toBe('Em uso');
    expect(store.saving()).toBe(false);
  });
});
