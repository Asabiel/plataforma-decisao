import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { vi } from 'vitest';
import { AutoRefreshControlsComponent } from './auto-refresh-controls.component';

describe('AutoRefreshControlsComponent', () => {
  beforeEach(async () => {
    vi.useFakeTimers();
    await TestBed.configureTestingModule({
      imports: [AutoRefreshControlsComponent],
      providers: [provideZonelessChangeDetection()],
    }).compileComponents();
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it('deve disparar refresh periódico, trocar intervalo e limpar timer no DestroyRef', () => {
    const fixture = TestBed.createComponent(AutoRefreshControlsComponent);
    fixture.componentRef.setInput('intervalMs', 5000);
    const refreshes: number[] = [];
    const changes: number[] = [];
    fixture.componentInstance.refreshNow.subscribe(() => refreshes.push(1));
    fixture.componentInstance.intervalChange.subscribe((val) => changes.push(val));
    fixture.detectChanges();

    vi.advanceTimersByTime(10000);
    expect(refreshes.length).toBe(2);

    const select = fixture.nativeElement.querySelector('select') as HTMLSelectElement;
    select.value = '0';
    select.dispatchEvent(new Event('change'));
    expect(changes).toEqual([0]);

    fixture.componentRef.setInput('intervalMs', 0);
    fixture.detectChanges();
    vi.advanceTimersByTime(15000);
    expect(refreshes.length).toBe(2);

    fixture.componentRef.setInput('intervalMs', 10000);
    fixture.detectChanges();
    fixture.destroy();
    vi.advanceTimersByTime(25000);
    expect(refreshes.length).toBe(2);
  });

  it('deve desabilitar botão Atualizar agora durante loading e emitir ao clicar', () => {
    const fixture = TestBed.createComponent(AutoRefreshControlsComponent);
    fixture.componentRef.setInput('intervalMs', 0);
    fixture.componentRef.setInput('loading', true);
    fixture.detectChanges();

    const btn = fixture.nativeElement.querySelector('button') as HTMLButtonElement;
    expect(btn.disabled).toBe(true);
    expect(btn.textContent).toContain('Atualizando...');

    fixture.componentRef.setInput('loading', false);
    fixture.detectChanges();
    expect(btn.disabled).toBe(false);
    expect(btn.textContent).toContain('Atualizar agora');

    let clicked = 0;
    fixture.componentInstance.refreshNow.subscribe(() => {
      clicked += 1;
    });
    btn.click();
    expect(clicked).toBe(1);
  });
});
