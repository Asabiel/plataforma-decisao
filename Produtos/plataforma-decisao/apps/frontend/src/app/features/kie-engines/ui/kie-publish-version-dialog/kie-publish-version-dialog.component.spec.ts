import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { KiePublishVersionDialogComponent } from './kie-publish-version-dialog.component';

describe('KiePublishVersionDialogComponent', () => {
  let fixture: ComponentFixture<KiePublishVersionDialogComponent>;

  const flushMicrotasks = async (): Promise<void> => {
    await Promise.resolve();
    await Promise.resolve();
  };

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [KiePublishVersionDialogComponent],
      providers: [provideZonelessChangeDetection()],
    }).compileComponents();

    fixture = TestBed.createComponent(KiePublishVersionDialogComponent);
    fixture.componentRef.setInput('engineKey', 'credito-dmn');
    fixture.componentRef.setInput('draftSummary', {
      modelName: 'CreditoPF',
      modelNamespace: 'https://plataforma-decisao.local/dmn/credito-dmn',
      decisionCount: 2,
      inputDataCount: 1,
      xmlSizeBytes: 1536,
      draftVersion: 4,
    });
    fixture.componentRef.setInput('open', false);
    fixture.detectChanges();
  });

  it('não deve renderizar diálogo fechado, deve focar campo de notas e validar limite exato de 500 caracteres', async () => {
    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('[role="dialog"]')).toBeNull();

    // Abre diálogo pela primeira vez -> foca textarea
    fixture.componentRef.setInput('open', true);
    fixture.detectChanges();
    await flushMicrotasks();

    const textarea = el.querySelector<HTMLTextAreaElement>('#kie-publish-release-notes')!;
    expect(document.activeElement).toBe(textarea);

    const confirmed: Array<string | null> = [];
    fixture.componentInstance.confirmed.subscribe((value) => confirmed.push(value));

    expect(el.textContent).toContain('CreditoPF');
    expect(el.textContent).toContain('2 decisão(ões)');
    expect(el.textContent).toContain('Rascunho v4');

    // Notas apenas espaços -> emite null
    textarea.value = '   ';
    textarea.dispatchEvent(new Event('input'));
    fixture.detectChanges();

    const buttons = Array.from(el.querySelectorAll<HTMLButtonElement>('footer button'));
    const confirmBtn = buttons[1];
    confirmBtn.click();
    expect(confirmed).toEqual([null]);

    // Exatamente 500 caracteres após trim é válido (boundary > 500)
    const exact500 = 'a'.repeat(500);
    textarea.value = `  ${exact500}  `;
    textarea.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    expect(confirmBtn.disabled).toBe(false);
    expect(el.querySelector('.form-error')).toBeNull();
    confirmBtn.click();
    expect(confirmed).toEqual([null, exact500]);

    // 501 caracteres bloqueia botão e exibe form-error
    textarea.value = 'x'.repeat(501);
    textarea.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    expect(confirmBtn.disabled).toBe(true);
    expect(el.querySelector('.form-error')?.textContent).toContain('501 / 500');

    // Guard programático de onConfirm quando notesTooLong ou publishing
    (fixture.componentInstance as unknown as { onConfirm: () => void }).onConfirm();
    expect(confirmed).toHaveLength(2);

    // Fechar e reabrir limpa notas prévias
    fixture.componentRef.setInput('open', false);
    fixture.detectChanges();
    expect(el.querySelector('[role="dialog"]')).toBeNull();
    fixture.componentRef.setInput('open', true);
    fixture.detectChanges();
    await flushMicrotasks();
    expect(el.querySelector<HTMLTextAreaElement>('#kie-publish-release-notes')!.value).toBe('');
  });

  it('deve controlar acessibilidade de teclado (Escape, Tab trap, clique dentro/fora) e bloqueios em publishing/sem draft', async () => {
    fixture.componentRef.setInput('open', true);
    fixture.detectChanges();
    await flushMicrotasks();

    let cancelCount = 0;
    fixture.componentInstance.cancelled.subscribe(() => {
      cancelCount++;
    });

    const el = fixture.nativeElement as HTMLElement;
    const panel = el.querySelector<HTMLElement>('[role="dialog"]')!;
    const backdrop = el.querySelector<HTMLElement>('.dialog-backdrop')!;

    // Clique dentro do painel NÃO fecha
    panel.click();
    expect(cancelCount).toBe(0);

    // Clique no backdrop fecha
    backdrop.click();
    expect(cancelCount).toBe(1);

    // Tecla não-Tab/não-Escape não fecha nem previne default
    const enterEv = new KeyboardEvent('keydown', { key: 'Enter', bubbles: true, cancelable: true });
    panel.dispatchEvent(enterEv);
    expect(cancelCount).toBe(1);
    expect(enterEv.defaultPrevented).toBe(false);

    // Escape fecha com preventDefault
    const escEv = new KeyboardEvent('keydown', { key: 'Escape', bubbles: true, cancelable: true });
    panel.dispatchEvent(escEv);
    expect(cancelCount).toBe(2);
    expect(escEv.defaultPrevented).toBe(true);

    // Focus trap Tab no último focado -> vai para o primeiro; Shift+Tab no primeiro -> vai para o último
    const focusables = Array.from(
      panel.querySelectorAll<HTMLElement>('button:not(:disabled), textarea:not(:disabled)')
    );
    const first = focusables[0];
    const last = focusables[focusables.length - 1];

    last.focus();
    const tabForward = new KeyboardEvent('keydown', { key: 'Tab', bubbles: true, cancelable: true });
    panel.dispatchEvent(tabForward);
    expect(tabForward.defaultPrevented).toBe(true);
    expect(document.activeElement).toBe(first);

    first.focus();
    const tabBackward = new KeyboardEvent('keydown', {
      key: 'Tab',
      shiftKey: true,
      bubbles: true,
      cancelable: true,
    });
    panel.dispatchEvent(tabBackward);
    expect(tabBackward.defaultPrevented).toBe(true);
    expect(document.activeElement).toBe(last);

    // publishing=true exibe 'Publicando...' e bloqueia cancelamento e confirmação
    fixture.componentRef.setInput('publishing', true);
    fixture.detectChanges();
    expect(el.textContent).toContain('Publicando...');
    backdrop.click();
    expect(cancelCount).toBe(2);
    (fixture.componentInstance as unknown as { onConfirm: () => void }).onConfirm();

    // Tab quando nenhum botão/campo está habilitado (todos desabilitados por publishing=true) -> early return
    const tabDisabled = new KeyboardEvent('keydown', { key: 'Tab', bubbles: true, cancelable: true });
    panel.dispatchEvent(tabDisabled);
    expect(tabDisabled.defaultPrevented).toBe(false);

    // Sem rascunho mostra aviso e bloqueia confirmação mesmo sem publishing
    fixture.componentRef.setInput('publishing', false);
    fixture.componentRef.setInput('draftSummary', null);
    fixture.detectChanges();
    expect(el.textContent).toContain('nenhum rascunho DMN salvo foi encontrado');
    const confirmBtn = el.querySelectorAll<HTMLButtonElement>('footer button')[1];
    expect(confirmBtn.disabled).toBe(true);
    (fixture.componentInstance as unknown as { onConfirm: () => void }).onConfirm();
    expect(cancelCount).toBe(2);
  });
});
