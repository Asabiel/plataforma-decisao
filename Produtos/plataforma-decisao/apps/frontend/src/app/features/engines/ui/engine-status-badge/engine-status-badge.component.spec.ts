import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { EngineStatusBadgeComponent } from './engine-status-badge.component';

describe('EngineStatusBadgeComponent', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [EngineStatusBadgeComponent],
      providers: [provideZonelessChangeDetection()],
    }).compileComponents();
  });

  it('CT-02: deve exibir "Sem versão publicada" quando latestPublishedVersion for nulo', async () => {
    const fixture = TestBed.createComponent(EngineStatusBadgeComponent);
    fixture.componentRef.setInput('latestPublishedVersion', null);
    await fixture.whenStable();

    const badge = (fixture.nativeElement as HTMLElement).querySelector('.badge');
    expect(badge?.textContent?.trim()).toBe('Sem versão publicada');
    expect(badge?.getAttribute('aria-label')).toBe('Status: Sem versão publicada');
    expect(badge?.classList.contains('badge--draft')).toBe(true);
  });

  it('CT-02: deve exibir "v2" quando latestPublishedVersion for 2', async () => {
    const fixture = TestBed.createComponent(EngineStatusBadgeComponent);
    fixture.componentRef.setInput('latestPublishedVersion', 2);
    await fixture.whenStable();

    const badge = (fixture.nativeElement as HTMLElement).querySelector('.badge');
    expect(badge?.textContent?.trim()).toBe('v2');
    expect(badge?.getAttribute('aria-label')).toBe('Status: Versão publicada 2');
    expect(badge?.classList.contains('badge--published')).toBe(true);
  });
});
