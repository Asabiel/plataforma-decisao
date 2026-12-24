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

  it('deve consultar topologia sem filtros e com filtros combinados incluindo engineType', () => {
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
      totalExecutionsLastMinute: 0,
      engines: [],
    });

    service
      .getTopology({
        engineKey: ' credito-scorecard-dmn ',
        engineType: 'APACHE_KIE_DMN',
        status: 'ONLINE',
        syncStatus: 'OUT_OF_SYNC',
      })
      .subscribe();
    const filtered = controller.expectOne(
      (req) =>
        req.url === '/api/v1/topology' &&
        req.params.get('engineKey') === 'credito-scorecard-dmn' &&
        req.params.get('engineType') === 'APACHE_KIE_DMN' &&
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
      totalExecutionsLastMinute: 0,
      engines: [],
    });
  });

  it('deve consultar instâncias nativas e KIE DMN com encodeURIComponent', () => {
    service.getEngineInstances('elegibilidade credito').subscribe();
    const nativeReq = controller.expectOne('/api/v1/engines/elegibilidade%20credito/instances');
    expect(nativeReq.request.method).toBe('GET');
    nativeReq.flush({
      engineType: 'NATIVE',
      engineKey: 'elegibilidade credito',
      engineName: 'Crédito',
      registered: true,
      latestPublishedVersion: 1,
      onlineCount: 0,
      offlineCount: 0,
      outOfSyncCount: 0,
      totalExecutionsLastMinute: 0,
      instances: [],
    });

    service.getKieEngineInstances('credito scorecard').subscribe();
    const kieReq = controller.expectOne('/api/v1/kie-engines/credito%20scorecard/instances');
    expect(kieReq.request.method).toBe('GET');
    kieReq.flush({
      engineType: 'APACHE_KIE_DMN',
      engineKey: 'credito scorecard',
      engineName: 'Scorecard',
      registered: true,
      latestPublishedVersion: 2,
      onlineCount: 0,
      offlineCount: 0,
      outOfSyncCount: 0,
      totalExecutionsLastMinute: 0,
      instances: [],
    });
  });
});
