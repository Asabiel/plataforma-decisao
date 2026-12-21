import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { DmnEditorLoaderService, StandaloneDmnEditorHandle } from '../../data/dmn-editor-loader.service';
import { KieVersionsHistoryPageComponent } from './kie-versions-history.page';

describe('KieVersionsHistoryPageComponent', () => {
  let fixture: ComponentFixture<KieVersionsHistoryPageComponent>;
  let controller: HttpTestingController;
  let loaderMock: { openEditor: ReturnType<typeof vi.fn> };

  const sampleEngine = (latestPublishedVersion: number | null = null) => ({
    id: 'kie-1',
    engineKey: 'credito-dmn',
    engineType: 'APACHE_KIE_DMN',
    name: 'Crédito DMN',
    description: null,
    modelNamespace: 'https://plataforma-decisao.local/dmn/credito-dmn',
    modelName: 'CreditoPF',
    latestPublishedVersion,
    version: 0,
    createdAt: '2026-11-22T10:00:00Z',
    updatedAt: '2026-11-22T10:00:00Z',
  });

  const sampleDraft = (version = 0) => ({
    id: 'draft-1',
    engineKey: 'credito-dmn',
    dmnXml: '<definitions name="CreditoPF"><decision name="Classificacao"/></definitions>',
    modelSummary: {
      modelNamespace: 'https://plataforma-decisao.local/dmn/credito-dmn',
      modelName: 'CreditoPF',
      decisionNames: ['Classificacao'],
      inputDataNames: ['score'],
    },
    xmlSizeBytes: 512,
    basedOnVersion: null,
    version,
    updatedBy: 'ana',
    createdAt: '2026-11-22T10:00:00Z',
    updatedAt: '2026-11-22T10:05:00Z',
  });

  const sampleVersionSummary = (versionNumber: number) => ({
    snapshotId: `snap-${versionNumber}`,
    engineKey: 'credito-dmn',
    versionNumber,
    modelNamespace: 'https://plataforma-decisao.local/dmn/credito-dmn',
    modelName: 'CreditoPF',
    decisionCount: 1,
    xmlSizeBytes: 512,
    checksumSha256: 'a'.repeat(64),
    releaseNotes: 'Publicação inicial',
    publishedBy: 'ana',
    publishedAt: '2026-11-22T11:00:00Z',
    dispatchStatus: 'SENT',
    publishedToKafkaAt: '2026-11-22T11:00:01Z',
  });

  const flushMicrotasks = async (cycles = 6): Promise<void> => {
    for (let i = 0; i < cycles; i++) {
      await Promise.resolve();
    }
  };

  beforeEach(async () => {
    const handleMock: StandaloneDmnEditorHandle = {
      getContent: vi.fn().mockResolvedValue('<definitions/>'),
      setContent: vi.fn().mockResolvedValue(undefined),
      subscribeToContentChanges: vi.fn((cb) => cb),
      unsubscribeToContentChanges: vi.fn(),
      markAsSaved: vi.fn(),
      close: vi.fn(),
    };
    loaderMock = { openEditor: vi.fn(async () => handleMock) };

    await TestBed.configureTestingModule({
      imports: [KieVersionsHistoryPageComponent],
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: DmnEditorLoaderService, useValue: loaderMock },
      ],
    }).compileComponents();

    controller = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(KieVersionsHistoryPageComponent);
    fixture.componentRef.setInput('engineKey', 'credito-dmn');
  });

  afterEach(() => {
    controller.verify();
  });

  it('deve controlar loading inicial, dialog com erro/sucesso, paginação Anterior/Próxima, drawer e troca de engineKey', async () => {
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;

    // Enquanto carrega, botão de publicação do header permanece desabilitado
    const headerPubDuringLoad = Array.from(el.querySelectorAll<HTMLButtonElement>('header button')).find((b) =>
      b.textContent?.includes('Publicar nova versão')
    )!;
    expect(headerPubDuringLoad.disabled).toBe(true);
    expect(el.textContent).toContain('Carregando histórico de versões DMN');

    controller.expectOne('/api/v1/kie-engines/credito-dmn').flush(sampleEngine(null));
    controller.expectOne('/api/v1/kie-engines/credito-dmn/draft').flush(sampleDraft(0));
    controller
      .expectOne('/api/v1/kie-engines/credito-dmn/versions?page=0&size=20')
      .flush({ items: [], page: 0, size: 20, totalElements: 0, totalPages: 0 });
    await flushMicrotasks();
    fixture.detectChanges();

    expect(headerPubDuringLoad.disabled).toBe(false);
    expect(el.textContent).toContain('Nenhuma versão DMN publicada ainda');

    // Abre modal pelo botão Publicar v1
    const pubBtn = Array.from(el.querySelectorAll<HTMLButtonElement>('button')).find((b) =>
      b.textContent?.includes('Publicar v1')
    )!;
    pubBtn.click();
    fixture.detectChanges();
    expect(el.querySelector('[role="dialog"]')).not.toBeNull();

    // Tenta publicar e recebe 409: mantém modal aberto com ProblemDetail
    const confirmBtn = Array.from(el.querySelectorAll<HTMLButtonElement>('button')).find((b) =>
      b.textContent?.includes('Confirmar publicação')
    )!;
    confirmBtn.click();
    controller.expectOne('/api/v1/kie-engines/credito-dmn/publish').flush(
      { title: 'Conflito', status: 409, detail: 'Rascunho desatualizado', code: 'KIE_DRAFT_CONCURRENCY_CONFLICT' },
      { status: 409, statusText: 'Conflict' }
    );
    await flushMicrotasks();
    fixture.detectChanges();
    expect(el.querySelector('[role="dialog"]')).not.toBeNull();
    expect(el.querySelector('[role="dialog"] app-problem-detail-alert')?.textContent).toContain(
      'KIE_DRAFT_CONCURRENCY_CONFLICT'
    );

    // Fecha modal (limpa publishError) e reabre
    const cancelBtn = Array.from(el.querySelectorAll<HTMLButtonElement>('button')).find((b) =>
      b.textContent?.includes('Cancelar')
    )!;
    cancelBtn.click();
    fixture.detectChanges();
    expect(el.querySelector('[role="dialog"]')).toBeNull();

    headerPubDuringLoad.click();
    fixture.detectChanges();
    expect(el.querySelector('[role="dialog"] app-problem-detail-alert')?.textContent?.trim() ?? '').toBe('');

    // Publica com sucesso -> fecha modal e exibe banner + tabela
    const confirmRetryBtn = Array.from(el.querySelectorAll<HTMLButtonElement>('button')).find((b) =>
      b.textContent?.includes('Confirmar publicação')
    )!;
    confirmRetryBtn.click();

    const snapPayload = {
      snapshotId: 'snap-1',
      engineKey: 'credito-dmn',
      versionNumber: 1,
      dmnXml: '<definitions name="CreditoPF"/>',
      modelSummary: {
        modelNamespace: 'https://plataforma-decisao.local/dmn/credito-dmn',
        modelName: 'CreditoPF',
        decisionNames: ['Classificacao'],
        inputDataNames: ['score'],
      },
      xmlSizeBytes: 512,
      checksumSha256: 'a'.repeat(64),
      releaseNotes: 'Publicação inicial',
      publishedBy: 'ana',
      publishedAt: '2026-11-22T11:00:00Z',
      publicationDispatch: {
        eventId: 'evt-1',
        status: 'SENT',
        attempts: 1,
        lastAttemptAt: '2026-11-22T11:00:01Z',
        publishedToKafkaAt: '2026-11-22T11:00:01Z',
        lastError: null,
      },
    };
    controller.expectOne('/api/v1/kie-engines/credito-dmn/publish').flush(snapPayload, { status: 201, statusText: 'Created' });
    await flushMicrotasks();

    controller.expectOne('/api/v1/kie-engines/credito-dmn').flush(sampleEngine(1));
    controller.expectOne('/api/v1/kie-engines/credito-dmn/draft').flush(sampleDraft(0));
    controller
      .expectOne('/api/v1/kie-engines/credito-dmn/versions?page=0&size=20')
      .flush({ items: [sampleVersionSummary(1)], page: 0, size: 20, totalElements: 21, totalPages: 2 });
    await flushMicrotasks();
    controller.expectOne('/api/v1/kie-engines/credito-dmn').flush(sampleEngine(1));
    await flushMicrotasks();
    fixture.detectChanges();

    expect(el.querySelector('app-kie-publish-version-dialog [role="dialog"]')).toBeNull();
    expect(el.textContent).toContain('Snapshot DMN v1 publicado com sucesso');
    expect(el.querySelector('.active-indicator')?.textContent).toContain('v1');

    // Paginação Próxima e Anterior
    const nextBtn = Array.from(el.querySelectorAll<HTMLButtonElement>('nav.pagination button')).find((b) =>
      b.textContent?.includes('Próxima')
    )!;
    nextBtn.click();
    controller
      .expectOne('/api/v1/kie-engines/credito-dmn/versions?page=1&size=20')
      .flush({ items: [sampleVersionSummary(1)], page: 1, size: 20, totalElements: 21, totalPages: 2 });
    await flushMicrotasks();
    fixture.detectChanges();
    expect(el.textContent).toContain('Página 2 de 2');

    const prevBtn = Array.from(el.querySelectorAll<HTMLButtonElement>('nav.pagination button')).find((b) =>
      b.textContent?.includes('Anterior')
    )!;
    prevBtn.click();
    controller
      .expectOne('/api/v1/kie-engines/credito-dmn/versions?page=0&size=20')
      .flush({ items: [sampleVersionSummary(1)], page: 0, size: 20, totalElements: 21, totalPages: 2 });
    await flushMicrotasks();
    fixture.detectChanges();
    expect(el.textContent).toContain('Página 1 de 2');

    // Inspeciona snapshot e fecha via botão do drawer
    const viewBtn = Array.from(el.querySelectorAll<HTMLButtonElement>('button')).find((b) =>
      b.textContent?.includes('Visualizar snapshot')
    )!;
    viewBtn.click();
    controller.expectOne('/api/v1/kie-engines/credito-dmn/versions/1').flush(snapPayload);
    await flushMicrotasks();
    fixture.detectChanges();
    expect(el.querySelector('app-kie-version-snapshot-drawer [role="dialog"]')).not.toBeNull();

    el.querySelector<HTMLButtonElement>('button[aria-label="Fechar visualização de snapshot DMN"]')!.click();
    fixture.detectChanges();
    expect(el.querySelector('app-kie-version-snapshot-drawer [role="dialog"]')).toBeNull();

    // Troca engineKey para '' -> reseta sem requisições; troca para 'outro-dmn' -> recarrega contexto
    fixture.componentRef.setInput('engineKey', '');
    fixture.detectChanges();
    expect(headerPubDuringLoad.disabled).toBe(true);

    fixture.componentRef.setInput('engineKey', 'outro-dmn');
    fixture.detectChanges();
    controller.expectOne('/api/v1/kie-engines/outro-dmn').flush({ ...sampleEngine(null), engineKey: 'outro-dmn', name: 'Outro DMN' });
    controller.expectOne('/api/v1/kie-engines/outro-dmn/draft').flush(
      { title: 'Sem draft', status: 404, detail: 'Sem draft', code: 'KIE_DRAFT_NOT_FOUND' },
      { status: 404, statusText: 'Not Found' }
    );
    controller
      .expectOne('/api/v1/kie-engines/outro-dmn/versions?page=0&size=20')
      .flush({ items: [], page: 0, size: 20, totalElements: 0, totalPages: 0 });
    await flushMicrotasks();
    fixture.detectChanges();
    expect(el.textContent).toContain('Outro DMN');
  });
});
