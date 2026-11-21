import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { SimulationResponse } from '../../models/sandbox.model';
import { SimulationResultPanelComponent } from './simulation-result-panel.component';

describe('SimulationResultPanelComponent', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [SimulationResultPanelComponent],
      providers: [provideZonelessChangeDetection()],
    }).compileComponents();
  });

  it('deve renderizar match completo, trace de condições com valores ausentes/nulos e output formatado', () => {
    const fixture = TestBed.createComponent(SimulationResultPanelComponent);
    const result: SimulationResponse = {
      engineKey: 'elegibilidade-credito',
      target: 'PUBLISHED',
      ruleVersion: 3,
      matched: true,
      fallbackApplied: true,
      appliedRuleId: 'regra-padrao',
      appliedRuleDescription: 'Descrição da regra',
      output: { aprovado: true, motivo: 'VIP' },
      evaluatedRules: [
        {
          ruleId: 'regra-vip',
          order: 0,
          priority: 100,
          description: 'VIP',
          status: 'NOT_MATCHED',
          fallback: false,
          conditionResults: [
            {
              field: 'idade',
              operator: 'GREATER_OR_EQUAL',
              expectedValue: 21,
              actualValue: 28,
              satisfied: true,
            },
            {
              field: 'vip',
              operator: 'EQUALS',
              expectedValue: true,
              actualValue: undefined,
              satisfied: false,
            },
            {
              field: 'uf',
              operator: 'EQUALS',
              expectedValue: 'SP',
              actualValue: null,
              satisfied: false,
            },
          ],
        },
        {
          ruleId: 'regra-padrao',
          order: 1,
          priority: 1,
          description: null,
          status: 'MATCHED',
          fallback: true,
          conditionResults: [],
        },
      ],
      evaluationTimeMs: 1.42,
    };

    fixture.componentRef.setInput('result', result);
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('Match encontrado');
    expect(el.textContent).toContain('Fallback aplicado');
    expect(el.textContent).toContain('v3');
    expect(el.textContent).toContain('1.42 ms');
    expect(el.textContent).toContain('Descrição da regra');
    expect(el.textContent).toContain('"aprovado": true');
    expect(el.textContent).toContain('[OK]');
    expect(el.textContent).toContain('[FALHOU]');
    expect(el.textContent).toContain('(atual: ausente)');
    expect(el.textContent).toContain('(atual: null)');
  });

  it('deve exibir estado Sem match e tabela vazia quando nenhuma regra casar', () => {
    const fixture = TestBed.createComponent(SimulationResultPanelComponent);
    fixture.componentRef.setInput('result', {
      engineKey: 'elegibilidade-credito',
      target: 'DRAFT',
      ruleVersion: null,
      matched: false,
      fallbackApplied: false,
      appliedRuleId: null,
      appliedRuleDescription: null,
      output: { aprovado: false },
      evaluatedRules: [],
      evaluationTimeMs: 0.25,
    } satisfies SimulationResponse);
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('Sem match');
    expect(el.textContent).not.toContain('Fallback aplicado');
    expect(el.textContent).toContain('Nenhuma linha avaliada na tabela de decisão.');
  });
});
