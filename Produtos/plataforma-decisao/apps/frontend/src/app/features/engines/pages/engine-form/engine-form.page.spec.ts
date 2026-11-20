import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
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

  it('CT-04: deve bloquear envio com engineKey inválido exibindo mensagem acessível', async () => {
    const fixture = TestBed.createComponent(EngineFormPageComponent);
    await fixture.whenStable();

    const el = fixture.nativeElement as HTMLElement;
    const keyInput = el.querySelector('#engine-key') as HTMLInputElement;
    const nameInput = el.querySelector('#engine-name') as HTMLInputElement;
    keyInput.value = 'Motor_Invalido';
    keyInput.dispatchEvent(new Event('input'));
    nameInput.value = 'Motor Teste';
    nameInput.dispatchEvent(new Event('input'));

    (el.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'));
    await fixture.whenStable();

    controller.expectNone('/api/v1/engines');
    expect(keyInput.getAttribute('aria-invalid')).toBe('true');
    expect(el.querySelector('#engine-key-error')?.textContent).toContain('kebab-case');
  });

  it('CT-01 / CT-11: deve preservar os dados preenchidos ao receber erro 409 e navegar após sucesso', async () => {
    const fixture = TestBed.createComponent(EngineFormPageComponent);
    await fixture.whenStable();

    const navigateSpy = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    const el = fixture.nativeElement as HTMLElement;

    const setVal = (selector: string, val: string): void => {
      const input = el.querySelector(selector) as HTMLInputElement;
      input.value = val;
      input.dispatchEvent(new Event('input'));
    };

    setVal('#engine-key', 'elegibilidade-credito');
    setVal('#engine-name', 'Elegibilidade de Crédito');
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

    (el.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'));

    const okReq = controller.expectOne('/api/v1/engines');
    expect(okReq.request.method).toBe('POST');
    okReq.flush({
      id: 'id-1',
      engineKey: 'elegibilidade-credito',
      name: 'Elegibilidade de Crédito',
      description: null,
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

  it('CT-12 / CT-03: deve exibir engineKey somente leitura na edição e enviar PUT com version otimista', async () => {
    const fixture = TestBed.createComponent(EngineFormPageComponent);
    fixture.componentRef.setInput('engineKey', 'elegibilidade-credito');
    fixture.detectChanges();

    controller.expectOne('/api/v1/engines/elegibilidade-credito').flush({
      id: 'id-1',
      engineKey: 'elegibilidade-credito',
      name: 'Elegibilidade de Crédito',
      description: 'Desc inicial',
      inputFields: [{ name: 'idade', type: 'NUMBER', required: true, description: null }],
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

    const nameInput = el.querySelector('#engine-name') as HTMLInputElement;
    nameInput.value = 'Elegibilidade PF';
    nameInput.dispatchEvent(new Event('input'));
    await fixture.whenStable();

    (el.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'));

    const putReq = controller.expectOne('/api/v1/engines/elegibilidade-credito');
    expect(putReq.request.method).toBe('PUT');
    expect(putReq.request.body.version).toBe(2);
    expect(putReq.request.body.name).toBe('Elegibilidade PF');
    putReq.flush({
      id: 'id-1',
      engineKey: 'elegibilidade-credito',
      name: 'Elegibilidade PF',
      description: 'Desc inicial',
      inputFields: [{ name: 'idade', type: 'NUMBER', required: true, description: null }],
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
