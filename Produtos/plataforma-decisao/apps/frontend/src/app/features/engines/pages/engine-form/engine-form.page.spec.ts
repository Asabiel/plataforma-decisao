import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { Router, provideRouter } from '@angular/router';
import { ContractFieldsEditorComponent } from '../../ui/contract-fields-editor/contract-fields-editor.component';
import { EngineFormPageComponent } from './engine-form.page';

describe('EngineFormPageComponent', () => {
  let controller: HttpTestingController;
  let router: Router;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [EngineFormPageComponent],
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
      ],
    }).compileComponents();

    controller = TestBed.inject(HttpTestingController);
    router = TestBed.inject(Router);
  });

  afterEach(() => {
    controller.verify();
  });

  it('CT-04 / CT-05 / CT-06: deve validar obrigatoriedade, limites trimados e estado touched/submitted', async () => {
    const fixture = TestBed.createComponent(EngineFormPageComponent);
    await fixture.whenStable();

    const el = fixture.nativeElement as HTMLElement;
    const setVal = (selector: string, val: string): HTMLInputElement | HTMLTextAreaElement => {
      const input = el.querySelector(selector) as HTMLInputElement | HTMLTextAreaElement;
      input.value = val;
      input.dispatchEvent(new Event('input'));
      return input;
    };

    const keyInput = el.querySelector('#engine-key') as HTMLInputElement;
    const nameInput = el.querySelector('#engine-name') as HTMLInputElement;
    const descInput = el.querySelector('#engine-description') as HTMLTextAreaElement;

    // Antes de tocar ou submeter, erros não devem ser exibidos
    expect(el.querySelector('#engine-key-error')).toBeNull();
    expect(el.querySelector('#engine-name-error')).toBeNull();
    expect(el.querySelector('#engine-desc-error')).toBeNull();
    expect(keyInput.getAttribute('aria-invalid')).toBe('false');

    // Touch via blur com apenas espaços aciona mensagem de obrigatório
    setVal('#engine-key', '   ');
    setVal('#engine-name', '   ');
    keyInput.dispatchEvent(new Event('blur'));
    nameInput.dispatchEvent(new Event('blur'));
    await fixture.whenStable();

    expect(keyInput.getAttribute('aria-invalid')).toBe('true');
    expect(el.querySelector('#engine-key-error')?.textContent?.trim()).toBe('engineKey é obrigatório (RN-001).');
    expect(el.querySelector('#engine-name-error')?.textContent?.trim()).toBe('Nome do motor é obrigatório.');

    // Tamanho mínimo (< 3)
    setVal('#engine-key', 'ab');
    setVal('#engine-name', 'xy');
    await fixture.whenStable();
    expect(el.querySelector('#engine-key-error')?.textContent?.trim()).toBe(
      'engineKey deve possuir entre 3 e 64 caracteres (RN-001).'
    );
    expect(el.querySelector('#engine-name-error')?.textContent?.trim()).toBe(
      'Nome do motor deve possuir entre 3 e 100 caracteres.'
    );

    // Tamanho máximo excedido (> 64 key, > 100 name, > 500 description)
    setVal('#engine-key', 'a'.repeat(65));
    setVal('#engine-name', 'n'.repeat(101));
    setVal('#engine-description', 'd'.repeat(501));
    descInput.dispatchEvent(new Event('blur'));
    await fixture.whenStable();
    expect(el.querySelector('#engine-key-error')?.textContent?.trim()).toBe(
      'engineKey deve possuir entre 3 e 64 caracteres (RN-001).'
    );
    expect(el.querySelector('#engine-name-error')?.textContent?.trim()).toBe(
      'Nome do motor deve possuir entre 3 e 100 caracteres.'
    );
    expect(el.querySelector('#engine-desc-error')?.textContent?.trim()).toBe(
      'Descrição não pode exceder 500 caracteres.'
    );

    // Submissão bloqueada enquanto descrição de campo de saída exceder 255
    setVal('#engine-key', 'abc');
    setVal('#engine-name', 'n'.repeat(100));
    setVal('#engine-description', 'd'.repeat(500));
    setVal('#input-field-0-name', 'idade');
    setVal('#output-field-0-name', 'aprovado');
    setVal('#output-field-0-desc', 'f'.repeat(256));
    (el.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'));
    await fixture.whenStable();
    controller.expectNone('/api/v1/engines');
    expect(el.querySelector('#engine-key-error')).toBeNull();
    expect(el.querySelector('#engine-name-error')).toBeNull();
    expect(el.querySelector('#engine-desc-error')).toBeNull();

    // Formato kebab-case inválido em engineKey
    setVal('#engine-key', 'Motor_Invalido');
    setVal('#output-field-0-desc', 'f'.repeat(255));
    (el.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'));
    await fixture.whenStable();

    controller.expectNone('/api/v1/engines');
    expect(keyInput.getAttribute('aria-invalid')).toBe('true');
    expect(el.querySelector('#engine-key-error')?.textContent).toContain('kebab-case');
  });

  it('CT-07 / CT-08 / CT-09: deve gerenciar campos dinâmicos, bloquear duplicidades e respeitar limites 1..50', async () => {
    const fixture = TestBed.createComponent(EngineFormPageComponent);
    await fixture.whenStable();

    const navigateSpy = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    const el = fixture.nativeElement as HTMLElement;
    const setVal = (selector: string, val: string): void => {
      const input = el.querySelector(selector) as HTMLInputElement | HTMLTextAreaElement;
      input.value = val;
      input.dispatchEvent(new Event('input'));
    };

    const fieldsets = Array.from(el.querySelectorAll('fieldset'));
    const inputFieldset = fieldsets[0];
    const outputFieldset = fieldsets[1];
    const addInputBtn = inputFieldset.querySelector('.fields-editor__toolbar button') as HTMLButtonElement;
    const addOutputBtn = outputFieldset.querySelector('.fields-editor__toolbar button') as HTMLButtonElement;

    // Adiciona um campo de entrada e um de saída duplicados (case-insensitive)
    addInputBtn.click();
    addOutputBtn.click();
    await fixture.whenStable();

    setVal('#engine-key', '  elegibilidade-credito  ');
    setVal('#engine-name', '  Elegibilidade PF  ');
    setVal('#engine-description', '   ');
    setVal('#input-field-0-name', 'idade');
    setVal('#input-field-0-desc', '   ');
    setVal('#input-field-1-name', 'IDADE');
    setVal('#output-field-0-name', 'aprovado');
    setVal('#output-field-0-desc', '  Resultado final  ');
    setVal('#output-field-1-name', 'Aprovado');
    await fixture.whenStable();

    (el.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'));
    await fixture.whenStable();
    controller.expectNone('/api/v1/engines');

    // Remove campos duplicados e tenta remover abaixo do mínimo (1)
    const removeInput2 = el.querySelector(
      'button[aria-label="Remover campo 2 de Campos de Entrada"]'
    ) as HTMLButtonElement;
    const removeOutput2 = el.querySelector(
      'button[aria-label="Remover campo 2 de Campos de Saída"]'
    ) as HTMLButtonElement;
    removeInput2.click();
    removeOutput2.click();
    await fixture.whenStable();

    const editors = fixture.debugElement.queryAll(By.directive(ContractFieldsEditorComponent));
    editors[0].triggerEventHandler('removeField', 0);
    editors[1].triggerEventHandler('removeField', 0);
    await fixture.whenStable();

    expect(inputFieldset.querySelectorAll('.field-row').length).toBe(1);
    expect(outputFieldset.querySelectorAll('.field-row').length).toBe(1);

    // Envia com payload normalizado e trimado
    (el.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'));
    const req = controller.expectOne('/api/v1/engines');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({
      engineKey: 'elegibilidade-credito',
      name: 'Elegibilidade PF',
      description: null,
      inputFields: [{ name: 'idade', type: 'STRING', required: true, description: null }],
      outputFields: [{ name: 'aprovado', type: 'BOOLEAN', description: 'Resultado final' }],
    });
    req.flush({
      id: 'id-1',
      engineKey: 'elegibilidade-credito',
      name: 'Elegibilidade PF',
      description: null,
      inputFields: [{ name: 'idade', type: 'STRING', required: true, description: null }],
      outputFields: [{ name: 'aprovado', type: 'BOOLEAN', description: 'Resultado final' }],
      latestPublishedVersion: null,
      version: 0,
      createdAt: '2026-11-20T17:15:00Z',
      updatedAt: '2026-11-20T17:15:00Z',
    });
    await Promise.resolve();
    await Promise.resolve();
    await fixture.whenStable();
    expect(navigateSpy).toHaveBeenCalledWith(['/engines', 'elegibilidade-credito']);

    // Limite máximo de 50 campos para entrada e saída
    for (let i = 1; i < 55; i += 1) {
      addInputBtn.click();
      addOutputBtn.click();
    }
    editors[0].triggerEventHandler('addField', undefined);
    editors[1].triggerEventHandler('addField', undefined);
    await fixture.whenStable();
    expect(inputFieldset.querySelectorAll('.field-row').length).toBe(50);
    expect(outputFieldset.querySelectorAll('.field-row').length).toBe(50);
  });

  it('CT-01 / CT-11: deve preservar os dados preenchidos ao receber erro 409 e navegar após sucesso', async () => {
    const fixture = TestBed.createComponent(EngineFormPageComponent);
    await fixture.whenStable();

    const navigateSpy = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    const el = fixture.nativeElement as HTMLElement;

    const setVal = (selector: string, val: string): void => {
      const input = el.querySelector(selector) as HTMLInputElement | HTMLTextAreaElement;
      input.value = val;
      input.dispatchEvent(new Event('input'));
    };

    setVal('#engine-key', 'elegibilidade-credito');
    setVal('#engine-name', 'Elegibilidade de Crédito');
    setVal('#engine-description', 'Avalia crédito');
    setVal('#input-field-0-name', 'idade');
    setVal('#output-field-0-name', 'aprovado');
    await fixture.whenStable();

    (el.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'));

    const failReq = controller.expectOne('/api/v1/engines');
    failReq.flush(
      {
        title: 'Conflito de cadastro de motor',
        status: 409,
        detail: "Já existe um motor cadastrado com o engineKey 'elegibilidade-credito' (RN-001).",
        code: 'RN-001',
        errors: [{ field: 'engineKey', message: 'Duplicado' }],
      },
      { status: 409, statusText: 'Conflict' }
    );
    await Promise.resolve();
    await Promise.resolve();
    await fixture.whenStable();

    expect(el.querySelector('[role="alert"]')?.textContent).toContain('RN-001');
    expect((el.querySelector('#engine-key') as HTMLInputElement).value).toBe('elegibilidade-credito');
    expect((el.querySelector('#engine-name') as HTMLInputElement).value).toBe('Elegibilidade de Crédito');

    (el.querySelector('button[aria-label="Fechar mensagem de erro"]') as HTMLButtonElement).click();
    await fixture.whenStable();
    expect(el.querySelector('[role="alert"]')).toBeNull();

    (el.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'));

    const okReq = controller.expectOne('/api/v1/engines');
    expect(okReq.request.method).toBe('POST');
    expect(okReq.request.body.description).toBe('Avalia crédito');
    okReq.flush({
      id: 'id-1',
      engineKey: 'elegibilidade-credito',
      name: 'Elegibilidade de Crédito',
      description: 'Avalia crédito',
      inputFields: [{ name: 'idade', type: 'STRING', required: true, description: null }],
      outputFields: [{ name: 'aprovado', type: 'BOOLEAN', description: null }],
      latestPublishedVersion: null,
      version: 0,
      createdAt: '2026-11-20T17:15:00Z',
      updatedAt: '2026-11-20T17:15:00Z',
    });
    await Promise.resolve();
    await Promise.resolve();
    await fixture.whenStable();

    expect(navigateSpy).toHaveBeenCalledWith(['/engines', 'elegibilidade-credito']);
  });

  it('CT-12 / CT-03: deve exibir engineKey somente leitura na edição e tratar 404 sem enviar PUT', async () => {
    const missingFixture = TestBed.createComponent(EngineFormPageComponent);
    missingFixture.componentRef.setInput('engineKey', 'motor-ausente');
    missingFixture.detectChanges();

    controller
      .expectOne('/api/v1/engines/motor-ausente')
      .flush(
        { title: 'Não encontrado', status: 404, detail: 'Motor não encontrado.', code: 'ENGINE_NOT_FOUND' },
        { status: 404, statusText: 'Not Found' }
      );
    await Promise.resolve();
    await Promise.resolve();
    await missingFixture.whenStable();

    expect((missingFixture.nativeElement as HTMLElement).querySelector('[role="alert"]')?.textContent).toContain(
      'ENGINE_NOT_FOUND'
    );

    const missingEl = missingFixture.nativeElement as HTMLElement;
    const missingFieldsets = Array.from(missingEl.querySelectorAll('fieldset'));
    (missingFieldsets[0].querySelector('.fields-editor__toolbar button') as HTMLButtonElement).click();
    (missingFieldsets[1].querySelector('.fields-editor__toolbar button') as HTMLButtonElement).click();
    await missingFixture.whenStable();

    const setMissing = (selector: string, val: string): void => {
      const input = missingEl.querySelector(selector) as HTMLInputElement;
      input.value = val;
      input.dispatchEvent(new Event('input'));
    };
    setMissing('#engine-key', 'motor-ausente');
    setMissing('#engine-name', 'Motor Ausente');
    setMissing('#input-field-0-name', 'idade');
    setMissing('#output-field-0-name', 'aprovado');
    (missingEl.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'));
    await missingFixture.whenStable();
    controller.expectNone('/api/v1/engines/motor-ausente');

    // Trocar rota de edição com erro para modo de criação limpa erro anterior e reinicia submitted
    missingFixture.componentRef.setInput('engineKey', undefined);
    await missingFixture.whenStable();
    expect(missingEl.querySelector('[role="alert"]')).toBeNull();
    expect(missingEl.querySelector('#engine-key-error')).toBeNull();

    const fixture = TestBed.createComponent(EngineFormPageComponent);
    fixture.componentRef.setInput('engineKey', 'elegibilidade-credito');
    fixture.detectChanges();

    controller.expectOne('/api/v1/engines/elegibilidade-credito').flush({
      id: 'id-1',
      engineKey: 'elegibilidade-credito',
      name: 'Elegibilidade de Crédito',
      description: null,
      inputFields: [{ name: 'idade', type: 'NUMBER', required: false, description: null }],
      outputFields: [{ name: 'aprovado', type: 'BOOLEAN', description: null }],
      latestPublishedVersion: null,
      version: 2,
      createdAt: '2026-11-20T17:15:00Z',
      updatedAt: '2026-11-20T17:15:00Z',
    });
    await Promise.resolve();
    await Promise.resolve();
    await fixture.whenStable();

    const navigateSpy = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    const el = fixture.nativeElement as HTMLElement;
    const keyInput = el.querySelector('#engine-key') as HTMLInputElement;
    expect(keyInput.readOnly).toBe(true);
    expect(keyInput.getAttribute('aria-readonly')).toBe('true');
    expect((el.querySelector('#engine-description') as HTMLTextAreaElement).value).toBe('');

    const nameInput = el.querySelector('#engine-name') as HTMLInputElement;
    nameInput.value = 'Elegibilidade PF';
    nameInput.dispatchEvent(new Event('input'));
    await fixture.whenStable();

    (el.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'));

    const putReq = controller.expectOne('/api/v1/engines/elegibilidade-credito');
    expect(putReq.request.method).toBe('PUT');
    expect(putReq.request.body.version).toBe(2);
    expect(putReq.request.body.name).toBe('Elegibilidade PF');
    expect(putReq.request.body.description).toBeNull();
    putReq.flush({
      id: 'id-1',
      engineKey: 'elegibilidade-credito',
      name: 'Elegibilidade PF',
      description: null,
      inputFields: [{ name: 'idade', type: 'NUMBER', required: false, description: null }],
      outputFields: [{ name: 'aprovado', type: 'BOOLEAN', description: null }],
      latestPublishedVersion: null,
      version: 3,
      createdAt: '2026-11-20T17:15:00Z',
      updatedAt: '2026-11-20T18:00:00Z',
    });
    await Promise.resolve();
    await Promise.resolve();
    await fixture.whenStable();

    expect(navigateSpy).toHaveBeenCalledWith(['/engines', 'elegibilidade-credito']);
  });
});
