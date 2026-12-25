import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { KieEngineFormPageComponent } from './kie-engine-form.page';

describe('KieEngineFormPageComponent', () => {
  let controller: HttpTestingController;
  let router: Router;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [KieEngineFormPageComponent],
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

  it('CT-03 / CT-07: deve validar obrigatoriedade, kebab-case, URI de namespace e limites trimados', async () => {
    const fixture = TestBed.createComponent(KieEngineFormPageComponent);
    await fixture.whenStable();

    const el = fixture.nativeElement as HTMLElement;
    const setVal = (selector: string, val: string): HTMLInputElement | HTMLTextAreaElement => {
      const input = el.querySelector(selector) as HTMLInputElement | HTMLTextAreaElement;
      input.value = val;
      input.dispatchEvent(new Event('input'));
      return input;
    };

    const keyInput = el.querySelector('#kie-engine-key') as HTMLInputElement;
    const nameInput = el.querySelector('#kie-engine-name') as HTMLInputElement;
    const nsInput = el.querySelector('#kie-model-namespace') as HTMLInputElement;
    const modelInput = el.querySelector('#kie-model-name') as HTMLInputElement;
    const descInput = el.querySelector('#kie-engine-description') as HTMLTextAreaElement;

    expect(el.querySelector('#kie-engine-key-error')).toBeNull();
    expect(keyInput.getAttribute('aria-invalid')).toBe('false');

    setVal('#kie-engine-key', '   ');
    setVal('#kie-engine-name', '   ');
    setVal('#kie-model-namespace', '   ');
    setVal('#kie-model-name', '   ');
    keyInput.dispatchEvent(new Event('blur'));
    nameInput.dispatchEvent(new Event('blur'));
    nsInput.dispatchEvent(new Event('blur'));
    modelInput.dispatchEvent(new Event('blur'));
    await fixture.whenStable();

    expect(el.querySelector('#kie-engine-key-error')?.textContent?.trim()).toBe('engineKey é obrigatório (RN-001).');
    expect(el.querySelector('#kie-engine-name-error')?.textContent?.trim()).toBe('Nome do motor DMN é obrigatório.');
    expect(el.querySelector('#kie-model-namespace-error')?.textContent?.trim()).toBe(
      'Namespace do modelo DMN é obrigatório.'
    );
    expect(el.querySelector('#kie-model-name-error')?.textContent?.trim()).toBe('Nome do modelo DMN é obrigatório.');

    setVal('#kie-engine-key', 'ab');
    setVal('#kie-engine-name', 'xy');
    setVal('#kie-model-namespace', 'https://example.org/' + 'a'.repeat(250));
    setVal('#kie-model-name', 'm'.repeat(121));
    setVal('#kie-engine-description', 'd'.repeat(501));
    descInput.dispatchEvent(new Event('blur'));
    await fixture.whenStable();

    expect(el.querySelector('#kie-engine-key-error')?.textContent?.trim()).toBe(
      'engineKey deve possuir entre 3 e 64 caracteres (RN-001).'
    );
    expect(el.querySelector('#kie-engine-name-error')?.textContent?.trim()).toBe(
      'Nome do motor DMN deve possuir entre 3 e 100 caracteres.'
    );
    expect(el.querySelector('#kie-model-namespace-error')?.textContent?.trim()).toBe(
      'Namespace do modelo DMN não pode exceder 255 caracteres.'
    );
    expect(el.querySelector('#kie-model-name-error')?.textContent?.trim()).toBe(
      'Nome do modelo DMN deve possuir entre 1 e 120 caracteres.'
    );
    expect(el.querySelector('#kie-engine-desc-error')?.textContent?.trim()).toBe(
      'Descrição não pode exceder 500 caracteres.'
    );

    setVal('#kie-engine-key', 'Credito_DMN');
    setVal('#kie-engine-name', 'Crédito DMN');
    setVal('#kie-model-namespace', 'ftp://invalido');
    setVal('#kie-model-name', 'CreditoPF');
    setVal('#kie-engine-description', '   ');
    (el.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'));
    await fixture.whenStable();

    controller.expectNone('/api/v1/kie-engines');
    expect(el.querySelector('#kie-engine-key-error')?.textContent).toContain('kebab-case');
    expect(el.querySelector('#kie-model-namespace-error')?.textContent).toContain('http://, https:// ou urn:');
  });

  it('CT-02 / CT-03: deve preservar formulário no erro 409 e cadastrar motor DMN com dados trimados', async () => {
    const fixture = TestBed.createComponent(KieEngineFormPageComponent);
    await fixture.whenStable();

    const navigateSpy = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    const el = fixture.nativeElement as HTMLElement;
    const setVal = (selector: string, val: string): void => {
      const input = el.querySelector(selector) as HTMLInputElement | HTMLTextAreaElement;
      input.value = val;
      input.dispatchEvent(new Event('input'));
    };

    setVal('#kie-engine-key', '  credito-dmn  ');
    setVal('#kie-engine-name', '  Avaliação de Crédito DMN  ');
    setVal('#kie-model-namespace', '  https://plataforma-decisao.local/dmn/credito-dmn  ');
    setVal('#kie-model-name', '  CreditoPF  ');
    setVal('#kie-engine-description', '   ');
    await fixture.whenStable();

    (el.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'));
    const failReq = controller.expectOne('/api/v1/kie-engines');
    expect(failReq.request.body).toEqual({
      engineKey: 'credito-dmn',
      name: 'Avaliação de Crédito DMN',
      description: null,
      modelNamespace: 'https://plataforma-decisao.local/dmn/credito-dmn',
      modelName: 'CreditoPF',
    });
    failReq.flush(
      {
        title: 'Conflito',
        status: 409,
        detail: "Já existe um motor DMN (KIE) cadastrado com o engineKey 'credito-dmn'.",
        code: 'KIE_ENGINE_ALREADY_EXISTS',
      },
      { status: 409, statusText: 'Conflict' }
    );
    await Promise.resolve();
    await Promise.resolve();
    await fixture.whenStable();

    expect(el.querySelector('[role="alert"]')?.textContent).toContain('KIE_ENGINE_ALREADY_EXISTS');
    expect((el.querySelector('#kie-engine-key') as HTMLInputElement).value.trim()).toBe('credito-dmn');

    (el.querySelector('button[aria-label="Fechar mensagem de erro"]') as HTMLButtonElement).click();
    await fixture.whenStable();
    expect(el.querySelector('[role="alert"]')).toBeNull();

    setVal('#kie-engine-description', ' Descrição válida ');
    (el.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'));

    const okReq = controller.expectOne('/api/v1/kie-engines');
    expect(okReq.request.body.description).toBe('Descrição válida');
    okReq.flush({
      id: 'kie-1',
      engineKey: 'credito-dmn',
      engineType: 'APACHE_KIE_DMN',
      name: 'Avaliação de Crédito DMN',
      description: 'Descrição válida',
      modelNamespace: 'https://plataforma-decisao.local/dmn/credito-dmn',
      modelName: 'CreditoPF',
      latestPublishedVersion: null,
      version: 0,
      createdAt: '2026-11-21T19:00:00Z',
      updatedAt: '2026-11-21T19:00:00Z',
    });
    await Promise.resolve();
    await Promise.resolve();
    await fixture.whenStable();

    expect(navigateSpy).toHaveBeenCalledWith(['/kie-engines', 'credito-dmn']);
  });

  it('CT-06: deve exibir engineKey somente leitura na edição, tratar 404 sem enviar PUT e atualizar metadados', async () => {
    const missingFixture = TestBed.createComponent(KieEngineFormPageComponent);
    missingFixture.componentRef.setInput('engineKey', 'ausente-dmn');
    missingFixture.detectChanges();

    controller.expectOne('/api/v1/kie-engines/ausente-dmn').flush(
      { title: 'Não encontrado', status: 404, detail: 'Ausente', code: 'KIE_ENGINE_NOT_FOUND' },
      { status: 404, statusText: 'Not Found' }
    );
    await Promise.resolve();
    await Promise.resolve();
    await missingFixture.whenStable();

    const missingEl = missingFixture.nativeElement as HTMLElement;
    expect(missingEl.querySelector('[role="alert"]')?.textContent).toContain('KIE_ENGINE_NOT_FOUND');

    const setMissing = (selector: string, val: string): void => {
      const input = missingEl.querySelector(selector) as HTMLInputElement;
      input.value = val;
      input.dispatchEvent(new Event('input'));
    };
    setMissing('#kie-engine-key', 'ausente-dmn');
    setMissing('#kie-engine-name', 'Ausente');
    setMissing('#kie-model-namespace', 'urn:dmn:ausente');
    setMissing('#kie-model-name', 'Ausente');
    (missingEl.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'));
    await missingFixture.whenStable();
    controller.expectNone('/api/v1/kie-engines/ausente-dmn');

    const fixture = TestBed.createComponent(KieEngineFormPageComponent);
    fixture.componentRef.setInput('engineKey', 'credito-dmn');
    fixture.detectChanges();

    controller.expectOne('/api/v1/kie-engines/credito-dmn').flush({
      id: 'kie-1',
      engineKey: 'credito-dmn',
      engineType: 'APACHE_KIE_DMN',
      name: 'Avaliação de Crédito DMN',
      description: null,
      modelNamespace: 'https://plataforma-decisao.local/dmn/credito-dmn',
      modelName: 'CreditoPF',
      latestPublishedVersion: null,
      version: 2,
      createdAt: '2026-11-21T19:00:00Z',
      updatedAt: '2026-11-21T19:00:00Z',
    });
    await Promise.resolve();
    await Promise.resolve();
    await fixture.whenStable();

    const navigateSpy = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    const el = fixture.nativeElement as HTMLElement;
    const keyInput = el.querySelector('#kie-engine-key') as HTMLInputElement;
    expect(keyInput.readOnly).toBe(true);
    expect(keyInput.getAttribute('aria-readonly')).toBe('true');

    const nameInput = el.querySelector('#kie-engine-name') as HTMLInputElement;
    nameInput.value = 'Crédito DMN Atualizado';
    nameInput.dispatchEvent(new Event('input'));
    await fixture.whenStable();

    (el.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'));
    const putReq = controller.expectOne('/api/v1/kie-engines/credito-dmn');
    expect(putReq.request.method).toBe('PUT');
    expect(putReq.request.body).toEqual({
      name: 'Crédito DMN Atualizado',
      description: null,
      modelNamespace: 'https://plataforma-decisao.local/dmn/credito-dmn',
      modelName: 'CreditoPF',
      version: 2,
      staticAnalysisPolicy: { blockOnErrors: false },
      regressionGatePolicy: { enabled: false },
      governancePolicy: { fourEyesRequired: false },
      auditPolicy: {
        enabled: true,
        retentionDays: 90,
        maskingMode: 'REDACT',
        maskedFields: [],
        sampleRate: 1,
      },
    });
    putReq.flush({
      id: 'kie-1',
      engineKey: 'credito-dmn',
      engineType: 'APACHE_KIE_DMN',
      name: 'Crédito DMN Atualizado',
      description: null,
      modelNamespace: 'https://plataforma-decisao.local/dmn/credito-dmn',
      modelName: 'CreditoPF',
      latestPublishedVersion: null,
      version: 3,
      createdAt: '2026-11-21T19:00:00Z',
      updatedAt: '2026-11-21T20:00:00Z',
    });
    await Promise.resolve();
    await Promise.resolve();
    await fixture.whenStable();

    expect(navigateSpy).toHaveBeenCalledWith(['/kie-engines', 'credito-dmn']);
  });
});
