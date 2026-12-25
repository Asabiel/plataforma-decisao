import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { MlModel, MlModelVersion, MlModelsApiService } from './ml-models-api.service';
import { MlModelsStore } from './ml-models.store';

describe('MlModelsStore', () => {
  const sampleModel: MlModel = {
    id: '1', tenantId: 'default', modelKey: 'm1', name: 'M1', description: '',
    format: 'ONNX', status: 'ACTIVE', latestVersion: 1, createdBy: 'alice', createdAt: '', updatedAt: '',
  };
  const sampleVer: MlModelVersion = {
    id: 'v1', modelKey: 'm1', versionNumber: 1, format: 'ONNX', checksumSha256: 'abc',
    sizeBytes: 10, inputSchema: [], outputSchema: [], algorithmName: 'ONNX', releaseNotes: '', uploadedBy: 'alice', uploadedAt: '',
  };

  let api: Record<string, ReturnType<typeof vi.fn>>;
  let store: MlModelsStore;

  beforeEach(() => {
    api = {
      list: vi.fn().mockReturnValue(of([sampleModel])),
      get: vi.fn().mockReturnValue(of(sampleModel)),
      create: vi.fn().mockReturnValue(of(sampleModel)),
      listVersions: vi.fn().mockReturnValue(of([sampleVer])),
      uploadVersion: vi.fn().mockReturnValue(of(sampleVer)),
      deprecate: vi.fn().mockReturnValue(of({ ...sampleModel, status: 'DEPRECATED' })),
    };
    TestBed.configureTestingModule({ providers: [{ provide: MlModelsApiService, useValue: api }] });
    store = TestBed.inject(MlModelsStore);
  });

  it('loads, creates, uploads, deprecates and handles HttpErrorResponse', async () => {
    const otherModel: MlModel = { ...sampleModel, id: '2', modelKey: 'm2', name: 'M2' };
    const err = new HttpErrorResponse({ status: 409, error: { detail: 'Em uso' } });

    api['list'].mockReturnValueOnce(throwError(() => err));
    await store.loadAll();
    expect(store.error()?.detail).toBe('Em uso');
    expect(store.loading()).toBe(false);

    api['list'].mockReturnValueOnce(of([sampleModel, otherModel]));
    await store.loadAll();
    expect(store.models()).toEqual([sampleModel, otherModel]);
    expect(store.error()).toBeNull();
    expect(store.loading()).toBe(false);

    api['create'].mockReturnValueOnce(throwError(() => err));
    expect(await store.create({ modelKey: 'm1', name: 'M1', format: 'ONNX' })).toBeNull();
    expect(store.error()?.detail).toBe('Em uso');
    expect(store.loading()).toBe(false);

    const newModel: MlModel = { ...sampleModel, id: '3', modelKey: 'm3', name: 'M3' };
    api['create'].mockReturnValueOnce(of(newModel));
    const created = await store.create({ modelKey: 'm3', name: 'M3', format: 'ONNX' });
    expect(created).toEqual(newModel);
    expect(store.models()).toEqual([sampleModel, otherModel, newModel]);
    expect(store.error()).toBeNull();
    expect(store.loading()).toBe(false);

    api['get'].mockReturnValueOnce(throwError(() => err));
    await store.loadDetail('m1');
    expect(store.error()?.status).toBe(409);
    expect(store.loading()).toBe(false);

    await store.loadDetail('m1');
    expect(store.selectedModel()).toEqual(sampleModel);
    expect(store.versions()).toEqual([sampleVer]);
    expect(store.error()).toBeNull();
    expect(store.loading()).toBe(false);

    api['uploadVersion'].mockReturnValueOnce(throwError(() => err));
    expect(await store.uploadVersion('m1', new File(['a'], 'm1.onnx'))).toBeNull();
    expect(store.error()?.status).toBe(409);
    expect(store.loading()).toBe(false);

    const v2: MlModelVersion = { ...sampleVer, id: 'v2', versionNumber: 2 };
    api['uploadVersion'].mockReturnValueOnce(of(v2));
    const uploaded = await store.uploadVersion('m1', new File(['a'], 'm1.onnx'), 'v2');
    expect(uploaded).toEqual(v2);
    expect(store.versions()).toEqual([v2, sampleVer]);
    expect(store.error()).toBeNull();
    expect(store.loading()).toBe(false);

    api['deprecate'].mockReturnValueOnce(throwError(() => err));
    expect(await store.deprecate('m1')).toBe(false);
    expect(store.error()?.status).toBe(409);

    expect(await store.deprecate('m1')).toBe(true);
    expect(store.error()).toBeNull();
    expect(store.models().find((m) => m.modelKey === 'm1')?.status).toBe('DEPRECATED');
    expect(store.models().find((m) => m.modelKey === 'm2')?.status).toBe('ACTIVE');
  });
});
