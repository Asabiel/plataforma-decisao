import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ChangeRequestsStore } from './change-requests.store';
import { ChangeRequestDto, isSelfApproval } from '../models/change-request.model';

const SAMPLE_CR: ChangeRequestDto = {
  id: 'cr-1',
  engineType: 'NATIVE',
  engineKey: 'credito-pf',
  type: 'PUBLISH_NATIVE',
  status: 'PENDING_APPROVAL',
  requesterId: 'alice',
  requesterName: 'Alice',
  approverId: null,
  approverName: null,
  targetDraftVersion: 2,
  targetChecksumSha256: 'sha',
  targetRollbackVersion: null,
  payloadSnapshot: {},
  staticAnalysisSummary: null,
  regressionRunId: 'run-1',
  reason: 'Publicação v2',
  decisionComment: null,
  resultVersionNumber: null,
  failureReason: null,
  version: 0,
  createdAt: '2026-12-24T12:00:00Z',
  decidedAt: null,
};

describe('ChangeRequestsStore & isSelfApproval', () => {
  let store: ChangeRequestsStore;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    store = TestBed.inject(ChangeRequestsStore);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('detects self approval case-insensitively', () => {
    expect(isSelfApproval(SAMPLE_CR, 'alice')).toBe(true);
    expect(isSelfApproval(SAMPLE_CR, ' ALICE ')).toBe(true);
    expect(isSelfApproval(SAMPLE_CR, 'bob')).toBe(false);
    expect(isSelfApproval(SAMPLE_CR, null)).toBe(false);
  });

  it('loads list, detail, approves, rejects and cancels change request', async () => {
    const listP = store.loadList('PENDING_APPROVAL');
    expect(store.loading()).toBe(true);
    httpMock.expectOne('/api/v1/change-requests?page=0&size=50&status=PENDING_APPROVAL').flush({
      items: [SAMPLE_CR], page: 0, size: 50, totalElements: 1, totalPages: 1,
    });
    await listP;
    expect(store.loading()).toBe(false);
    expect(store.pendingCount()).toBe(1);
    expect(store.items()).toEqual([SAMPLE_CR]);

    const allP = store.loadList(null);
    httpMock.expectOne('/api/v1/change-requests?page=0&size=50').flush({
      items: [SAMPLE_CR, { ...SAMPLE_CR, id: 'cr-2', status: 'EXECUTED' }], page: 0, size: 50, totalElements: 2, totalPages: 1,
    });
    await allP;
    expect(store.pendingCount()).toBe(1);

    const detP = store.loadDetail('cr-1');
    httpMock.expectOne('/api/v1/change-requests/cr-1').flush(SAMPLE_CR);
    await detP;
    expect(store.selected()?.id).toBe('cr-1');

    store.error.set('stale');
    const approveP = store.approve('cr-1', '  OK  ');
    expect(store.error()).toBeNull();
    const appReq = httpMock.expectOne('/api/v1/change-requests/cr-1/approve');
    expect(appReq.request.body).toEqual({ comment: 'OK' });
    appReq.flush({ ...SAMPLE_CR, status: 'EXECUTED', approverId: 'bob', resultVersionNumber: 3 });
    await Promise.resolve();
    httpMock.expectOne('/api/v1/change-requests?page=0&size=1&status=PENDING_APPROVAL').flush({
      items: [], page: 0, size: 1, totalElements: 0, totalPages: 0,
    });
    const res = await approveP;
    expect(res?.status).toBe('EXECUTED');
    expect(store.pendingCount()).toBe(0);

    store.error.set('stale');
    const rejP = store.reject('cr-1', '  falta teste  ');
    expect(store.error()).toBeNull();
    const rejReq = httpMock.expectOne('/api/v1/change-requests/cr-1/reject');
    expect(rejReq.request.body).toEqual({ reason: 'falta teste' });
    rejReq.flush({ ...SAMPLE_CR, status: 'REJECTED' });
    await Promise.resolve();
    httpMock.expectOne('/api/v1/change-requests?page=0&size=1&status=PENDING_APPROVAL').flush({
      items: [], page: 0, size: 1, totalElements: 0, totalPages: 0,
    });
    expect((await rejP)?.status).toBe('REJECTED');

    store.error.set('stale');
    const canP = store.cancel('cr-1');
    expect(store.error()).toBeNull();
    httpMock.expectOne('/api/v1/change-requests/cr-1/cancel').flush({ ...SAMPLE_CR, status: 'CANCELLED' });
    await Promise.resolve();
    httpMock.expectOne('/api/v1/change-requests?page=0&size=1&status=PENDING_APPROVAL').flush({
      items: [], page: 0, size: 1, totalElements: 0, totalPages: 0,
    });
    expect((await canP)?.status).toBe('CANCELLED');
  });

  it('captures errors and ignores unauthorized pending count refresh', async () => {
    const refreshP = store.refreshPendingCount();
    httpMock.expectOne('/api/v1/change-requests?page=0&size=1&status=PENDING_APPROVAL').flush('unauth', { status: 401, statusText: 'Unauthorized' });
    await refreshP;

    const listP = store.loadList('EXECUTED');
    httpMock.expectOne('/api/v1/change-requests?page=0&size=50&status=EXECUTED').flush(
      { detail: 'Erro lista' }, { status: 500, statusText: 'Err' }
    );
    await listP;
    expect(store.error()).toBe('Erro lista');
    expect(store.loading()).toBe(false);

    const detErrP = store.loadDetail('missing');
    httpMock.expectOne('/api/v1/change-requests/missing').flush(
      { title: 'Não encontrado' }, { status: 404, statusText: 'Not Found' }
    );
    await detErrP;
    expect(store.error()).toBe('Não encontrado');

    const detClearP = store.loadDetail('cr-ok');
    expect(store.error()).toBeNull();
    httpMock.expectOne('/api/v1/change-requests/cr-ok').flush(SAMPLE_CR);
    await detClearP;

    const appP = store.approve('cr-1');
    httpMock.expectOne('/api/v1/change-requests/cr-1/approve').flush(
      { detail: 'Autoaprovação proibida' }, { status: 403, statusText: 'Forbidden' }
    );
    expect(await appP).toBeNull();
    expect(store.error()).toBe('Autoaprovação proibida');

    const rejP = store.reject('cr-1', 'x');
    httpMock.expectOne('/api/v1/change-requests/cr-1/reject').flush(
      { detail: 'Erro reject' }, { status: 400, statusText: 'Bad' }
    );
    expect(await rejP).toBeNull();
    expect(store.error()).toBe('Erro reject');

    store.error.set('stale');
    const canP = store.cancel('cr-1');
    expect(store.error()).toBeNull();
    httpMock.expectOne('/api/v1/change-requests/cr-1/cancel').flush(
      { detail: 'Erro cancel' }, { status: 403, statusText: 'Forbidden' }
    );
    expect(await canP).toBeNull();
    expect(store.error()).toBe('Erro cancel');
  });
});
