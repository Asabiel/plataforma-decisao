import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { KieEngineDetailPageComponent } from './kie-engine-detail.page';

describe('KieEngineDetailPageComponent', () => {
  let controller: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [KieEngineDetailPageComponent],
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

  it('CT-05: deve exibir detalhes do motor DMN, namespace, modelo e versão', async () => {
    const fixture = TestBed.createComponent(KieEngineDetailPageComponent);
    fixture.componentRef.setInput('engineKey', 'credito-dmn');
    fixture.detectChanges();

    controller.expectOne('/api/v1/kie-engines/credito-dmn').flush({
      id: 'kie-1',
      engineKey: 'credito-dmn',
      engineType: 'APACHE_KIE_DMN',
      name: 'Avaliação de Crédito DMN',
      description: 'Motor DMN de crédito PF.',
      modelNamespace: 'https://plataforma-decisao.local/dmn/credito-dmn',
      modelName: 'CreditoPF',
      latestPublishedVersion: 1,
      version: 2,
      createdAt: '2026-11-21T19:00:00Z',
      updatedAt: '2026-11-21T19:30:00Z',
    });
    await Promise.resolve();
    await Promise.resolve();
    await fixture.whenStable();

    controller.expectOne('/api/v1/kie-engines/credito-dmn/draft').flush({
      id: 'draft-1',
      engineKey: 'credito-dmn',
      dmnXml: '<definitions name="CreditoPF"><decision name="Elegibilidade"/></definitions>',
      modelSummary: {
        modelNamespace: 'https://plataforma-decisao.local/dmn/credito-dmn',
        modelName: 'CreditoPF',
        decisionNames: ['Elegibilidade'],
        inputDataNames: ['score'],
      },
      xmlSizeBytes: 1024,
      basedOnVersion: null,
      version: 2,
      updatedBy: 'ana',
      createdAt: '2026-11-21T19:30:00Z',
      updatedAt: '2026-11-21T19:35:00Z',
    });
    await Promise.resolve();
    await Promise.resolve();
    await fixture.whenStable();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('Avaliação de Crédito DMN');
    expect(el.textContent).toContain('APACHE_KIE_DMN');
    expect(el.textContent).toContain('CreditoPF');
    expect(el.textContent).toContain('https://plataforma-decisao.local/dmn/credito-dmn');
    expect(el.textContent).toContain('v1');
    expect(el.textContent).toContain('Elegibilidade');
    expect(el.textContent).toContain('score');
    expect(el.textContent).toContain('1.0 KB (1024 bytes)');
    expect(el.textContent).toContain('Abrir no Editor DMN');
    expect(el.querySelector('a[href="/kie-engines/credito-dmn/edit"]')).not.toBeNull();
    expect(el.querySelector('a[href="/kie-engines/credito-dmn/editor"]')).not.toBeNull();
    expect(el.querySelector('a[href="/kie-engines/credito-dmn/sandbox"]')).not.toBeNull();
  });

  it('deve exibir estado sem versão publicada e tratar 404 com ProblemDetail', async () => {
    const fixture = TestBed.createComponent(KieEngineDetailPageComponent);
    fixture.componentRef.setInput('engineKey', 'ausente-dmn');
    fixture.detectChanges();

    controller.expectOne('/api/v1/kie-engines/ausente-dmn').flush(
      {
        title: 'Motor DMN não encontrado',
        status: 404,
        detail: "Motor DMN 'ausente-dmn' não encontrado.",
        code: 'KIE_ENGINE_NOT_FOUND',
      },
      { status: 404, statusText: 'Not Found' }
    );
    await Promise.resolve();
    await Promise.resolve();
    await fixture.whenStable();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('[role="alert"]')?.textContent).toContain('KIE_ENGINE_NOT_FOUND');

    fixture.componentRef.setInput('engineKey', 'novo-dmn');
    fixture.detectChanges();
    controller.expectOne('/api/v1/kie-engines/novo-dmn').flush({
      id: 'kie-2',
      engineKey: 'novo-dmn',
      engineType: 'APACHE_KIE_DMN',
      name: 'Novo DMN',
      description: null,
      modelNamespace: 'urn:dmn:novo',
      modelName: 'NovoModelo',
      latestPublishedVersion: null,
      version: 0,
      createdAt: '2026-11-21T19:00:00Z',
      updatedAt: '2026-11-21T19:00:00Z',
    });
    await Promise.resolve();
    await Promise.resolve();
    await fixture.whenStable();

    controller
      .expectOne('/api/v1/kie-engines/novo-dmn/draft')
      .flush(
        {
          title: 'Rascunho DMN não encontrado',
          status: 404,
          detail: 'Sem rascunho.',
          code: 'KIE_DRAFT_NOT_FOUND',
        },
        { status: 404, statusText: 'Not Found' }
      );
    await Promise.resolve();
    await Promise.resolve();
    await fixture.whenStable();

    expect(el.textContent).toContain('Nenhuma versão publicada');
    expect(el.textContent).toContain('Nenhum rascunho DMN salvo ainda');
    expect(el.textContent).toContain('Criar modelo no Editor DMN');
  });
});
