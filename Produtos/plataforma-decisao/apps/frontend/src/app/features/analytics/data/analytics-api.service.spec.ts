import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { AnalyticsApiService } from './analytics-api.service';

describe('AnalyticsApiService', () => {
  let service: AnalyticsApiService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [AnalyticsApiService, provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(AnalyticsApiService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('calls native and kie analytics endpoints with expected params', () => {
    service.getSummary('NATIVE', 'motor-a', '7d').subscribe();
    const r1 = http.expectOne('/api/v1/engines/motor-a/analytics/summary?window=7d');
    expect(r1.request.method).toBe('GET');
    r1.flush({});

    service.getRuleHitRates('APACHE_KIE_DMN', 'dmn-a', '24h').subscribe();
    const r2 = http.expectOne('/api/v1/kie-engines/dmn-a/analytics/rule-hit-rate?window=24h');
    expect(r2.request.method).toBe('GET');
    r2.flush([]);

    service.getDeadRules('NATIVE', 'motor-a').subscribe();
    const r3 = http.expectOne('/api/v1/engines/motor-a/analytics/dead-rules?days=30');
    expect(r3.request.method).toBe('GET');
    r3.flush([]);

    service.getDriftAlerts('NATIVE', 'motor-a', 'OPEN').subscribe();
    const r4 = http.expectOne('/api/v1/engines/motor-a/analytics/drift-alerts?page=0&size=50&status=OPEN');
    expect(r4.request.method).toBe('GET');
    r4.flush({ items: [] });

    service.getDriftAlerts('APACHE_KIE_DMN', 'dmn-a').subscribe();
    const r5 = http.expectOne('/api/v1/kie-engines/dmn-a/analytics/drift-alerts?page=0&size=50');
    expect(r5.request.method).toBe('GET');
    r5.flush({ items: [] });

    service.acknowledgeAlert('NATIVE', 'motor-a', 'a 1', 'ok').subscribe();
    const r6 = http.expectOne('/api/v1/engines/motor-a/analytics/drift-alerts/a%201/acknowledge');
    expect(r6.request.method).toBe('POST');
    expect(r6.request.body).toEqual({ note: 'ok' });
    r6.flush({});

    service.acknowledgeAlert('NATIVE', 'motor-a', 'a2').subscribe();
    const r7 = http.expectOne('/api/v1/engines/motor-a/analytics/drift-alerts/a2/acknowledge');
    expect(r7.request.body).toEqual({ note: '' });
    r7.flush({});
  });
});
