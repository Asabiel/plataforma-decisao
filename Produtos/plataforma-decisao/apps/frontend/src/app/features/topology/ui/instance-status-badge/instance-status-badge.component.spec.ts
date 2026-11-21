import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { InstanceStatusBadgeComponent } from './instance-status-badge.component';

describe('InstanceStatusBadgeComponent', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [InstanceStatusBadgeComponent],
      providers: [provideZonelessChangeDetection()],
    }).compileComponents();
  });

  it('deve renderizar badge acessível ONLINE sem DEFASADA', () => {
    const fixture = TestBed.createComponent(InstanceStatusBadgeComponent);
    fixture.componentRef.setInput('connectivityStatus', 'ONLINE');
    fixture.componentRef.setInput('outdated', false);
    fixture.detectChanges();

    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('ONLINE');
    expect(text).not.toContain('DEFASADA');
    expect(fixture.nativeElement.querySelector('.badge--online')?.getAttribute('aria-label')).toContain(
      'online'
    );
  });

  it('deve renderizar badges OFFLINE e DEFASADA explicitamente com texto', () => {
    const fixture = TestBed.createComponent(InstanceStatusBadgeComponent);
    fixture.componentRef.setInput('connectivityStatus', 'OFFLINE');
    fixture.componentRef.setInput('outdated', true);
    fixture.detectChanges();

    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('OFFLINE');
    expect(text).toContain('DEFASADA');
    expect(fixture.nativeElement.querySelector('.badge--offline')?.getAttribute('aria-label')).toContain(
      'offline'
    );
    expect(fixture.nativeElement.querySelector('.badge--outdated')?.getAttribute('aria-label')).toContain(
      'defasada'
    );
  });
});
