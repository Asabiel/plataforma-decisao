import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { TopologyStore } from '../../../topology/data/topology.store';
import { KieTopologyPageComponent } from './kie-topology.page';

describe('KieTopologyPageComponent', () => {
  let controller: HttpTestingController;
  let store: TopologyStore;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [KieTopologyPageComponent],
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
      ],
    }).compileComponents();

    controller = TestBed.inject(HttpTestingController);
    store = TestBed.inject(TopologyStore);
    store.setAutoRefreshInterval(0);
    store.clearFilters();
  });

  afterEach(() => {
    controller.verify();
  });

  it('CT-07: deve consultar exclusivamente APACHE_KIE_DMN e permitir filtrar, atualizar e limpar', async () => {
    store.setFilterEngineKey('filtro-antigo');
    store.setFilterEngineType('NATIVE');
    store.setFilterStatus('OFFLINE');
    store.setFilterSyncStatus('OUT_OF_SYNC');

    const fixture = TestBed.createComponent(KieTopologyPageComponent);
    fixture.detectChanges();

    expect(store.filterEngineKey()).toBe('');
    expect(store.filterEngineType()).toBe('APACHE_KIE_DMN');
    expect(store.filterStatus()).toBe('');
    expect(store.filterSyncStatus()).toBe('');

    controller
      .expectOne(
        (req) =>
          req.url === '/api/v1/topology' &&
          req.params.get('engineType') === 'APACHE_KIE_DMN' &&
          !req.params.has('engineKey') &&
          !req.params.has('status') &&
          !req.params.has('syncStatus')
      )
      .flush({
        evaluatedAt: '2026-12-21T15:10:00Z',
        heartbeatTimeoutSeconds: 30,
        totalEngines: 1,
        totalOnlineInstances: 1,
        totalOfflineInstances: 0,
        totalOutOfSyncInstances: 1,
        totalExecutionsLastMinute: 33,
        engines: [
          {
            engineType: 'APACHE_KIE_DMN',
            engineKey: 'credito-scorecard-dmn',
            engineName: 'Crédito Scorecard',
            registered: true,
            latestPublishedVersion: 2,
            onlineCount: 1,
            offlineCount: 0,
            outOfSyncCount: 1,
            totalExecutionsLastMinute: 33,
            instances: [
              {
                instanceId: 'kie-credito-1',
                engineType: 'APACHE_KIE_DMN',
                engineKey: 'credito-scorecard-dmn',
                activeVersion: 1,
                connectivityStatus: 'ONLINE',
                syncStatus: 'OUT_OF_SYNC',
                outdated: true,
                hostAddress: 'pd-kie-credito-1',
                executionsLastMinute: 33,
                startedAt: '2026-12-21T14:00:00Z',
                lastHeartbeatAt: '2026-12-21T15:09:55Z',
              },
            ],
          },
        ],
      });
    await Promise.resolve();
    await fixture.whenStable();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('Topologia DMN (Apache KIE)');
    expect(el.textContent).toContain('KIE DMN');
    expect(el.textContent).toContain('kie-credito-1');
    expect(el.textContent).toContain('DEFASADA');

    const emptyPayload = {
      evaluatedAt: '2026-12-21T15:11:00Z',
      heartbeatTimeoutSeconds: 30,
      totalEngines: 0,
      totalOnlineInstances: 0,
      totalOfflineInstances: 0,
      totalOutOfSyncInstances: 0,
      totalExecutionsLastMinute: 0,
      engines: [],
    };

    const searchInput = el.querySelector('input[type="search"]') as HTMLInputElement;
    searchInput.value = 'credito-scorecard-dmn';
    searchInput.dispatchEvent(new Event('input'));
    expect(store.filterEngineKey()).toBe('credito-scorecard-dmn');

    const form = el.querySelector('form[aria-label="Filtros da topologia DMN"]') as HTMLFormElement;
    const submitEvent = new Event('submit', { bubbles: true, cancelable: true });
    form.dispatchEvent(submitEvent);
    expect(submitEvent.defaultPrevented).toBe(true);
    controller
      .expectOne(
        (req) =>
          req.url === '/api/v1/topology' &&
          req.params.get('engineType') === 'APACHE_KIE_DMN' &&
          req.params.get('engineKey') === 'credito-scorecard-dmn'
      )
      .flush(emptyPayload);
    await Promise.resolve();
    await fixture.whenStable();
    expect(el.textContent).toContain('Nenhuma instância DMN detectada ainda');

    const statusSelect = el.querySelector(
      'select[aria-label="Filtrar instâncias DMN por conectividade"]'
    ) as HTMLSelectElement;
    statusSelect.value = 'OFFLINE';
    statusSelect.dispatchEvent(new Event('change'));
    expect(store.filterStatus()).toBe('OFFLINE');
    controller
      .expectOne(
        (req) =>
          req.url === '/api/v1/topology' &&
          req.params.get('engineType') === 'APACHE_KIE_DMN' &&
          req.params.get('engineKey') === 'credito-scorecard-dmn' &&
          req.params.get('status') === 'OFFLINE'
      )
      .flush(emptyPayload);
    await Promise.resolve();
    await fixture.whenStable();

    const syncSelect = el.querySelector(
      'select[aria-label="Filtrar instâncias DMN por sincronia de versão"]'
    ) as HTMLSelectElement;
    syncSelect.value = 'OUT_OF_SYNC';
    syncSelect.dispatchEvent(new Event('change'));
    expect(store.filterSyncStatus()).toBe('OUT_OF_SYNC');
    controller
      .expectOne(
        (req) =>
          req.url === '/api/v1/topology' &&
          req.params.get('engineType') === 'APACHE_KIE_DMN' &&
          req.params.get('engineKey') === 'credito-scorecard-dmn' &&
          req.params.get('status') === 'OFFLINE' &&
          req.params.get('syncStatus') === 'OUT_OF_SYNC'
      )
      .flush(emptyPayload);
    await Promise.resolve();
    await fixture.whenStable();

    const intervalSelect = el.querySelector(
      'select[aria-label="Intervalo de atualização automática"]'
    ) as HTMLSelectElement;
    intervalSelect.value = '5000';
    intervalSelect.dispatchEvent(new Event('change'));
    fixture.detectChanges();
    expect(store.autoRefreshIntervalMs()).toBe(5000);
    store.setAutoRefreshInterval(0);
    fixture.detectChanges();
    expect(store.autoRefreshIntervalMs()).toBe(0);

    const refreshBtn = Array.from(el.querySelectorAll('button')).find((b) =>
      b.textContent?.includes('Atualizar agora')
    ) as HTMLButtonElement;
    refreshBtn.click();
    controller
      .expectOne(
        (req) =>
          req.url === '/api/v1/topology' &&
          req.params.get('engineType') === 'APACHE_KIE_DMN' &&
          req.params.get('engineKey') === 'credito-scorecard-dmn' &&
          req.params.get('status') === 'OFFLINE' &&
          req.params.get('syncStatus') === 'OUT_OF_SYNC'
      )
      .flush(emptyPayload);
    await Promise.resolve();
    await fixture.whenStable();

    const clearBtn = Array.from(el.querySelectorAll('button')).find((b) =>
      b.textContent?.includes('Limpar')
    ) as HTMLButtonElement;
    clearBtn.click();
    expect(store.filterEngineKey()).toBe('');
    expect(store.filterEngineType()).toBe('APACHE_KIE_DMN');
    expect(store.filterStatus()).toBe('');
    expect(store.filterSyncStatus()).toBe('');
    controller
      .expectOne(
        (req) =>
          req.url === '/api/v1/topology' &&
          req.params.get('engineType') === 'APACHE_KIE_DMN' &&
          !req.params.has('engineKey') &&
          !req.params.has('status') &&
          !req.params.has('syncStatus')
      )
      .flush(emptyPayload);
    await Promise.resolve();
  });
});
