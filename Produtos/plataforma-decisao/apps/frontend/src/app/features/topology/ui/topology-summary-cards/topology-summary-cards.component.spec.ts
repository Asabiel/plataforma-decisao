import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { TopologySummaryCardsComponent } from './topology-summary-cards.component';

describe('TopologySummaryCardsComponent', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [TopologySummaryCardsComponent],
      providers: [provideZonelessChangeDetection()],
    }).compileComponents();
  });

  it('deve exibir zeros por padrão e totais quando topology for informada', () => {
    const fixture = TestBed.createComponent(TopologySummaryCardsComponent);
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('0');

    fixture.componentRef.setInput('topology', {
      evaluatedAt: '2026-11-21T15:10:00Z',
      heartbeatTimeoutSeconds: 30,
      totalEngines: 2,
      totalOnlineInstances: 3,
      totalOfflineInstances: 1,
      totalOutOfSyncInstances: 1,
      totalExecutionsLastMinute: 1234,
      engines: [],
    });
    fixture.detectChanges();

    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('2');
    expect(text).toContain('3');
    expect(text).toContain('1');
    expect(text).toContain('Execuções (últ. 1 min)');
    expect(text).toContain('1,234');
  });
});
