import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { TopologyStore } from './topology.store';

describe('TopologyStore', () => {
  let store: TopologyStore;
  let controller: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting()],
    });
    store = TestBed.inject(TopologyStore);
    controller = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    controller.verify();
  });

  it('deve carregar topologia, calcular alertas/vazio e limpar filtros', async () => {
    expect(store.totalDetectedInstances()).toBe(0);
    expect(store.hasOutdatedOrOfflineAlerts()).toBe(false);
    expect(store.isEmpty()).toBe(true);

    store.setFilterEngineKey('elegibilidade-credito');
    store.setFilterStatus('ONLINE');
    store.setFilterSyncStatus('OUT_OF_SYNC');
    store.setAutoRefreshInterval(5000);

    const loadPromise = store.loadTopology();
    expect(store.loading()).toBe(true);

    const req = controller.expectOne(
      (r) =>
        r.url === '/api/v1/topology' &&
        r.params.get('engineKey') === 'elegibilidade-credito' &&
        r.params.get('status') === 'ONLINE' &&
        r.params.get('syncStatus') === 'OUT_OF_SYNC'
    );
    req.flush({
      evaluatedAt: '2026-11-21T15:10:00Z',
      heartbeatTimeoutSeconds: 30,
      totalEngines: 1,
      totalOnlineInstances: 1,
      totalOfflineInstances: 0,
      totalOutOfSyncInstances: 1,
      engines: [
        {
          engineKey: 'elegibilidade-credito',
          engineName: 'Elegibilidade Crédito',
          registered: true,
          latestPublishedVersion: 3,
          onlineCount: 1,
          offlineCount: 0,
          outOfSyncCount: 1,
          instances: [],
        },
      ],
    });
    await loadPromise;

    expect(store.loading()).toBe(false);
    expect(store.totalDetectedInstances()).toBe(1);
    expect(store.hasOutdatedOrOfflineAlerts()).toBe(true);
    expect(store.isEmpty()).toBe(false);
    expect(store.lastUpdatedAt()).toBe('2026-11-21T15:10:00Z');
    expect(store.autoRefreshIntervalMs()).toBe(5000);

    store.clearFilters();
    expect(store.filterEngineKey()).toBe('');
    expect(store.filterStatus()).toBe('');
    expect(store.filterSyncStatus()).toBe('');
  });

  it('deve normalizar erro ProblemDetail na carga da topologia e nas instâncias do motor', async () => {
    const topoPromise = store.loadTopology();
    controller
      .expectOne('/api/v1/topology')
      .flush(
        { code: 'VALIDATION_ERROR', detail: 'Filtro inválido.', status: 400 },
        { status: 400, statusText: 'Bad Request' }
      );
    await topoPromise;

    expect(store.error()?.code).toBe('VALIDATION_ERROR');
    expect(store.loading()).toBe(false);

    const instPromise = store.loadEngineInstances('motor-x');
    controller
      .expectOne('/api/v1/engines/motor-x/instances')
      .flush(
        { code: 'ENGINE_NOT_FOUND', detail: 'Motor não encontrado.', status: 404 },
        { status: 404, statusText: 'Not Found' }
      );
    await instPromise;

    expect(store.engineTopology()).toBeNull();
    expect(store.engineInstancesError()?.code).toBe('ENGINE_NOT_FOUND');
    expect(store.loadingEngineInstances()).toBe(false);
  });
});
