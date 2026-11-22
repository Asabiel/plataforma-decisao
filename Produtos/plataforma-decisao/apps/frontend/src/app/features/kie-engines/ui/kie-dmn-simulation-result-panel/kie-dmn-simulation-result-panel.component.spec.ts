import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { KieDmnSimulationResultPanelComponent } from './kie-dmn-simulation-result-panel.component';

describe('KieDmnSimulationResultPanelComponent', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [KieDmnSimulationResultPanelComponent],
      providers: [provideZonelessChangeDetection()],
    }).compileComponents();
  });

  it('deve renderizar decisões do DRD com todos os tipos de valor, outputs formatados e alertas FEEL', () => {
    const fixture = TestBed.createComponent(KieDmnSimulationResultPanelComponent);
    fixture.componentRef.setInput('result', {
      engineKey: 'credito-dmn',
      target: 'PUBLISHED',
      ruleVersion: 2,
      modelNamespace: 'urn:dmn:credito',
      modelName: 'CreditoDrd',
      hasErrors: true,
      evaluationTimeMs: 3.45,
      outputs: { Pontuacao: 750, Classificacao: 'APROVADO', Elegivel: true },
      decisions: [
        {
          decisionId: '_d1',
          decisionName: 'Pontuacao',
          status: 'SUCCEEDED',
          result: 750,
          messages: [],
        },
        {
          decisionId: '',
          decisionName: 'ClassificacaoTexto',
          status: 'SUCCEEDED',
          result: 'TEXTO_QUALQUER',
          messages: [],
        },
        {
          decisionId: '_d_bool',
          decisionName: 'Elegivel',
          status: 'SUCCEEDED',
          result: true,
          messages: [],
        },
        {
          decisionId: '_d_obj',
          decisionName: 'Detalhe',
          status: 'FAILED',
          result: { status: 'INDETERMINADO' },
          messages: ['Entrada ausente na expressão FEEL'],
        },
        {
          decisionId: '_d_null',
          decisionName: 'Nula',
          status: 'SUCCEEDED',
          result: null,
          messages: [],
        },
        {
          decisionId: '_d_undef',
          decisionName: 'Indefinida',
          status: 'SKIPPED',
          result: undefined,
          messages: [],
        },
      ],
      messages: [
        {
          severity: 'ERROR',
          messageType: 'FEEL_EVALUATION',
          sourceId: '_d_obj',
          text: 'Variável score não informada',
        },
      ],
    });
    fixture.detectChanges();

    const host = fixture.nativeElement as HTMLElement;
    expect(host.textContent).toContain('PUBLISHED');
    expect(host.textContent).toContain('v2');
    expect(host.textContent).toContain('CreditoDrd');
    expect(host.textContent).toContain('3.45 ms');
    expect(host.textContent).toContain('Com alertas/erros FEEL');
    expect(host.querySelector('.json-preview')?.textContent).toContain('"Classificacao": "APROVADO"');

    const valueCells = Array.from(host.querySelectorAll('.decision-value')).map((el) => el.textContent?.trim());
    expect(valueCells).toEqual(['750', 'TEXTO_QUALQUER', 'true', '{"status":"INDETERMINADO"}', 'null', '—']);
    expect(host.textContent).toContain('Entrada ausente na expressão FEEL');
    expect(host.textContent).toContain('Variável score não informada');
  });

  it('deve renderizar estado limpo sem erros, sem version e com fallback de outputs nulo', () => {
    const fixture = TestBed.createComponent(KieDmnSimulationResultPanelComponent);
    fixture.componentRef.setInput('result', {
      engineKey: 'credito-dmn',
      target: 'DRAFT',
      ruleVersion: null,
      modelNamespace: 'urn:dmn:credito',
      modelName: 'CreditoPF',
      hasErrors: false,
      evaluationTimeMs: 1.1,
      outputs: undefined as unknown as Record<string, unknown>,
      decisions: [],
      messages: [],
    });
    fixture.detectChanges();

    const host = fixture.nativeElement as HTMLElement;
    expect(host.textContent).toContain('Avaliação sem erros');
    expect(host.querySelector('.json-preview')?.textContent?.trim()).toBe('{}');
    expect(host.textContent).toContain('Nenhuma decisão retornada na avaliação.');
    expect(host.querySelector('[aria-label="Mensagens e diagnósticos FEEL"]')).toBeNull();
  });
});
