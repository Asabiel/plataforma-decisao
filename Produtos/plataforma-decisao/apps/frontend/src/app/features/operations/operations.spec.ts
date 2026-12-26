import { registerLocaleData } from '@angular/common';
import pt from '@angular/common/locales/pt';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { LOCALE_ID, provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter, Router } from '@angular/router';
import { of } from 'rxjs';
import { vi } from 'vitest';
import { OverviewPage } from './overview';
import { EvidencePage, parseReport } from './evidence';
import { TenantContextService } from '../../core/tenant/tenant-context.service';

const replica = { pod: 'p', node: 'n', ms: 0 };
const phase = { name: 'pausa', samples: 1, errors: 0 };
const target = { module: 'runtime', key: 'credito', replicas: [replica], phases: [phase] };
const report = { context: 'kind', run: 'ensaio', passed: false, targets: [target] };
describe('Evidências', () => {
  it('aceita zero, falha e limite de erros', () => {
    expect(parseReport(JSON.stringify(report))).toEqual(report);
    expect(
      parseReport(
        JSON.stringify({ ...report, targets: [{ ...target, phases: [{ ...phase, errors: 1 }] }] }),
      ).passed,
    ).toBe(false);
  });
  it('recusa relatórios incompletos ou inconsistentes', () => {
    const invalid = [
      {},
      null,
      { run: '' },
      { context: ' ' },
      { passed: 0 },
      { targets: [] },
      { targets: {} },
      ...[
        { module: '' },
        { key: '' },
        { replicas: [] },
        { phases: [] },
        { replicas: {} },
        { phases: {} },
        ...[{ pod: '' }, { node: '' }, { ms: -1 }, { ms: '1' }].map((v) => ({
          replicas: [{ ...replica, ...v }],
        })),
        ...[{ name: '' }, { samples: -1 }, { errors: 2 }, { errors: -1 }, { samples: 0.5 }].map((v) => ({
          phases: [{ ...phase, ...v }],
        })),
      ].map((t) => ({ targets: [{ ...target, ...t }] })),
    ];
    for (const value of invalid) {
      const data = value === null || !Object.keys(value).length ? value : { ...report, ...value };
      expect(() => parseReport(JSON.stringify(data))).toThrow('Formato incompatível');
    }
  });
  it('limita o tamanho e ignora leitura obsoleta', async () => {
    const page = new EvidencePage();
    const open = (size: number, text: () => Promise<string>) =>
      page.read({ target: { files: [{ size, text }] } } as unknown as Event);
    const valid = async () => JSON.stringify(report);
    expect(page.error()).toBe(false);
    await open(2000000, valid);
    expect(page.report()).toEqual(report);
    await open(2000001, valid);
    expect(page.error()).toBe(true);
    expect(page.report()).toBeNull();
    await Promise.all([open(1, async () => '!'), open(1, valid)]);
    expect(page.report()).toEqual(report);
    expect(page.error()).toBe(false);
    await Promise.all([open(1, valid), open(1, async () => '!')]);
    expect(page.report()).toBeNull();
    expect(page.error()).toBe(true);
    await page.read({ target: { files: [] } } as unknown as Event);
    expect(page.error()).toBe(false);
  });
});

describe('Visão geral', () => {
  let http: HttpTestingController;
  const url = '/api/v1/topology';
  beforeEach(() => {
    registerLocaleData(pt, 'pt-BR');
    TestBed.configureTestingModule({
      providers: [
        { provide: LOCALE_ID, useValue: 'pt-BR' },
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        provideZonelessChangeDetection(),
      ],
    });
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());
  function start(params: Record<string, string> = {}) {
    vi.spyOn(TestBed.inject(ActivatedRoute), 'queryParamMap', 'get').mockReturnValue(
      of(convertToParamMap(params)),
    );
    const fixture = TestBed.createComponent(OverviewPage);
    fixture.componentInstance.store.setAutoRefreshInterval(0);
    fixture.detectChanges();
    return fixture;
  }
  it('prioriza problemas únicos, ordena por volume, preserva o último sucesso', async () => {
    const f = start();
    const page = f.componentInstance;
    expect(page.continuity).toBe(false);
    expect(page.peak()).toBe(1);
    const online = { connectivityStatus: 'ONLINE', nodeName: 'A', outdated: false };
    const engine = (engineKey: string, totalExecutionsLastMinute: number, instances: unknown[]) => ({
      engineType: 'NATIVE',
      engineKey,
      totalExecutionsLastMinute,
      instances,
    });
    http.expectOne(url).flush({
      engines: [
        engine('a', 2, [online, online, { ...online, nodeName: null }]),
        engine('b', 1, [
          { ...online, outdated: true, connectivityStatus: 'OFFLINE' },
          { ...online, outdated: true },
        ]),
        engine('c', 30, []),
        engine('d', 3, [{ ...online, connectivityStatus: 'OFFLINE' }]),
      ],
    });
    await f.whenStable();
    expect(page.rows().map((r) => [r.engine.engineKey, r.nodes, r.issues])).toEqual([
      ['b', 1, 2],
      ['d', 0, 1],
      ['c', 0, 0],
      ['a', 1, 0],
    ]);
    expect(page.peak()).toBe(30);
    expect(page.issues()).toBe(3);
    page.refresh();
    http.expectOne(url).flush({}, { status: 503, statusText: 'offline' });
    await f.whenStable();
    expect(f.nativeElement.textContent).toContain('Dados desatualizados');
    expect(page.issues()).toBe(3);
  });
  it('filtra canal, ordena percentis e não atualiza rodada encerrada', async () => {
    const rodada = '20261225-231703';
    const f = start({ rodada, canal: 'Kafka' });
    const data = { engines: [] };
    http.expectOne(url).flush(data);
    const motor = {
      engineType: 'NATIVE',
      async: true,
      sent: 4,
      received: 3,
      pending: 1,
      errors: 0,
      invalid: 0,
      missing: 0,
      duplicates: 2,
    };
    const motors = [
      { ...motor, engineKey: 'a', p95Ms: null },
      { ...motor, engineKey: 'b', p95Ms: 5 },
      { ...motor, engineKey: 'c', async: false, p95Ms: 8 },
    ];
    http.expectOne('/demo/' + rodada).flush({ runId: rodada, motors, closed: false });
    await f.whenStable();
    const el: HTMLElement = f.nativeElement;
    expect(Array.from(el.querySelectorAll('.latency a'), (a) => a.textContent?.trim()[0])).toEqual([
      'b',
      'a',
    ]);
    expect(Array.from(el.querySelectorAll('.totals b'), (b) => b.textContent)).toEqual([
      '8',
      '6',
      '2',
      '0',
      '4',
    ]);
    const nav = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    el.querySelector<HTMLButtonElement>('.channels button')!.click();
    expect(nav).toHaveBeenCalledWith([], {
      queryParamsHandling: 'merge',
      replaceUrl: true,
      queryParams: { canal: null },
    });
    f.componentInstance.refresh();
    f.detectChanges();
    http.expectOne(url).flush(data);
    http.expectOne('/demo/' + rodada).flush({ runId: rodada, motors, closed: true });
    await f.whenStable();
    f.componentInstance.refresh();
    f.detectChanges();
    http.expectOne(url).flush(data);
    await f.whenStable();
    expect(el.textContent).toContain('Encerrada');
  });
  for (const [tenant, rodada] of [
    ['default', '20261225-23170'],
    ['default', 'x20261225-231703'],
    ['outro', '20261225-231703'],
  ]) {
    it('isola a coleta ' + tenant + ' ' + rodada, async () => {
      TestBed.inject(TenantContextService).activeTenantId.set(tenant);
      const f = start({ rodada });
      http.expectOne(url).flush({ engines: [] });
      await f.whenStable();
      expect(f.nativeElement.querySelector('.run')).toBeNull();
    });
  }
});
