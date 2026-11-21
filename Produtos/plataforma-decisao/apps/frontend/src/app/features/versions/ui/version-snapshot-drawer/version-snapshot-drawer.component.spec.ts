import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { VersionSnapshotDrawerComponent } from './version-snapshot-drawer.component';

describe('VersionSnapshotDrawerComponent', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [VersionSnapshotDrawerComponent],
      providers: [provideZonelessChangeDetection(), provideRouter([])],
    });
  });

  it('não deve renderizar gaveta com snapshot=null e deve exibir detalhes, multi-output e focar Fechar ao abrir', async () => {
    const fixture = TestBed.createComponent(VersionSnapshotDrawerComponent);
    fixture.componentRef.setInput('snapshot', null);
    fixture.detectChanges();
    await Promise.resolve();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('aside[role="dialog"]')).toBeNull();

    document.body.appendChild(el);
    try {
      fixture.componentRef.setInput('snapshot', {
        id: 'snap-3',
        engineKey: 'credito-pf',
        versionNumber: 3,
        contractSnapshot: {
          inputFields: [
            { name: 'score', type: 'NUMBER', required: true, description: 'Score PF' },
            { name: 'canal', type: 'STRING', required: false, description: null },
          ],
          outputFields: [
            { name: 'aprovado', type: 'BOOLEAN', description: 'Aprovado' },
            { name: 'motivo', type: 'STRING', description: null },
          ],
        },
        ruleType: 'DECISION_TABLE',
        hitPolicy: 'PRIORITY',
        rules: [
          {
            id: 'regra-vip',
            priority: 100,
            description: 'VIP',
            enabled: true,
            conditions: [{ field: 'score', operator: 'GREATER_OR_EQUAL', value: 750 }],
            outputs: { aprovado: true, motivo: 'VIP' },
          },
          {
            id: 'regra-fallback-off',
            priority: 1,
            description: null,
            enabled: false,
            conditions: [],
            outputs: { aprovado: false, motivo: 'OFF' },
          },
        ],
        defaultOutput: { aprovado: false, motivo: 'NEGADO_PADRAO' },
        checksumSha256: 'c'.repeat(64),
        releaseNotes: null,
        publicationStatus: 'SENT',
        publishedBy: null,
        publishedAt: '2026-11-20T19:00:00Z',
      });
      fixture.detectChanges();
      await Promise.resolve();

      const headerCloseBtn = el.querySelector<HTMLButtonElement>('header button')!;
      expect(document.activeElement).toBe(headerCloseBtn);

      let closedCount = 0;
      fixture.componentInstance.closed.subscribe(() => {
        closedCount += 1;
      });

      expect(el.textContent).toContain('Versão v3 — credito-pf');
      expect(el.textContent).toContain('portal-user');
      expect(el.textContent).toContain('Sem notas registradas.');
      expect(el.textContent).toContain(', obrigatório');
      expect(el.textContent).toContain(', opcional');
      expect(el.textContent).toContain('Sem condições (sempre verdadeira)');
      expect(el.textContent).toContain('aprovado = false, motivo = NEGADO_PADRAO');
      expect(el.textContent).toContain('Ativa');
      expect(el.textContent).toContain('Desabilitada');
      expect(el.querySelectorAll('.rule-card--disabled')).toHaveLength(1);
      expect(el.querySelectorAll('input, textarea, select')).toHaveLength(0);

      const sandboxLink = el.querySelector('footer a') as HTMLAnchorElement;
      expect(sandboxLink.getAttribute('href')).toContain('/engines/credito-pf/sandbox');
      expect(sandboxLink.getAttribute('href')).toContain('target=PUBLISHED');
      expect(sandboxLink.getAttribute('href')).toContain('version=3');

      // Testa também fallback de defaultOutput vazio e outputs nulos no helper
      expect((fixture.componentInstance as unknown as { outputEntries(o: unknown): unknown[] }).outputEntries(null)).toEqual([]);
      expect((fixture.componentInstance as unknown as { formatMap(o: unknown): string }).formatMap(null)).toBe('');

      const backdrop = el.querySelector('.drawer-backdrop') as HTMLElement;
      const drawer = el.querySelector('aside[role="dialog"]') as HTMLElement;

      drawer.click();
      expect(closedCount).toBe(0);

      backdrop.click();
      drawer.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
      headerCloseBtn.click();
      el.querySelector<HTMLButtonElement>('footer button')!.click();
      expect(closedCount).toBe(4);
    } finally {
      el.remove();
    }
  });
});
