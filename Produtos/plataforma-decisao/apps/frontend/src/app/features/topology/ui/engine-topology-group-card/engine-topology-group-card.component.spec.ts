import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { EngineTopologyGroupCardComponent } from './engine-topology-group-card.component';

describe('EngineTopologyGroupCardComponent', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [EngineTopologyGroupCardComponent],
      providers: [provideZonelessChangeDetection(), provideRouter([])],
    }).compileComponents();
  });

  it('deve renderizar motor não cadastrado, badge Nativo, defasagem e lista de instâncias', () => {
    const fixture = TestBed.createComponent(EngineTopologyGroupCardComponent);
    fixture.componentRef.setInput('group', {
      engineType: 'NATIVE',
      engineKey: 'motor-nao-cadastrado',
      engineName: 'motor-nao-cadastrado',
      registered: false,
      latestPublishedVersion: null,
      onlineCount: 0,
      offlineCount: 1,
      outOfSyncCount: 1,
      totalExecutionsLastMinute: 0,
      instances: [
        {
          instanceId: 'orfao-01',
          engineType: 'NATIVE',
          engineKey: 'motor-nao-cadastrado',
          activeVersion: null,
          connectivityStatus: 'OFFLINE',
          syncStatus: 'NO_PUBLISHED_VERSION',
          outdated: true,
          hostAddress: null,
          executionsLastMinute: 0,
          startedAt: '2026-11-21T14:00:00Z',
          lastHeartbeatAt: '2026-11-21T15:00:00Z',
        },
      ],
    });
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('Nativo');
    expect(el.textContent).toContain('Não cadastrado');
    expect(el.textContent).toContain('Nenhuma');
    expect(el.textContent).toContain('orfao-01');
    expect(el.textContent).toContain('OFFLINE');
    expect(el.textContent).toContain('DEFASADA');
    expect(el.textContent).toContain('Sem snapshot');
    expect(el.querySelector('a')).toBeNull();
  });

  it('deve exibir link de detalhes nativo e estado vazio', () => {
    const fixture = TestBed.createComponent(EngineTopologyGroupCardComponent);
    fixture.componentRef.setInput('group', {
      engineType: 'NATIVE',
      engineKey: 'elegibilidade-credito',
      engineName: 'Elegibilidade Crédito',
      registered: true,
      latestPublishedVersion: 3,
      onlineCount: 0,
      offlineCount: 0,
      outOfSyncCount: 0,
      totalExecutionsLastMinute: 0,
      instances: [],
    });
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('Nativo');
    expect(el.textContent).toContain('v3');
    expect(el.textContent).toContain('Nenhuma instância em execução detectada');
    expect(el.querySelector('a[href="/engines/elegibilidade-credito"]')).not.toBeNull();
  });

  it('deve exibir badge KIE DMN e link para /kie-engines/:engineKey', () => {
    const fixture = TestBed.createComponent(EngineTopologyGroupCardComponent);
    fixture.componentRef.setInput('group', {
      engineType: 'APACHE_KIE_DMN',
      engineKey: 'credito-scorecard-dmn',
      engineName: 'Crédito Scorecard',
      registered: true,
      latestPublishedVersion: 2,
      onlineCount: 1,
      offlineCount: 0,
      outOfSyncCount: 0,
      totalExecutionsLastMinute: 42,
      instances: [
        {
          instanceId: 'kie-credito-1',
          engineType: 'APACHE_KIE_DMN',
          engineKey: 'credito-scorecard-dmn',
          activeVersion: 2,
          connectivityStatus: 'ONLINE',
          syncStatus: 'SYNCHRONIZED',
          outdated: false,
          hostAddress: 'pd-kie-credito-1',
          nodeName: 'ip-10-0-1-12',
          executionsLastMinute: 42,
          startedAt: '2026-12-21T14:00:00Z',
          lastHeartbeatAt: '2026-12-21T15:00:00Z',
        },
      ],
    });
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('KIE DMN');
    expect(el.textContent).toContain('kie-credito-1');
    expect(el.textContent).toContain('Últ. 1 min:');
    expect(el.textContent).toContain('42');
    expect(el.textContent).toContain('ip-10-0-1-12');
    expect(el.querySelector('a[href="/kie-engines/credito-scorecard-dmn"]')).not.toBeNull();
  });
});
