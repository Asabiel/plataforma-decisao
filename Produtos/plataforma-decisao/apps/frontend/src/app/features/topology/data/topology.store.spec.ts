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

  it('distingue leitura ausente, falha e nenhuma instância', async () => {
    expect(store.autoRefreshIntervalMs()).toBe(10000);
    expect(store.engines()).toEqual([]);
    expect(store.loadingEngineInstances()).toBe(false);
    expect(store.engineInstancesError()).toBeNull();
    expect(store.engineTopology()).toBeNull();
    expect(store.error()).toBeNull();
    expect(store.lastUpdatedAt()).toBeNull();
    const request = store.loadTopology();
    expect(store.isEmpty()).toBe(false);
    controller.expectOne('/api/v1/topology').flush({}, { status: 500, statusText: 'Erro' });
    await request;
    expect(store.isEmpty()).toBe(false);
    for (const offline of [0, 1]) {
      const req = store.loadTopology();
      expect(store.error()).toBeNull();
      controller
        .expectOne('/api/v1/topology')
        .flush({
          totalOfflineInstances: offline,
          totalOnlineInstances: 0,
          totalOutOfSyncInstances: 0,
          engines: [],
        });
      await req;
      expect(store.hasOutdatedOrOfflineAlerts()).toBe(offline === 1);
      expect(store.isEmpty()).toBe(offline === 0);
      expect(store.totalDetectedInstances()).toBe(offline);
    }
    for (const load of [() => store.loadEngineInstances('a'), () => store.loadKieEngineInstances('a')]) {
      const req = load();
      expect(store.loadingEngineInstances()).toBe(true);
      expect(store.engineInstancesError()).toBeNull();
      controller.expectOne((r) => r.url.endsWith('/a/instances')).flush({ engineKey: 'a' });
      await req;
      expect(store.engineTopology()?.engineKey).toBe('a');
      expect(store.loadingEngineInstances()).toBe(false);
      const fail = load();
      controller
        .expectOne((r) => r.url.endsWith('/a/instances'))
        .flush({}, { status: 500, statusText: 'Erro' });
      await fail;
      expect(store.engineTopology()).toBeNull();
      expect(store.engineInstancesError()).toBeTruthy();
    }
  });

  afterEach(() => {
    controller.verify();
  });

  it('mantém a resposta mais recente se uma consulta anterior terminar depois', async () => {
    const previous = store.loadTopology();
    const stale = controller.expectOne('/api/v1/topology');
    const next = store.loadTopology('NATIVE');
    controller.expectOne('/api/v1/topology?engineType=NATIVE').flush({ evaluatedAt: 'novo', engines: [] });
    await next;
    stale.flush({ evaluatedAt: 'antigo', engines: [] });
    await previous;
    expect(store.lastUpdatedAt()).toBe('novo');
    expect(store.loading()).toBe(false);
  });

  it('deve carregar topologia com engineType, calcular alertas/vazio e limpar filtros', async () => {
    expect(store.totalDetectedInstances()).toBe(0);
    expect(store.hasOutdatedOrOfflineAlerts()).toBe(false);
    expect(store.isEmpty()).toBe(true);

    store.setFilterEngineKey('credito-scorecard-dmn');
    store.setFilterEngineType('APACHE_KIE_DMN');
    store.setFilterStatus('ONLINE');
    store.setFilterSyncStatus('OUT_OF_SYNC');
    store.setAutoRefreshInterval(5000);

    const loadPromise = store.loadTopology();
    expect(store.loading()).toBe(true);

    const req = controller.expectOne(
      (r) =>
        r.url === '/api/v1/topology' &&
        r.params.get('engineKey') === 'credito-scorecard-dmn' &&
        r.params.get('engineType') === 'APACHE_KIE_DMN' &&
        r.params.get('status') === 'ONLINE' &&
        r.params.get('syncStatus') === 'OUT_OF_SYNC',
    );
    req.flush({
      evaluatedAt: '2026-11-21T15:10:00Z',
      heartbeatTimeoutSeconds: 30,
      totalEngines: 1,
      totalOnlineInstances: 1,
      totalOfflineInstances: 0,
      totalOutOfSyncInstances: 1,
      totalExecutionsLastMinute: 55,
      engines: [
        {
          engineType: 'APACHE_KIE_DMN',
          engineKey: 'credito-scorecard-dmn',
          engineName: 'Crédito Scorecard',
          registered: true,
          latestPublishedVersion: 3,
          onlineCount: 1,
          offlineCount: 0,
          outOfSyncCount: 1,
          totalExecutionsLastMinute: 55,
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
    expect(store.filterEngineType()).toBe('');
    expect(store.filterStatus()).toBe('');
    expect(store.filterSyncStatus()).toBe('');
  });

  it('deve normalizar erro ProblemDetail na carga de topologia, nativo e KIE DMN', async () => {
    const topoPromise = store.loadTopology();
    controller
      .expectOne('/api/v1/topology')
      .flush(
        { code: 'VALIDATION_ERROR', detail: 'Filtro inválido.', status: 400 },
        { status: 400, statusText: 'Bad Request' },
      );
    await topoPromise;

    expect(store.error()?.code).toBe('VALIDATION_ERROR');
    expect(store.loading()).toBe(false);

    const instPromise = store.loadEngineInstances('motor-x');
    controller
      .expectOne('/api/v1/engines/motor-x/instances')
      .flush(
        { code: 'ENGINE_NOT_FOUND', detail: 'Motor não encontrado.', status: 404 },
        { status: 404, statusText: 'Not Found' },
      );
    await instPromise;

    expect(store.engineTopology()).toBeNull();
    expect(store.engineInstancesError()?.code).toBe('ENGINE_NOT_FOUND');

    const kiePromise = store.loadKieEngineInstances('credito-dmn');
    controller.expectOne('/api/v1/kie-engines/credito-dmn/instances').flush({
      engineType: 'APACHE_KIE_DMN',
      engineKey: 'credito-dmn',
      engineName: 'Crédito DMN',
      registered: true,
      latestPublishedVersion: 2,
      onlineCount: 1,
      offlineCount: 0,
      outOfSyncCount: 0,
      totalExecutionsLastMinute: 0,
      instances: [],
    });
    await kiePromise;

    expect(store.engineTopology()?.engineType).toBe('APACHE_KIE_DMN');
    expect(store.engineInstancesError()).toBeNull();
    expect(store.loadingEngineInstances()).toBe(false);

    const kieErrPromise = store.loadKieEngineInstances('ausente-dmn');
    controller
      .expectOne('/api/v1/kie-engines/ausente-dmn/instances')
      .flush(
        { code: 'KIE_ENGINE_NOT_FOUND', detail: 'Ausente.', status: 404 },
        { status: 404, statusText: 'Not Found' },
      );
    await kieErrPromise;
    expect(store.engineTopology()).toBeNull();
    expect(store.engineInstancesError()?.code).toBe('KIE_ENGINE_NOT_FOUND');
  });
});
