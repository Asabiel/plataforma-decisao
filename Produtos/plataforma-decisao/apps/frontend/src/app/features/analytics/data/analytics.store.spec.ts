import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AnalyticsApiService } from './analytics-api.service';
import { AnalyticsStore } from './analytics.store';

describe('AnalyticsStore', () => {
  const apiMock = {
    getSummary: vi.fn(),
    getRuleHitRates: vi.fn(),
    getDeadRules: vi.fn(),
    getDriftAlerts: vi.fn(),
    acknowledgeAlert: vi.fn(),
  };

  beforeEach(() => {
    vi.resetAllMocks();
    TestBed.configureTestingModule({
      providers: [AnalyticsStore, { provide: AnalyticsApiService, useValue: apiMock }],
    });
  });

  it('loads summary, hit rates, dead rules and drift alerts', async () => {
    apiMock.getSummary.mockReturnValue(of({ totalEvaluations: 10, shadowEvaluations: 2, outputDistribution: { APROVADO: 8 } }));
    apiMock.getRuleHitRates.mockReturnValue(of([{ ruleId: 'r1', hitCount: 8, hitRatePercent: 80, dead: false }]));
    apiMock.getDeadRules.mockReturnValue(of([{ ruleId: 'r2', ruleName: 'Morta', enabled: true, windowDays: 30, lastMatchedAt: null }]));
    apiMock.getDriftAlerts.mockReturnValue(of({ items: [{ id: 'a1', status: 'OPEN' }], page: 0, size: 50, totalElements: 1, totalPages: 1 }));

    const store = TestBed.inject(AnalyticsStore);
    await store.loadAll('NATIVE', 'motor-a', '7d');

    expect(store.window()).toBe('7d');
    expect(store.summary()?.totalEvaluations).toBe(10);
    expect(store.hitRates()).toHaveLength(1);
    expect(store.deadRules()).toHaveLength(1);
    expect(store.openAlertsCount()).toBe(1);
    expect(store.loading()).toBe(false);
    expect(store.error()).toBeNull();
  });

  it('handles null arrays and HTTP errors gracefully', async () => {
    apiMock.getSummary.mockReturnValue(of({ totalEvaluations: 0 }));
    apiMock.getRuleHitRates.mockReturnValue(of(null));
    apiMock.getDeadRules.mockReturnValue(of(null));
    apiMock.getDriftAlerts.mockReturnValue(of({ items: null }));

    const store = TestBed.inject(AnalyticsStore);
    await store.loadAll('APACHE_KIE_DMN', 'dmn-a');

    expect(store.hitRates()).toEqual([]);
    expect(store.deadRules()).toEqual([]);
    expect(store.driftAlerts()).toEqual([]);
    expect(store.openAlertsCount()).toBe(0);

    apiMock.getSummary.mockReturnValue(throwError(() => ({ status: 500, error: { detail: 'Erro' } })));
    await store.loadAll('NATIVE', 'motor-a');
    expect(store.error()).not.toBeNull();
    expect(store.loading()).toBe(false);
  });

  it('acknowledges open alert and handles failure', async () => {
    apiMock.getSummary.mockReturnValue(of({ totalEvaluations: 10 }));
    apiMock.getRuleHitRates.mockReturnValue(of([]));
    apiMock.getDeadRules.mockReturnValue(of([]));
    apiMock.getDriftAlerts.mockReturnValue(of({
      items: [{ id: 'a1', status: 'OPEN' }, { id: 'a2', status: 'ACKNOWLEDGED' }],
    }));
    apiMock.acknowledgeAlert.mockReturnValue(of({ id: 'a1', status: 'ACKNOWLEDGED', acknowledgedBy: 'ana' }));

    const store = TestBed.inject(AnalyticsStore);
    await store.loadAll('NATIVE', 'motor-a');
    expect(store.openAlertsCount()).toBe(1);

    const ok = await store.acknowledge('NATIVE', 'motor-a', 'a1', 'ok');
    expect(ok).toBe(true);
    expect(store.openAlertsCount()).toBe(0);
    expect(store.acknowledging()).toBeNull();

    apiMock.acknowledgeAlert.mockReturnValue(throwError(() => ({ status: 409, error: { detail: 'Conflito' } })));
    const failed = await store.acknowledge('NATIVE', 'motor-a', 'a1');
    expect(failed).toBe(false);
    expect(store.error()).not.toBeNull();
    expect(store.acknowledging()).toBeNull();
  });
});
