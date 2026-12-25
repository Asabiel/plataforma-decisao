import { TestBed } from '@angular/core/testing';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { HttpClient } from '@angular/common/http';
import { ActivatedRouteSnapshot, RouterStateSnapshot } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { AuthService } from './auth.service';
import { authInterceptor } from './auth.interceptor';
import { authGuard, roleGuard } from './auth.guard';

describe('core/auth', () => {
  let service: AuthService;
  let httpMock: HttpTestingController;
  let http: HttpClient;

  beforeEach(() => {
    sessionStorage.clear();
    localStorage.clear();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    service = TestBed.inject(AuthService);
    httpMock = TestBed.inject(HttpTestingController);
    http = TestBed.inject(HttpClient);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('initializes in local permissive mode, loads principal once, and clears headers', async () => {
    const initPromise = service.initialize();
    httpMock.expectOne('/api/v1/auth/config').flush({ securityEnabled: false, issuerUri: null, clientId: null });
    await Promise.resolve();
    httpMock.expectOne('/api/v1/auth/me').flush({
      actorId: 'portal-analyst',
      displayName: 'portal-analyst',
      roles: ['AUTHOR', 'APPROVER'],
    });
    await initPromise;
    await service.initialize();

    expect(service.securityEnabled()).toBe(false);
    expect(service.issuerUri()).toBeNull();
    expect(service.clientId()).toBeNull();
    expect(service.initialized()).toBe(true);
    expect(service.isAuthenticated()).toBe(true);
    expect(service.actorId()).toBe('portal-analyst');
    expect(service.hasRole('AUTHOR')).toBe(true);
    expect(service.hasAnyRole(['ADMIN', 'APPROVER'])).toBe(true);
    expect(service.hasRole('OPERATOR')).toBe(false);

    const route = {} as ActivatedRouteSnapshot;
    const state = {} as RouterStateSnapshot;
    expect(await TestBed.runInInjectionContext(() => roleGuard(['ADMIN'])(route, state))).toBe(true);

    service.setLocalActorHeader('alice');
    expect(service.getLocalActorHeader()).toBe('alice');
    service.setLocalActorHeader('   ');
    expect(service.getLocalActorHeader()).toBeNull();
  });

  it('handles config error gracefully and treats ADMIN as matching any role', async () => {
    const initP = service.initialize();
    httpMock.expectOne('/api/v1/auth/config').flush('boom', { status: 500, statusText: 'Err' });
    await initP;

    expect(service.securityEnabled()).toBe(false);
    expect(service.initialized()).toBe(true);

    service.principal.set({ actorId: 'root', displayName: 'Root', roles: ['ADMIN'] });
    expect(service.hasRole('APPROVER')).toBe(true);
    expect(service.hasRole('VIEWER')).toBe(true);
  });

  it('sends Bearer token when present, blocks unauthenticated in OIDC mode, and skips non-/api requests', async () => {
    const externalP = firstValueFrom(http.get('https://external.example/data'));
    const extReq = httpMock.expectOne('https://external.example/data');
    expect(extReq.request.headers.has('Authorization')).toBe(false);
    expect(extReq.request.headers.has('X-Actor-Id')).toBe(false);
    extReq.flush({});
    await externalP;

    service.setAccessToken('jwt-abc');
    expect(service.getAccessToken()).toBe('jwt-abc');
    const initPromise = service.initialize();
    httpMock.expectOne('/api/v1/auth/config').flush({
      securityEnabled: true,
      issuerUri: 'https://idp.local',
      clientId: 'pd-portal',
    });
    await Promise.resolve();
    const meReq = httpMock.expectOne('/api/v1/auth/me');
    expect(meReq.request.headers.get('Authorization')).toBe('Bearer jwt-abc');
    meReq.flush({ actorId: 'alice', displayName: 'Alice', roles: ['AUTHOR'] });
    await initPromise;

    expect(service.issuerUri()).toBe('https://idp.local');
    expect(service.clientId()).toBe('pd-portal');
    expect(service.getLocalActorHeader()).toBeNull();

    const route = {} as ActivatedRouteSnapshot;
    const state = {} as RouterStateSnapshot;
    expect(await TestBed.runInInjectionContext(() => authGuard(route, state))).toBe(true);
    expect(await TestBed.runInInjectionContext(() => roleGuard(['AUTHOR'])(route, state))).toBe(true);
    expect(await TestBed.runInInjectionContext(() => roleGuard(['APPROVER'])(route, state))).toBe(false);

    service.setAccessToken(null);
    expect(service.getAccessToken()).toBeNull();

    const failMe = service.refreshPrincipal();
    httpMock.expectOne('/api/v1/auth/me').flush('unauth', { status: 401, statusText: 'Unauthorized' });
    expect(await failMe).toBeNull();
    expect(service.principal()).toBeNull();
    expect(service.isAuthenticated()).toBe(false);
    expect(await TestBed.runInInjectionContext(() => authGuard(route, state))).toBe(false);
  });

  it('sends X-Actor-Id in local mode when configured', async () => {
    service.setLocalActorHeader('  bob  ');
    const p = service.refreshPrincipal();
    const req = httpMock.expectOne('/api/v1/auth/me');
    expect(req.request.headers.get('X-Actor-Id')).toBe('bob');
    req.flush({ actorId: 'bob', displayName: 'Bob', roles: ['APPROVER'] });
    const res = await p;
    expect(res?.actorId).toBe('bob');
    expect(service.actorId()).toBe('bob');
  });
});
