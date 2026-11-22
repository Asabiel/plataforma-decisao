import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { KieEngineSummaryResponse } from '../../models/kie-engine.model';
import { KieEngineTableComponent } from './kie-engine-table.component';

describe('KieEngineTableComponent', () => {
  const sampleItems: readonly KieEngineSummaryResponse[] = [
    {
      id: 'kie-1',
      engineKey: 'credito-dmn',
      engineType: 'APACHE_KIE_DMN',
      name: 'Crédito DMN',
      description: 'Motor DMN de crédito.',
      modelNamespace: 'https://plataforma-decisao.local/dmn/credito-dmn',
      modelName: 'CreditoPF',
      latestPublishedVersion: null,
      version: 0,
      createdAt: '2026-11-21T19:00:00Z',
      updatedAt: '2026-11-21T19:00:00Z',
    },
    {
      id: 'kie-2',
      engineKey: 'fraude-dmn',
      engineType: 'APACHE_KIE_DMN',
      name: 'Antifraude DMN',
      description: null,
      modelNamespace: 'https://plataforma-decisao.local/dmn/fraude-dmn',
      modelName: 'FraudeScore',
      latestPublishedVersion: 2,
      version: 3,
      createdAt: '2026-11-21T19:00:00Z',
      updatedAt: '2026-11-21T19:00:00Z',
    },
  ];

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [KieEngineTableComponent],
      providers: [provideZonelessChangeDetection()],
    }).compileComponents();
  });

  it('deve renderizar linhas DMN, emitir viewEngine/editEngine e controlar bordas de paginação', async () => {
    const fixture = TestBed.createComponent(KieEngineTableComponent);
    fixture.componentRef.setInput('engines', sampleItems);
    fixture.componentRef.setInput('page', 1);
    fixture.componentRef.setInput('totalPages', 3);
    fixture.componentRef.setInput('totalElements', 15);
    await fixture.whenStable();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('credito-dmn');
    expect(el.textContent).toContain('APACHE_KIE_DMN');
    expect(el.textContent).toContain('CreditoPF');
    expect(el.textContent).toContain('Não publicado');
    expect(el.textContent).toContain('v2');
    expect(el.textContent).toContain('Página 2 de 3');

    const viewed: string[] = [];
    const edited: string[] = [];
    const pages: number[] = [];
    fixture.componentInstance.viewEngine.subscribe((k) => viewed.push(k));
    fixture.componentInstance.editEngine.subscribe((k) => edited.push(k));
    fixture.componentInstance.pageChange.subscribe((p) => pages.push(p));

    (el.querySelector('button[aria-label="Visualizar motor DMN credito-dmn"]') as HTMLButtonElement).click();
    (el.querySelector('button[aria-label="Editar motor DMN fraude-dmn"]') as HTMLButtonElement).click();

    const prevBtn = Array.from(el.querySelectorAll('.pagination__controls button')).find((b) =>
      b.textContent?.includes('Anterior')
    ) as HTMLButtonElement;
    const nextBtn = Array.from(el.querySelectorAll('.pagination__controls button')).find((b) =>
      b.textContent?.includes('Próxima')
    ) as HTMLButtonElement;

    prevBtn.click();
    nextBtn.click();

    expect(viewed).toEqual(['credito-dmn']);
    expect(edited).toEqual(['fraude-dmn']);
    expect(pages).toEqual([0, 2]);

    // Limites desabilitam navegação e métodos internos não emitem fora da faixa
    fixture.componentRef.setInput('page', 0);
    fixture.componentRef.setInput('totalPages', 0);
    await fixture.whenStable();

    expect(prevBtn.disabled).toBe(true);
    expect(nextBtn.disabled).toBe(true);
    expect(el.textContent).toContain('Página 1 de 1');

    (fixture.componentInstance as unknown as { onPreviousPage(): void; onNextPage(): void }).onPreviousPage();
    (fixture.componentInstance as unknown as { onPreviousPage(): void; onNextPage(): void }).onNextPage();
    expect(pages).toEqual([0, 2]);
  });
});
