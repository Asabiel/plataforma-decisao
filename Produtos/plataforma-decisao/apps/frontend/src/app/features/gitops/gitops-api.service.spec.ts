import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { GitOpsApiService } from './gitops-api.service';

describe('GitOpsApiService', () => {
  let api: GitOpsApiService;
  let ctrl: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    api = TestBed.inject(GitOpsApiService);
    ctrl = TestBed.inject(HttpTestingController);
  });

  afterEach(() => ctrl.verify());

  it('calls getConfig, upsertConfig and listSyncRuns', () => {
    api.getConfig('default').subscribe();
    ctrl.expectOne('/api/v1/gitops/configs/default').flush({});

    api.upsertConfig('default', {
      repositoryUrl: 'https://github.com/org/repo.git',
      branch: 'main', pathPrefix: '', webhookSecretEnvVarName: 'SECRET',
      autoCreateChangeRequest: true, enabled: true,
    }).subscribe();
    expect(ctrl.expectOne('/api/v1/gitops/configs/default').request.method).toBe('PUT');

    api.listSyncRuns(10).subscribe();
    ctrl.expectOne('/api/v1/gitops/sync-runs?limit=10').flush([]);
  });
});
