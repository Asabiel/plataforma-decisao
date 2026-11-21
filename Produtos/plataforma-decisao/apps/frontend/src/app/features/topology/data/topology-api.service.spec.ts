import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { TopologyApiService } from './topology-api.service';

describe('TopologyApiService', () => {
  let service: TopologyApiService;
  let controller: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(TopologyApiService);
    controller = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    controller.verify();
  });

  it('deve consultar topologia sem filtros e com filtros combinados', () => {
    service.getTopology().subscribe();
    const unfiltered = controller.expectOne('/api/v1/topology');
    expect(unfiltered.request.method).toBe('GET');
    expect(unfiltered.request.params.keys()).toEqual([]);
    unfiltered.flush({
      evaluatedAt: '2026-11-21T15:00:00Z',
      heartbeatTimeoutSeconds: 30,
      totalEngines: 0,
      totalOnlineInstances: 0,
      totalOfflineInstances: 0,
      totalOutOfSyncInstances: 0,
      engines: [],
    });

    service
      .getTopology({
        engineKey: ' elegibilidade-credito ',
        status: 'ONLINE',
        syncStatus: 'OUT_OF_SYNC',
      })
      .subscribe();
    const filtered = controller.expectOne(
      (req) =>
        req.url === '/api/v1/topology' &&
        req.params.get('engineKey') === 'elegibilidade-credito' &&
        req.params.get('status') === 'ONLINE' &&
        req.params.get('syncStatus') === 'OUT_OF_SYNC'
    );
    filtered.flush({
      evaluatedAt: '2026-11-21T15:00:00Z',
      heartbeatTimeoutSeconds: 30,
      totalEngines: 0,
      totalOnlineInstances: 0,
      totalOfflineInstances: 0,
      totalOutOfSyncInstances: 0,
      engines: [],
    });
  });

  it('deve consultar instâncias de um motor específico com encodeURIComponent', () => {
    service.getEngineInstances('elegibilidade credito').subscribe();
    const req = controller.expectOne('/api/v1/engines/elegibilidade%20credito/instances');
    expect(req.request.method).toBe('GET');
    req.flush({
      engineKey: 'elegibilidade credito',
      engineName: 'Crédito',
      registered: true,
      latestPublishedVersion: 1,
      onlineCount: 0,
      offlineCount: 0,
      outOfSyncCount: 0,
      instances: [],
    });
  });
});
