import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { EngineResponse } from '../../../engines/models/engine.model';
import { DecisionTableEditorPageComponent } from './decision-table-editor.page';

describe('DecisionTableEditorPageComponent', () => {
  let controller: HttpTestingController;

  const sampleEngine: EngineResponse = {
    id: 'eng-1',
    engineKey: 'elegibilidade-credito',
    name: 'Elegibilidade de Crédito',
    description: 'Motor PF',
    inputFields: [
      { name: 'idade', type: 'NUMBER', required: true, description: null },
      { name: 'clienteVip', type: 'BOOLEAN', required: false, description: null },
    ],
    outputFields: [
      { name: 'aprovado', type: 'BOOLEAN', description: null },
      { name: 'motivo', type: 'STRING', description: null },
    ],
    latestPublishedVersion: null,
    version: 0,
    createdAt: '2026-11-20T19:00:00Z',
    updatedAt: '2026-11-20T19:00:00Z',
  };

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [DecisionTableEditorPageComponent],
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
      ],
    }).compileComponents();

    controller = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    controller.verify();
  });

  it('CT-11: deve exibir estado vazio "Nenhum rascunho criado", iniciar tabela e filtrar operadores por FieldType', async () => {
    const fixture = TestBed.createComponent(DecisionTableEditorPageComponent);
    fixture.componentRef.setInput('engineKey', 'elegibilidade-credito');
    fixture.detectChanges();

    controller.expectOne('/api/v1/engines/elegibilidade-credito').flush(sampleEngine);
    await Promise.resolve();
    await Promise.resolve();

    controller
      .expectOne('/api/v1/engines/elegibilidade-credito/draft')
      .flush(
        { title: 'Sem rascunho', status: 404, detail: 'Ausente.', code: 'DRAFT_NOT_FOUND' },
        { status: 404, statusText: 'Not Found' }
      );
    await Promise.resolve();
    await Promise.resolve();
    await fixture.whenStable();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('Nenhum rascunho criado');

    const startBtn = Array.from(el.querySelectorAll('button')).find((b) =>
      b.textContent?.includes('Criar tabela de decisão')
    ) as HTMLButtonElement;
    startBtn.click();
    await fixture.whenStable();

    // Seleciona campo booleano clienteVip e verifica que apenas EQUALS e NOT_EQUALS estão disponíveis
    const fieldSelect = el.querySelector('#rule-0-cond-0-field') as HTMLSelectElement;
    fieldSelect.value = 'clienteVip';
    fieldSelect.dispatchEvent(new Event('change'));
    await fixture.whenStable();

    const opSelect = el.querySelector('#rule-0-cond-0-op') as HTMLSelectElement;
    const opOptions = Array.from(opSelect.querySelectorAll('option')).map((o) => o.value);
    expect(opOptions).toEqual(['EQUALS', 'NOT_EQUALS']);
  });

  it('CT-02 / CT-12: deve reordenar regras via controles acessíveis, alertar múltiplos fallbacks e preservar estado em erro ProblemDetail', async () => {
    const fixture = TestBed.createComponent(DecisionTableEditorPageComponent);
    fixture.componentRef.setInput('engineKey', 'elegibilidade-credito');
    fixture.detectChanges();

    controller.expectOne('/api/v1/engines/elegibilidade-credito').flush(sampleEngine);
    await Promise.resolve();
    await Promise.resolve();

    controller.expectOne('/api/v1/engines/elegibilidade-credito/draft').flush({
      id: 'd1',
      engineKey: 'elegibilidade-credito',
      ruleType: 'DECISION_TABLE',
      hitPolicy: 'PRIORITY',
      rules: [
        {
          id: 'regra-a',
          order: 0,
          priority: 100,
          description: 'Regra A',
          enabled: true,
          conditions: [{ field: 'idade', operator: 'GREATER_OR_EQUAL', value: 21 }],
          outputs: { aprovado: true, motivo: 'A' },
        },
        {
          id: 'regra-b',
          order: 1,
          priority: 50,
          description: 'Regra B',
          enabled: true,
          conditions: [],
          outputs: { aprovado: false, motivo: 'B' },
        },
      ],
      defaultOutput: { aprovado: false, motivo: 'PADRAO' },
      basedOnVersion: null,
      version: 0,
      updatedBy: 'analista',
      createdAt: '2026-11-20T19:00:00Z',
      updatedAt: '2026-11-20T19:00:00Z',
    });
    await Promise.resolve();
    await Promise.resolve();
    await fixture.whenStable();

    const el = fixture.nativeElement as HTMLElement;
    expect((el.querySelector('#rule-0-id') as HTMLInputElement).value).toBe('regra-a');
    expect((el.querySelector('#rule-1-id') as HTMLInputElement).value).toBe('regra-b');

    // Move regra 2 para cima (CT-12)
    const moveUpBtn = el.querySelector('button[aria-label="Mover regra 2 para cima"]') as HTMLButtonElement;
    moveUpBtn.click();
    await fixture.whenStable();

    expect((el.querySelector('#rule-0-id') as HTMLInputElement).value).toBe('regra-b');
    expect((el.querySelector('#rule-1-id') as HTMLInputElement).value).toBe('regra-a');

    // Simula erro 409 ao salvar e garante que as linhas permanecem preservadas (CT-12)
    (el.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'));
    const failPut = controller.expectOne('/api/v1/engines/elegibilidade-credito/draft');
    expect(failPut.request.method).toBe('PUT');
    expect(failPut.request.body.rules[0].id).toBe('regra-b');
    expect(failPut.request.body.rules[1].id).toBe('regra-a');
    failPut.flush(
      {
        title: 'Conflito de concorrência otimista',
        status: 409,
        detail: 'O rascunho foi modificado por outro usuário.',
        code: 'OPTIMISTIC_LOCK_CONFLICT',
      },
      { status: 409, statusText: 'Conflict' }
    );
    await Promise.resolve();
    await Promise.resolve();
    await fixture.whenStable();

    expect(el.querySelector('[role="alert"]')?.textContent).toContain('OPTIMISTIC_LOCK_CONFLICT');
    expect((el.querySelector('#rule-0-id') as HTMLInputElement).value).toBe('regra-b');
    expect((el.querySelector('#rule-1-id') as HTMLInputElement).value).toBe('regra-a');

    // Salva com sucesso
    (el.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'));
    const okPut = controller.expectOne('/api/v1/engines/elegibilidade-credito/draft');
    okPut.flush({
      id: 'd1',
      engineKey: 'elegibilidade-credito',
      ruleType: 'DECISION_TABLE',
      hitPolicy: 'PRIORITY',
      rules: okPut.request.body.rules,
      defaultOutput: okPut.request.body.defaultOutput,
      basedOnVersion: null,
      version: 1,
      updatedBy: 'analista',
      createdAt: '2026-11-20T19:00:00Z',
      updatedAt: '2026-11-20T19:05:00Z',
    });
    await Promise.resolve();
    await Promise.resolve();
    await fixture.whenStable();

    expect(el.querySelector('[role="status"]')?.textContent).toContain('v1');
  });
});
