import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { DmnEditorLoaderService, StandaloneDmnEditorHandle } from '../../data/dmn-editor-loader.service';
import { KieDmnDraftStore } from '../../data/kie-dmn-draft.store';
import { KIE_DMN_MAX_BYTES, KieDmnDraftResponse } from '../../models/kie-dmn-draft.model';
import { KieEngineResponse } from '../../models/kie-engine.model';
import { KieDmnEditorPageComponent } from './kie-dmn-editor.page';

describe('KieDmnEditorPageComponent', () => {
  let controller: HttpTestingController;
  let store: KieDmnDraftStore;
  let capturedOnError: (() => unknown) | undefined;
  let capturedChangeCb: ((isDirty: boolean) => void) | null = null;
  let editorCurrentXml = '<definitions/>';
  let handleMock: {
    getContent: ReturnType<typeof vi.fn>;
    setContent: ReturnType<typeof vi.fn>;
    subscribeToContentChanges: ReturnType<typeof vi.fn>;
    unsubscribeToContentChanges: ReturnType<typeof vi.fn>;
    markAsSaved: ReturnType<typeof vi.fn>;
    close: ReturnType<typeof vi.fn>;
  };
  let loaderMock: { openEditor: ReturnType<typeof vi.fn> };

  const sampleEngine: KieEngineResponse = {
    id: 'kie-1',
    engineKey: 'credito-dmn',
    engineType: 'APACHE_KIE_DMN',
    name: 'Avaliação de Crédito DMN',
    description: null,
    modelNamespace: 'https://plataforma-decisao.local/dmn/credito-dmn',
    modelName: 'CreditoPF',
    latestPublishedVersion: null,
    version: 0,
    createdAt: '2026-11-21T19:00:00Z',
    updatedAt: '2026-11-21T19:00:00Z',
  };

  const sampleSavedDraft: KieDmnDraftResponse = {
    id: 'draft-1',
    engineKey: 'credito-dmn',
    dmnXml: '<definitions id="saved" name="CreditoPF"><decision id="d1" name="Resultado"/></definitions>',
    modelSummary: {
      modelNamespace: sampleEngine.modelNamespace,
      modelName: 'CreditoPF',
      decisionNames: ['Resultado'],
      inputDataNames: ['score'],
    },
    xmlSizeBytes: 86,
    basedOnVersion: null,
    version: 0,
    updatedBy: 'ana',
    createdAt: '2026-11-21T22:00:00Z',
    updatedAt: '2026-11-21T22:00:00Z',
  };

  const flushMicrotasks = async (): Promise<void> => {
    await Promise.resolve();
    await Promise.resolve();
    await Promise.resolve();
  };

  const createAndLoadEditor = async (
    initialDraftResponse: { status: number; body: KieDmnDraftResponse | Record<string, unknown> }
  ): Promise<ComponentFixture<KieDmnEditorPageComponent>> => {
    const fixture = TestBed.createComponent(KieDmnEditorPageComponent);
    fixture.componentRef.setInput('engineKey', 'credito-dmn');
    fixture.detectChanges();

    controller.expectOne('/api/v1/kie-engines/credito-dmn').flush(sampleEngine);
    await flushMicrotasks();

    const draftReq = controller.expectOne('/api/v1/kie-engines/credito-dmn/draft');
    if (initialDraftResponse.status >= 400) {
      draftReq.flush(initialDraftResponse.body, {
        status: initialDraftResponse.status,
        statusText: 'Not Found',
      });
    } else {
      draftReq.flush(initialDraftResponse.body);
    }

    await flushMicrotasks();
    fixture.detectChanges();
    await flushMicrotasks();
    fixture.detectChanges();
    return fixture;
  };

  beforeEach(async () => {
    capturedOnError = undefined;
    capturedChangeCb = null;
    editorCurrentXml = '<definitions/>';

    handleMock = {
      getContent: vi.fn(async () => editorCurrentXml),
      setContent: vi.fn(async (_path: string, content: string) => {
        editorCurrentXml = content;
      }),
      subscribeToContentChanges: vi.fn((cb: (isDirty: boolean) => void) => {
        capturedChangeCb = cb;
        return cb;
      }),
      unsubscribeToContentChanges: vi.fn(),
      markAsSaved: vi.fn(),
      close: vi.fn(),
    };

    loaderMock = {
      openEditor: vi.fn(
        async (options: {
          initialXml: string;
          onError?: () => unknown;
        }): Promise<StandaloneDmnEditorHandle> => {
          editorCurrentXml = options.initialXml;
          capturedOnError = options.onError;
          return handleMock as unknown as StandaloneDmnEditorHandle;
        }
      ),
    };

    await TestBed.configureTestingModule({
      imports: [KieDmnEditorPageComponent],
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: DmnEditorLoaderService, useValue: loaderMock },
      ],
    }).compileComponents();

    controller = TestBed.inject(HttpTestingController);
    store = TestBed.inject(KieDmnDraftStore);
  });

  afterEach(() => {
    controller.verify();
    vi.restoreAllMocks();
  });

  it('deve exibir estado vazio quando 404, limpar erros prévios e inicializar modelo DMN base no editor visual', async () => {
    store.setClientError({ type: 'about:blank', title: 'Erro antigo', status: 400, detail: 'Antigo' });
    const fixture = await createAndLoadEditor({
      status: 404,
      body: { title: 'Ausente', status: 404, detail: 'Sem rascunho', code: 'KIE_DRAFT_NOT_FOUND' },
    });

    const host = fixture.nativeElement as HTMLElement;
    expect(store.error()).toBeNull();
    expect(host.querySelector('h1')?.textContent).toContain('Editor DMN — Avaliação de Crédito DMN');
    expect(host.textContent).toContain('Nenhum rascunho DMN salvo');
    expect(loaderMock.openEditor).not.toHaveBeenCalled();

    store.setClientError({ type: 'about:blank', title: 'Erro antes starter', status: 400, detail: 'X' });
    const startBtn = Array.from(host.querySelectorAll('button')).find((b) =>
      b.textContent?.includes('Iniciar modelo DMN base')
    )!;
    startBtn.click();

    fixture.detectChanges();
    await flushMicrotasks();
    fixture.detectChanges();

    expect(store.error()).toBeNull();
    expect(loaderMock.openEditor).toHaveBeenCalledTimes(1);
    const openOpts = loaderMock.openEditor.mock.calls[0][0] as { initialXml: string };
    expect(openOpts.initialXml).toContain('name="CreditoPF"');
    expect(openOpts.initialXml).toContain('decisionTable');
    expect(host.querySelector('button[role="tab"]')?.textContent).toContain('Editor Visual DMN');

    // Troca engineKey no mesmo componente e garante reset de aba/feedback/estado
    const otherEngine: KieEngineResponse = { ...sampleEngine, engineKey: 'fraude-dmn', name: 'Fraude DMN' };
    fixture.componentRef.setInput('engineKey', 'fraude-dmn');
    fixture.detectChanges();
    controller.expectOne('/api/v1/kie-engines/fraude-dmn').flush(otherEngine);
    await flushMicrotasks();
    controller.expectOne('/api/v1/kie-engines/fraude-dmn/draft').flush(
      { title: 'Ausente', status: 404, detail: 'Sem', code: 'KIE_DRAFT_NOT_FOUND' },
      { status: 404, statusText: 'Not Found' }
    );
    await flushMicrotasks();
    fixture.detectChanges();
    expect(host.querySelector('h1')?.textContent).toContain('Editor DMN — Fraude DMN');
    expect(host.textContent).toContain('Nenhum rascunho DMN salvo');
  });

  it('deve carregar rascunho existente, sincronizar abas Visual <-> XML e salvar versão incrementada', async () => {
    const fixture = await createAndLoadEditor({ status: 200, body: sampleSavedDraft });
    const host = fixture.nativeElement as HTMLElement;

    expect(host.textContent).toContain('v0');
    expect(host.textContent).toContain('Resultado');
    expect(host.textContent).toContain('score');
    expect(loaderMock.openEditor).toHaveBeenCalledTimes(1);

    // Clicar novamente na aba já ativa ("Editor Visual DMN") não deve chamar readLatestXml
    const getContentCallsBefore = handleMock.getContent.mock.calls.length;
    const visualTabInitially = Array.from(host.querySelectorAll<HTMLButtonElement>('button[role="tab"]')).find((b) =>
      b.textContent?.includes('Editor Visual DMN')
    )!;
    visualTabInitially.click();
    await flushMicrotasks();
    expect(handleMock.getContent.mock.calls.length).toBe(getContentCallsBefore);

    // Simula alteração no editor visual -> muda aba para XML -> verifica conteúdo sincronizado
    editorCurrentXml = '<definitions id="visual-edited" name="CreditoPF"><decision name="NovaDecisao"/></definitions>';
    capturedChangeCb?.(true);
    await flushMicrotasks();
    fixture.detectChanges();

    const xmlTab = Array.from(host.querySelectorAll<HTMLButtonElement>('button[role="tab"]')).find((b) =>
      b.textContent?.includes('Código XML (.dmn)')
    )!;
    xmlTab.click();
    await flushMicrotasks();
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    const textarea = host.querySelector<HTMLTextAreaElement>('#dmn-xml-editor');
    expect(textarea).not.toBeNull();
    expect(textarea!.value).toContain('visual-edited');

    // Se retorno visual vier apenas espaços em branco, não sobrescreve conteúdo existente
    editorCurrentXml = '   \n  ';
    const visualTab = Array.from(host.querySelectorAll<HTMLButtonElement>('button[role="tab"]')).find((b) =>
      b.textContent?.includes('Editor Visual DMN')
    )!;
    visualTab.click();
    await flushMicrotasks();
    fixture.detectChanges();
    expect(handleMock.setContent).toHaveBeenCalledWith(
      'model.dmn',
      '<definitions id="visual-edited" name="CreditoPF"><decision name="NovaDecisao"/></definitions>'
    );

    xmlTab.click();
    await flushMicrotasks();
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    expect(host.querySelector<HTMLTextAreaElement>('#dmn-xml-editor')!.value).toContain('visual-edited');

    // Altera XML diretamente no textarea e volta para aba Visual
    const nextXml = '<definitions id="xml-edited" name="CreditoPF"><decision name="DecisaoFinal"/></definitions>';
    const activeTextarea = host.querySelector<HTMLTextAreaElement>('#dmn-xml-editor')!;
    activeTextarea.value = nextXml;
    activeTextarea.dispatchEvent(new Event('input'));
    fixture.detectChanges();

    visualTab.click();
    await flushMicrotasks();
    fixture.detectChanges();
    await fixture.whenStable();
    expect(handleMock.setContent).toHaveBeenCalledWith('model.dmn', nextXml);

    // Salva rascunho DMN na aba visual quando visual retornaria vazio -> fallback para nextXml
    editorCurrentXml = '   ';
    const saveBtn = Array.from(host.querySelectorAll<HTMLButtonElement>('button')).find((b) =>
      b.textContent?.includes('Salvar rascunho')
    )!;
    saveBtn.click();
    await flushMicrotasks();

    const serverCanonicalXml =
      '<definitions id="xml-edited" name="CreditoPF" normalized="true"><decision name="DecisaoFinal"/></definitions>';
    const putReq = controller.expectOne('/api/v1/kie-engines/credito-dmn/draft');
    expect(putReq.request.method).toBe('PUT');
    expect(putReq.request.body).toEqual({
      dmnXml: nextXml,
      version: 0,
    });
    putReq.flush({
      ...sampleSavedDraft,
      dmnXml: serverCanonicalXml,
      version: 1,
      modelSummary: {
        ...sampleSavedDraft.modelSummary,
        decisionNames: ['DecisaoFinal'],
      },
    });

    await flushMicrotasks();
    fixture.detectChanges();

    expect(handleMock.markAsSaved).toHaveBeenCalledTimes(1);
    expect(host.querySelector('[role="status"]')?.textContent).toContain(
      'Rascunho DMN salvo com sucesso na versão 1.'
    );

    // Verifica que XML retornado pelo servidor substituiu o buffer e editar textarea limpa saveFeedback
    xmlTab.click();
    await flushMicrotasks();
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    const updatedTextarea = host.querySelector<HTMLTextAreaElement>('#dmn-xml-editor')!;
    expect(updatedTextarea.value).toBe(serverCanonicalXml);

    updatedTextarea.value = `${serverCanonicalXml} `;
    updatedTextarea.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    expect(host.querySelector('[role="status"]')).toBeNull();
  });

  it('deve validar limite exato de 512 KB ao salvar e preservar conteúdo XML em erro 422 do backend', async () => {
    const fixture = await createAndLoadEditor({ status: 200, body: sampleSavedDraft });
    const host = fixture.nativeElement as HTMLElement;

    const xmlTab = Array.from(host.querySelectorAll<HTMLButtonElement>('button[role="tab"]')).find((b) =>
      b.textContent?.includes('Código XML (.dmn)')
    )!;
    xmlTab.click();
    await flushMicrotasks();
    fixture.detectChanges();
    await fixture.whenStable();

    const textarea = host.querySelector<HTMLTextAreaElement>('#dmn-xml-editor')!;

    // Boundary +1 byte: bloqueia no cliente com detalhes completos
    const overLimitSize = KIE_DMN_MAX_BYTES + 1;
    const oversized = 'B'.repeat(overLimitSize);
    textarea.value = oversized;
    textarea.dispatchEvent(new Event('input'));
    fixture.detectChanges();

    const saveBtn = Array.from(host.querySelectorAll<HTMLButtonElement>('button')).find((b) =>
      b.textContent?.includes('Salvar rascunho')
    )!;
    saveBtn.click();
    await flushMicrotasks();
    fixture.detectChanges();

    controller.expectNone('/api/v1/kie-engines/credito-dmn/draft');
    expect(store.error()).toEqual({
      type: 'https://api.plataforma-decisao.local/errors/dmn-payload-too-large',
      title: 'Payload DMN acima do limite permitido',
      status: 400,
      detail: `Modelo DMN (${overLimitSize} bytes) excede o limite de 524.288 bytes (512 KB) (RN-014).`,
      code: 'DMN_PAYLOAD_TOO_LARGE',
      errors: [{ field: 'dmnXml', message: 'Reduza o modelo para até 512 KB.' }],
    });

    // Exatamente 512 KB (524_288 bytes) DEVE ser permitido no cliente e enviado ao backend
    const exactPrefix = '<definitions id="exact">';
    const exactSuffix = '</definitions>';
    const exactLimitXml = `${exactPrefix}${'C'.repeat(
      KIE_DMN_MAX_BYTES - exactPrefix.length - exactSuffix.length
    )}${exactSuffix}`;
    textarea.value = exactLimitXml;
    textarea.dispatchEvent(new Event('input'));
    fixture.detectChanges();

    saveBtn.click();
    await flushMicrotasks();

    const exactReq = controller.expectOne('/api/v1/kie-engines/credito-dmn/draft');
    exactReq.flush({
      ...sampleSavedDraft,
      dmnXml: '<definitions id="exact-saved"/>',
      xmlSizeBytes: KIE_DMN_MAX_BYTES,
      version: 1,
    });
    await flushMicrotasks();
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    expect(store.error()).toBeNull();
    expect(host.querySelector('[role="status"]')?.textContent).toContain('versão 1');

    // Erro 422 preserva XML e limpa status banner anterior
    const brokenXml = '<definitions><broken-dmn/></definitions>';
    const activeTextarea = host.querySelector<HTMLTextAreaElement>('#dmn-xml-editor')!;
    activeTextarea.value = brokenXml;
    activeTextarea.dispatchEvent(new Event('input'));
    await flushMicrotasks();
    fixture.detectChanges();

    saveBtn.click();
    await flushMicrotasks();

    const putReq = controller.expectOne('/api/v1/kie-engines/credito-dmn/draft');
    expect(putReq.request.body).toEqual({ dmnXml: brokenXml, version: 1 });
    putReq.flush(
      {
        title: 'Modelo DMN inválido',
        status: 422,
        detail: 'Elemento <decision> obrigatório ausente.',
        code: 'INVALID_DMN_MODEL',
      },
      { status: 422, statusText: 'Unprocessable Entity' }
    );
    await flushMicrotasks();
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(host.querySelector('[role="status"]')).toBeNull();
    expect(host.querySelector('[role="alert"]')?.textContent).toContain('INVALID_DMN_MODEL');
    expect(host.querySelector<HTMLTextAreaElement>('#dmn-xml-editor')?.value).toBe(brokenXml);
  });

  it('deve importar .dmn até 512 KB exatos, bloquear > 512 KB por size e UTF-8, exportar .dmn e tratar erro visual', async () => {
    const fixture = await createAndLoadEditor({ status: 200, body: sampleSavedDraft });
    const host = fixture.nativeElement as HTMLElement;

    const fileInput = host.querySelector<HTMLInputElement>('input[type="file"]')!;
    // Disparo sem arquivo selecionado é ignorado sem erros
    Object.defineProperty(fileInput, 'files', { value: [], configurable: true });
    fileInput.dispatchEvent(new Event('change'));
    await flushMicrotasks();
    expect(store.error()).toBeNull();

    // Arquivo de exatamente 512 KB (boundary) DEVE ser aceito
    const exactContent = 'D'.repeat(KIE_DMN_MAX_BYTES);
    const exactFile = new File([exactContent], 'exato.dmn', { type: 'application/xml' });
    Object.defineProperty(exactFile, 'text', {
      value: vi.fn().mockResolvedValue(exactContent),
    });
    Object.defineProperty(fileInput, 'files', { value: [exactFile], configurable: true });
    fileInput.dispatchEvent(new Event('change'));
    await flushMicrotasks();
    fixture.detectChanges();

    expect(handleMock.setContent).toHaveBeenCalledWith('model.dmn', exactContent);
    expect(host.querySelector('[role="status"]')?.textContent).toContain("Arquivo 'exato.dmn' importado");

    // Rejeita arquivo com file.size > 512 KB limpando status anterior e registrando ProblemDetail completo
    const bigFile = new File(['x'], 'grande.dmn', { type: 'application/xml' });
    Object.defineProperty(bigFile, 'size', { value: KIE_DMN_MAX_BYTES + 1 });
    Object.defineProperty(fileInput, 'files', { value: [bigFile], configurable: true });
    fileInput.dispatchEvent(new Event('change'));
    await flushMicrotasks();
    fixture.detectChanges();

    expect(host.querySelector('[role="status"]')).toBeNull();
    expect(store.error()).toEqual({
      type: 'https://api.plataforma-decisao.local/errors/dmn-payload-too-large',
      title: 'Arquivo DMN acima do limite permitido',
      status: 400,
      detail: `O arquivo 'grande.dmn' (${KIE_DMN_MAX_BYTES + 1} bytes) excede o limite máximo de 512 KB (RN-014). O conteúdo atual foi preservado.`,
      code: 'DMN_PAYLOAD_TOO_LARGE',
      errors: [{ field: 'dmnXml', message: 'Tamanho máximo permitido: 524.288 bytes (512 KB).' }],
    });

    // Arquivo com size pequeno reportado, mas texto UTF-8 > 512 KB é bloqueado na segunda guarda
    const utf8HeavyText = 'é'.repeat(KIE_DMN_MAX_BYTES / 2 + 1); // > 524288 bytes UTF-8
    const misleadingFile = new File(['x'], 'utf8-pesado.dmn', { type: 'application/xml' });
    Object.defineProperty(misleadingFile, 'size', { value: 120 });
    Object.defineProperty(misleadingFile, 'text', { value: vi.fn().mockResolvedValue(utf8HeavyText) });
    Object.defineProperty(fileInput, 'files', { value: [misleadingFile], configurable: true });
    fileInput.dispatchEvent(new Event('change'));
    await flushMicrotasks();
    fixture.detectChanges();

    expect(store.error()).toEqual({
      type: 'https://api.plataforma-decisao.local/errors/dmn-payload-too-large',
      title: 'Arquivo DMN acima do limite permitido',
      status: 400,
      detail: `O arquivo 'utf8-pesado.dmn' excede 512 KB (RN-014).`,
      code: 'DMN_PAYLOAD_TOO_LARGE',
    });

    // Testa importar arquivo válido normal e alterar visual para limpar saveFeedback
    const validText = '<definitions id="imp"><decision id="d2" name="Importada"/></definitions>';
    const validFile = new File([validText], 'modelo-importado.dmn', { type: 'application/xml' });
    Object.defineProperty(validFile, 'text', { value: vi.fn().mockResolvedValue(validText) });
    Object.defineProperty(fileInput, 'files', { value: [validFile], configurable: true });
    fileInput.dispatchEvent(new Event('change'));
    await flushMicrotasks();
    fixture.detectChanges();
    expect(store.error()).toBeNull();
    expect(host.querySelector('[role="status"]')?.textContent).toContain("Arquivo 'modelo-importado.dmn' importado");

    // Reemissão com XML idêntico mantém saveFeedback; alteração real no visual limpa saveFeedback
    editorCurrentXml = validText;
    capturedChangeCb?.(true);
    await flushMicrotasks();
    fixture.detectChanges();
    expect(host.querySelector('[role="status"]')?.textContent).toContain("Arquivo 'modelo-importado.dmn' importado");

    editorCurrentXml = '<definitions id="imp"><decision id="d2" name="ImportadaEditada"/></definitions>';
    capturedChangeCb?.(true);
    await flushMicrotasks();
    fixture.detectChanges();
    expect(host.querySelector('[role="status"]')).toBeNull();

    // Testa exportar .dmn verificando Blob MIME e atributos da âncora
    const createdAnchorProps: Array<{ href: string; download: string }> = [];
    const origCreateEl = document.createElement.bind(document);
    vi.spyOn(document, 'createElement').mockImplementation((tagName: string) => {
      const el = origCreateEl(tagName);
      if (tagName.toLowerCase() === 'a') {
        const anchor = el as HTMLAnchorElement;
        vi.spyOn(anchor, 'click').mockImplementation(() => {
          createdAnchorProps.push({ href: anchor.getAttribute('href') ?? '', download: anchor.download });
        });
      }
      return el;
    });
    const createObjectUrlSpy = vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:mock-url');
    const revokeObjectUrlSpy = vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => undefined);

    const exportBtn = Array.from(host.querySelectorAll<HTMLButtonElement>('button')).find((b) =>
      b.textContent?.includes('Exportar .dmn')
    )!;
    exportBtn.click();
    await flushMicrotasks();

    expect(createObjectUrlSpy).toHaveBeenCalledTimes(1);
    const exportedBlob = createObjectUrlSpy.mock.calls[0][0] as Blob;
    expect(exportedBlob.type).toContain('application/xml');
    expect(createdAnchorProps).toEqual([{ href: 'blob:mock-url', download: 'credito-dmn.dmn' }]);
    expect(revokeObjectUrlSpy).toHaveBeenCalledWith('blob:mock-url');

    // Testa propagação de onError do editor standalone com metadados completos
    capturedOnError?.();
    fixture.detectChanges();
    expect(store.error()).toEqual({
      type: 'https://api.plataforma-decisao.local/errors/dmn-visual-editor',
      title: 'Aviso no editor visual DMN',
      status: 400,
      detail: 'Não foi possível renderizar este XML no editor visual DMN. Utilize a aba Código XML (.dmn).',
    });
  });
});
