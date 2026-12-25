import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { GitOpsApiService } from './gitops-api.service';
import { GitOpsStore } from './gitops.store';

describe('GitOpsStore', () => {
  let api: Record<string, ReturnType<typeof vi.fn>>;
  let store: GitOpsStore;

  beforeEach(() => {
    api = {
      listSyncRuns: vi.fn().mockReturnValue(of([{ id: 'r1', commitSha: 'abc' }])),
      getConfig: vi.fn().mockReturnValue(of({ id: 'c1', branch: 'main' })),
      upsertConfig: vi.fn().mockReturnValue(of({ id: 'c1', branch: 'main' })),
    };
    TestBed.configureTestingModule({ providers: [{ provide: GitOpsApiService, useValue: api }] });
    store = TestBed.inject(GitOpsStore);
  });

  it('loads runs/config, saves config and captures errors', async () => {
    const err = new HttpErrorResponse({ status: 422, error: { detail: 'URL bloqueada' } });
    api['listSyncRuns'].mockReturnValueOnce(throwError(() => err));
    api['getConfig'].mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 404 })));
    await store.load('default');
    expect(store.error()?.detail).toBe('URL bloqueada');
    expect(store.config()).toBeNull();
    expect(store.loading()).toBe(false);

    await store.load('default');
    expect(store.syncRuns()).toEqual([{ id: 'r1', commitSha: 'abc' }]);
    expect(store.config()?.branch).toBe('main');
    expect(store.error()).toBeNull();
    expect(store.loading()).toBe(false);

    api['upsertConfig'].mockReturnValueOnce(throwError(() => err));
    expect(await store.saveConfig('default', {
      repositoryUrl: 'http://bad', branch: 'main',
      pathPrefix: '', webhookSecretEnvVarName: 'SECRET', autoCreateChangeRequest: false, enabled: true,
    })).toBeNull();
    expect(store.error()?.detail).toBe('URL bloqueada');
    expect(store.loading()).toBe(false);

    const saved = await store.saveConfig('default', {
      repositoryUrl: 'https://github.com/org/repo.git', branch: 'main',
      pathPrefix: '', webhookSecretEnvVarName: 'SECRET', autoCreateChangeRequest: true, enabled: true,
    });
    expect(saved).toEqual({ id: 'c1', branch: 'main' });
    expect(store.config()).toEqual(saved);
    expect(store.error()).toBeNull();
    expect(store.loading()).toBe(false);
  });
});
