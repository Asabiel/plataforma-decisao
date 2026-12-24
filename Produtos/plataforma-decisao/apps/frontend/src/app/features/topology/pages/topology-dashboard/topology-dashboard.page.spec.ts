import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { TopologyStore } from '../../data/topology.store';
import { TopologyDashboardPageComponent } from './topology-dashboard.page';

describe('TopologyDashboardPageComponent', () => {
  let controller: HttpTestingController;
  let store: TopologyStore;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [TopologyDashboardPageComponent],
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

  it('CT-07: deve renderizar topologia com alertas ONLINE/OFFLINE/DEFASADA e permitir filtrar/limpar', async () => {
    const fixture = TestBed.createComponent(TopologyDashboardPageComponent);
    fixture.detectChanges();

    controller.expectOne('/api/v1/topology').flush({
      evaluatedAt: '2026-11-21T15:10:00Z',
      heartbeatTimeoutSeconds: 30,
      totalEngines: 1,
      totalOnlineInstances: 1,
      totalOfflineInstances: 1,
      totalOutOfSyncInstances: 1,
      totalExecutionsLastMinute: 77,
      engines: [
        {
          engineType: 'NATIVE',
          engineKey: 'elegibilidade-credito',
          engineName: 'Elegibilidade Crédito',
          registered: true,
          latestPublishedVersion: 3,
          onlineCount: 1,
          offlineCount: 1,
          outOfSyncCount: 1,
          totalExecutionsLastMinute: 77,
          instances: [
            {
              instanceId: 'credito-01',
              engineType: 'NATIVE',
              engineKey: 'elegibilidade-credito',
              activeVersion: 3,
              connectivityStatus: 'ONLINE',
              syncStatus: 'SYNCHRONIZED',
              outdated: false,
              hostAddress: '172.18.0.10',
              executionsLastMinute: 77,
              startedAt: '2026-11-21T14:00:00Z',
              lastHeartbeatAt: '2026-11-21T15:09:55Z',
            },
            {
              instanceId: 'credito-02',
              engineType: 'NATIVE',
              engineKey: 'elegibilidade-credito',
              activeVersion: 2,
              connectivityStatus: 'OFFLINE',
              syncStatus: 'OUT_OF_SYNC',
              outdated: true,
              hostAddress: '172.18.0.11',
              executionsLastMinute: 0,
              startedAt: '2026-11-21T14:00:00Z',
              lastHeartbeatAt: '2026-11-21T15:08:00Z',
            },
          ],
        },
      ],
    });
    await Promise.resolve();
    await fixture.whenStable();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('Topologia de Instâncias');
    expect(el.textContent).toContain('há instâncias offline ou com versão defasada');
    expect(el.textContent).toContain('credito-01');
    expect(el.textContent).toContain('credito-02');
    expect(el.textContent).toContain('DEFASADA');

    const typeSelect = el.querySelector('select[aria-label="Filtrar por tipo de motor"]') as HTMLSelectElement;
    typeSelect.value = 'APACHE_KIE_DMN';
    typeSelect.dispatchEvent(new Event('change'));
    controller
      .expectOne(
        (req) =>
          req.url === '/api/v1/topology' && req.params.get('engineType') === 'APACHE_KIE_DMN'
      )
      .flush({
        evaluatedAt: '2026-11-21T15:10:30Z',
        heartbeatTimeoutSeconds: 30,
        totalEngines: 0,
        totalOnlineInstances: 0,
        totalOfflineInstances: 0,
        totalOutOfSyncInstances: 0,
        totalExecutionsLastMinute: 0,
        engines: [],
      });
    await Promise.resolve();

    const input = el.querySelector('input[type="search"]') as HTMLInputElement;
    input.value = 'elegibilidade-credito';
    input.dispatchEvent(new Event('input'));

    const statusSelect = el.querySelector('select[aria-label="Filtrar por conectividade"]') as HTMLSelectElement;
    statusSelect.value = 'ONLINE';
    statusSelect.dispatchEvent(new Event('change'));
    controller
      .expectOne(
        (req) =>
          req.url === '/api/v1/topology' &&
          req.params.get('engineKey') === 'elegibilidade-credito' &&
          req.params.get('status') === 'ONLINE'
      )
      .flush({
        evaluatedAt: '2026-11-21T15:11:00Z',
        heartbeatTimeoutSeconds: 30,
        totalEngines: 0,
        totalOnlineInstances: 0,
        totalOfflineInstances: 0,
        totalOutOfSyncInstances: 0,
        totalExecutionsLastMinute: 0,
        engines: [],
      });
    await Promise.resolve();
    await fixture.whenStable();
    expect(el.textContent).toContain('Nenhuma instância de motor detectada ainda');

    const syncSelect = el.querySelector('select[aria-label="Filtrar por sincronia de versão"]') as HTMLSelectElement;
    syncSelect.value = 'OUT_OF_SYNC';
    syncSelect.dispatchEvent(new Event('change'));
    controller
      .expectOne((req) => req.url === '/api/v1/topology' && req.params.get('syncStatus') === 'OUT_OF_SYNC')
      .flush({
        evaluatedAt: '2026-11-21T15:11:05Z',
        heartbeatTimeoutSeconds: 30,
        totalEngines: 0,
        totalOnlineInstances: 0,
        totalOfflineInstances: 0,
        totalOutOfSyncInstances: 0,
        totalExecutionsLastMinute: 0,
        engines: [],
      });
    await Promise.resolve();

    const form = el.querySelector('form[aria-label="Filtros da topologia"]') as HTMLFormElement;
    const submitEvent = new Event('submit', { bubbles: true, cancelable: true });
    form.dispatchEvent(submitEvent);
    expect(submitEvent.defaultPrevented).toBe(true);
    controller
      .expectOne(
        (req) =>
          req.url === '/api/v1/topology' &&
          req.params.get('engineKey') === 'elegibilidade-credito' &&
          req.params.get('engineType') === 'APACHE_KIE_DMN' &&
          req.params.get('status') === 'ONLINE' &&
          req.params.get('syncStatus') === 'OUT_OF_SYNC'
      )
      .flush({
        evaluatedAt: '2026-11-21T15:11:06Z',
        heartbeatTimeoutSeconds: 30,
        totalEngines: 0,
        totalOnlineInstances: 0,
        totalOfflineInstances: 0,
        totalOutOfSyncInstances: 0,
        totalExecutionsLastMinute: 0,
        engines: [],
      });
    await Promise.resolve();
    await fixture.whenStable();

    const intervalSelect = el.querySelector(
      'select[aria-label="Intervalo de atualização automática"]'
    ) as HTMLSelectElement;
    intervalSelect.value = '10000';
    intervalSelect.dispatchEvent(new Event('change'));
    fixture.detectChanges();
    expect(store.autoRefreshIntervalMs()).toBe(10000);
    store.setAutoRefreshInterval(0);
    fixture.detectChanges();

    const refreshBtn = Array.from(el.querySelectorAll('button')).find((b) =>
      b.textContent?.includes('Atualizar agora')
    ) as HTMLButtonElement;
    refreshBtn.click();
    controller
      .expectOne(
        (req) =>
          req.url === '/api/v1/topology' &&
          req.params.get('engineKey') === 'elegibilidade-credito' &&
          req.params.get('engineType') === 'APACHE_KIE_DMN' &&
          req.params.get('status') === 'ONLINE' &&
          req.params.get('syncStatus') === 'OUT_OF_SYNC'
      )
      .flush({
        evaluatedAt: '2026-11-21T15:11:08Z',
        heartbeatTimeoutSeconds: 30,
        totalEngines: 0,
        totalOnlineInstances: 0,
        totalOfflineInstances: 0,
        totalOutOfSyncInstances: 0,
        totalExecutionsLastMinute: 0,
        engines: [],
      });
    await Promise.resolve();
    await fixture.whenStable();

    const clearBtn = Array.from(el.querySelectorAll('button')).find((b) =>
      b.textContent?.includes('Limpar')
    ) as HTMLButtonElement;
    clearBtn.click();
    expect(store.filterEngineKey()).toBe('');
    expect(store.filterEngineType()).toBe('');
    expect(store.filterStatus()).toBe('');
    expect(store.filterSyncStatus()).toBe('');
    controller.expectOne('/api/v1/topology').flush({
      evaluatedAt: '2026-11-21T15:11:10Z',
      heartbeatTimeoutSeconds: 30,
      totalEngines: 0,
      totalOnlineInstances: 0,
      totalOfflineInstances: 0,
      totalOutOfSyncInstances: 0,
      totalExecutionsLastMinute: 0,
      engines: [],
    });
    await Promise.resolve();
  });
});
