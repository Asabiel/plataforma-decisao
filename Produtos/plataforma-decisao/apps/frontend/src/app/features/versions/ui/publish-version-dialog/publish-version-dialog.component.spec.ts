import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { vi } from 'vitest';
import { PublishVersionDialogComponent } from './publish-version-dialog.component';

describe('PublishVersionDialogComponent', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [PublishVersionDialogComponent],
      providers: [provideZonelessChangeDetection()],
    });
  });

  it('não deve renderizar diálogo quando open=false, deve resetar notas ao abrir e validar limite 500', () => {
    const fixture = TestBed.createComponent(PublishVersionDialogComponent);
    fixture.componentRef.setInput('open', false);
    fixture.componentRef.setInput('engineKey', 'credito-pf');
    fixture.componentRef.setInput('draftCounts', { total: 2, active: 2, disabled: 0 });
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('[role="dialog"]')).toBeNull();

    fixture.componentRef.setInput('open', true);
    fixture.detectChanges();

    const confirmedEvents: (string | null)[] = [];
    fixture.componentInstance.confirmed.subscribe((v) => confirmedEvents.push(v));

    const textarea = el.querySelector('#publish-release-notes') as HTMLTextAreaElement;
    textarea.value = '   ';
    textarea.dispatchEvent(new Event('input'));
    fixture.detectChanges();

    const confirmBtn = Array.from(el.querySelectorAll('button')).find((b) =>
      b.textContent?.includes('Confirmar publicação')
    )!;
    expect(confirmBtn.disabled).toBe(false);
    confirmBtn.click();

    textarea.value = 'a'.repeat(500);
    textarea.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    expect(textarea.getAttribute('aria-invalid')).toBe('false');
    expect(confirmBtn.disabled).toBe(false);
    confirmBtn.click();

    expect(confirmedEvents).toEqual([null, 'a'.repeat(500)]);

    // Fecha e reabre: deve limpar campo de notas
    fixture.componentRef.setInput('open', false);
    fixture.detectChanges();
    fixture.componentRef.setInput('open', true);
    fixture.detectChanges();
    expect((el.querySelector('#publish-release-notes') as HTMLTextAreaElement).value).toBe('');

    const reopenedTextarea = el.querySelector('#publish-release-notes') as HTMLTextAreaElement;
    const reopenedConfirmBtn = Array.from(el.querySelectorAll('button')).find((b) =>
      b.textContent?.includes('Confirmar publicação')
    )!;
    reopenedTextarea.value = 'b'.repeat(501);
    reopenedTextarea.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    expect(reopenedTextarea.getAttribute('aria-invalid')).toBe('true');
    expect(reopenedConfirmBtn.disabled).toBe(true);
    (fixture.componentInstance as unknown as { onConfirm(): void }).onConfirm();
    expect(confirmedEvents).toHaveLength(2);
  });

  it('deve fechar via botões, Esc (preventDefault) e backdrop, mas bloquear tudo durante publishing=true', () => {
    const fixture = TestBed.createComponent(PublishVersionDialogComponent);
    fixture.componentRef.setInput('open', true);
    fixture.componentRef.setInput('engineKey', 'credito-pf');
    fixture.componentRef.setInput('draftCounts', { total: 2, active: 0, disabled: 2 });
    fixture.detectChanges();

    let cancelledCount = 0;
    fixture.componentInstance.cancelled.subscribe(() => {
      cancelledCount += 1;
    });

    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('Ativas: 0');
    expect(el.textContent).toContain('RN-006');

    const backdrop = el.querySelector('.dialog-backdrop') as HTMLElement;
    const dialog = el.querySelector('[role="dialog"]') as HTMLElement;

    dialog.click();
    expect(cancelledCount).toBe(0);

    backdrop.click();
    expect(cancelledCount).toBe(1);

    const escEvent = new KeyboardEvent('keydown', { key: 'Escape', bubbles: true, cancelable: true });
    dialog.dispatchEvent(escEvent);
    expect(escEvent.defaultPrevented).toBe(true);
    expect(cancelledCount).toBe(2);

    el.querySelector<HTMLButtonElement>('button[aria-label="Fechar janela de publicação"]')!.click();
    Array.from(el.querySelectorAll('button'))
      .find((b) => b.textContent?.trim() === 'Cancelar')!
      .click();
    expect(cancelledCount).toBe(4);

    // Durante publishing=true bloqueia ações de confirmação e cancelamento
    fixture.componentRef.setInput('publishing', true);
    fixture.detectChanges();

    const confirmWhilePublishing = Array.from(el.querySelectorAll('button')).find((b) =>
      b.textContent?.includes('Publicando...')
    )!;
    expect(confirmWhilePublishing.disabled).toBe(true);

    const confirmedEvents: (string | null)[] = [];
    fixture.componentInstance.confirmed.subscribe((v) => confirmedEvents.push(v));
    (fixture.componentInstance as unknown as { onConfirm(): void }).onConfirm();
    expect(confirmedEvents).toHaveLength(0);

    dialog.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
    backdrop.click();
    expect(cancelledCount).toBe(4);
  });

  it('deve realizar focus trap circular com Tab e Shift+Tab apenas nas extremidades sem afetar teclas comuns', () => {
    const fixture = TestBed.createComponent(PublishVersionDialogComponent);
    fixture.componentRef.setInput('open', true);
    fixture.componentRef.setInput('engineKey', 'credito-pf');
    fixture.componentRef.setInput('draftCounts', { total: 1, active: 1, disabled: 0 });
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    document.body.appendChild(el);
    try {
      const dialog = el.querySelector('[role="dialog"]') as HTMLElement;
      const focusables = Array.from(
        dialog.querySelectorAll<HTMLElement>(
          'button:not(:disabled), textarea:not(:disabled), input:not(:disabled), [href]'
        )
      );
      expect(focusables.length).toBeGreaterThanOrEqual(4);
      const first = focusables[0];
      const middle = focusables[1];
      const last = focusables[focusables.length - 1];

      // Tecla comum (Enter) não deve acionar wrap nem preventDefault
      const enterEvent = new KeyboardEvent('keydown', { key: 'Enter', bubbles: true, cancelable: true });
      dialog.dispatchEvent(enterEvent);
      expect(enterEvent.defaultPrevented).toBe(false);

      // Shift+Tab no primeiro foca o último com preventDefault
      first.focus();
      const shiftTabFirst = new KeyboardEvent('keydown', {
        key: 'Tab',
        shiftKey: true,
        bubbles: true,
        cancelable: true,
      });
      dialog.dispatchEvent(shiftTabFirst);
      expect(shiftTabFirst.defaultPrevented).toBe(true);
      expect(document.activeElement).toBe(last);

      // Tab no último foca o primeiro com preventDefault
      const tabLast = new KeyboardEvent('keydown', {
        key: 'Tab',
        shiftKey: false,
        bubbles: true,
        cancelable: true,
      });
      dialog.dispatchEvent(tabLast);
      expect(tabLast.defaultPrevented).toBe(true);
      expect(document.activeElement).toBe(first);

      // Tab e Shift+Tab em elemento do meio NÃO devem interceptar preventDefault nem saltar para extremos
      middle.focus();
      const tabMiddle = new KeyboardEvent('keydown', {
        key: 'Tab',
        shiftKey: false,
        bubbles: true,
        cancelable: true,
      });
      dialog.dispatchEvent(tabMiddle);
      expect(tabMiddle.defaultPrevented).toBe(false);
      expect(document.activeElement).toBe(middle);

      const shiftTabMiddle = new KeyboardEvent('keydown', {
        key: 'Tab',
        shiftKey: true,
        bubbles: true,
        cancelable: true,
      });
      dialog.dispatchEvent(shiftTabMiddle);
      expect(shiftTabMiddle.defaultPrevented).toBe(false);
      expect(document.activeElement).toBe(middle);

      // Quando não há elementos focáveis, Tab não quebra nem chama preventDefault
      const spyQuery = vi.spyOn(dialog, 'querySelectorAll').mockReturnValue([] as unknown as NodeListOf<Element>);
      const tabEmpty = new KeyboardEvent('keydown', { key: 'Tab', bubbles: true, cancelable: true });
      dialog.dispatchEvent(tabEmpty);
      expect(tabEmpty.defaultPrevented).toBe(false);
      spyQuery.mockRestore();
    } finally {
      el.remove();
    }
  });
});
