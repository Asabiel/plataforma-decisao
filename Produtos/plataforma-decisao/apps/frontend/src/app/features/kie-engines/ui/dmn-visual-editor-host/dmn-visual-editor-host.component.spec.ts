import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { DmnEditorLoaderService, StandaloneDmnEditorHandle } from '../../data/dmn-editor-loader.service';
import { DmnVisualEditorHostComponent } from './dmn-visual-editor-host.component';

describe('DmnVisualEditorHostComponent', () => {
  let fixture: ComponentFixture<DmnVisualEditorHostComponent>;
  let capturedOnError: (() => unknown) | undefined;
  let capturedChangeCallback: ((isDirty: boolean) => void) | null = null;
  let handleMock: {
    getContent: ReturnType<typeof vi.fn>;
    setContent: ReturnType<typeof vi.fn>;
    subscribeToContentChanges: ReturnType<typeof vi.fn>;
    unsubscribeToContentChanges: ReturnType<typeof vi.fn>;
    markAsSaved: ReturnType<typeof vi.fn>;
    close: ReturnType<typeof vi.fn>;
  };
  let loaderMock: { openEditor: ReturnType<typeof vi.fn> };

  const flushMicrotasks = async (): Promise<void> => {
    await Promise.resolve();
    await Promise.resolve();
    await Promise.resolve();
  };

  beforeEach(async () => {
    capturedOnError = undefined;
    capturedChangeCallback = null;

    handleMock = {
      getContent: vi.fn().mockResolvedValue('<definitions id="latest"/>'),
      setContent: vi.fn().mockResolvedValue(undefined),
      subscribeToContentChanges: vi.fn((cb: (isDirty: boolean) => void) => {
        capturedChangeCallback = cb;
        return cb;
      }),
      unsubscribeToContentChanges: vi.fn(),
      markAsSaved: vi.fn(),
      close: vi.fn(),
    };

    loaderMock = {
      openEditor: vi.fn(
        async (options: {
          container: Element;
          initialXml: string;
          onError?: () => unknown;
        }): Promise<StandaloneDmnEditorHandle> => {
          capturedOnError = options.onError;
          return handleMock as unknown as StandaloneDmnEditorHandle;
        }
      ),
    };

    await TestBed.configureTestingModule({
      imports: [DmnVisualEditorHostComponent],
      providers: [
        provideZonelessChangeDetection(),
        { provide: DmnEditorLoaderService, useValue: loaderMock },
      ],
    }).compileComponents();
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('deve montar editor visual sob demanda, emitir alterações e suportar métodos de sincronização', async () => {
    fixture = TestBed.createComponent(DmnVisualEditorHostComponent);
    fixture.componentRef.setInput('initialXml', '<definitions id="start"/>');

    const emittedXml: string[] = [];
    fixture.componentInstance.contentChanged.subscribe((xml) => emittedXml.push(xml));

    fixture.detectChanges();
    await flushMicrotasks();
    fixture.detectChanges();

    expect(loaderMock.openEditor).toHaveBeenCalledTimes(1);
    const callArgs = loaderMock.openEditor.mock.calls[0][0] as {
      container: Element;
      initialXml: string;
    };
    expect(callArgs.initialXml).toBe('<definitions id="start"/>');
    expect(callArgs.container).toBeInstanceOf(HTMLElement);
    expect(fixture.nativeElement.querySelector('.visual-host__loading')).toBeNull();

    // Ignora notificações isDirty=false (ex.: markAsSaved) e emite quando isDirty=true
    expect(capturedChangeCallback).not.toBeNull();
    capturedChangeCallback!(false);
    await flushMicrotasks();
    expect(emittedXml).toEqual([]);

    capturedChangeCallback!(true);
    await flushMicrotasks();
    expect(emittedXml).toEqual(['<definitions id="latest"/>']);

    // API pública do host
    expect(await fixture.componentInstance.readLatestXml()).toBe('<definitions id="latest"/>');
    await fixture.componentInstance.syncExternalXml('<definitions id="imported"/>');
    expect(handleMock.setContent).toHaveBeenCalledWith('model.dmn', '<definitions id="imported"/>');

    fixture.componentInstance.markAsSaved();
    expect(handleMock.markAsSaved).toHaveBeenCalledTimes(1);

    // Libera recursos no destroy
    fixture.destroy();
    expect(handleMock.unsubscribeToContentChanges).toHaveBeenCalledWith(capturedChangeCallback);
    expect(handleMock.close).toHaveBeenCalledTimes(1);
  });

  it('deve retornar null / no-op quando handle ainda não estiver pronto', async () => {
    let resolvePending!: (value: StandaloneDmnEditorHandle) => void;
    loaderMock.openEditor.mockImplementation(
      () =>
        new Promise<StandaloneDmnEditorHandle>((resolve) => {
          resolvePending = resolve;
        })
    );

    fixture = TestBed.createComponent(DmnVisualEditorHostComponent);
    fixture.componentRef.setInput('initialXml', '<definitions/>');
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('.visual-host__loading')).not.toBeNull();
    expect(await fixture.componentInstance.readLatestXml()).toBeNull();
    await fixture.componentInstance.syncExternalXml('<definitions id="x"/>');
    fixture.componentInstance.markAsSaved();
    expect(handleMock.setContent).not.toHaveBeenCalled();

    // Se destruído antes de concluir abertura, fecha o handle assim que resolver
    fixture.destroy();
    resolvePending(handleMock as unknown as StandaloneDmnEditorHandle);
    await flushMicrotasks();

    expect(handleMock.close).toHaveBeenCalledTimes(1);
    expect(handleMock.subscribeToContentChanges).not.toHaveBeenCalled();
  });

  it('deve sinalizar erro quando callback onError do editor standalone for acionado', async () => {
    fixture = TestBed.createComponent(DmnVisualEditorHostComponent);
    fixture.componentRef.setInput('initialXml', '<definitions/>');

    const loadErrors: string[] = [];
    fixture.componentInstance.loadError.subscribe((msg) => loadErrors.push(msg));

    fixture.detectChanges();
    await flushMicrotasks();

    capturedOnError?.();
    fixture.detectChanges();

    const alert = fixture.nativeElement.querySelector('[role="alert"]');
    expect(alert?.textContent).toContain('Não foi possível renderizar este XML no editor visual DMN');
    expect(fixture.nativeElement.querySelector('.visual-host__canvas--hidden')).not.toBeNull();
    expect(loadErrors).toHaveLength(1);
  });

  it('deve tratar rejeição do DmnEditorLoaderService com Error e valor genérico', async () => {
    loaderMock.openEditor.mockRejectedValueOnce(new Error('Script offline'));

    fixture = TestBed.createComponent(DmnVisualEditorHostComponent);
    fixture.componentRef.setInput('initialXml', '<definitions/>');
    const loadErrors: string[] = [];
    fixture.componentInstance.loadError.subscribe((msg) => loadErrors.push(msg));

    fixture.detectChanges();
    await flushMicrotasks();
    fixture.detectChanges();

    expect(loadErrors).toEqual(['Script offline']);
    expect(fixture.nativeElement.querySelector('[role="alert"]')?.textContent).toContain('Script offline');

    // Segunda instância com rejeição não-Error
    loaderMock.openEditor.mockRejectedValueOnce('falha-bruta');
    const fixture2 = TestBed.createComponent(DmnVisualEditorHostComponent);
    fixture2.componentRef.setInput('initialXml', '<definitions/>');
    const fallbackErrors: string[] = [];
    fixture2.componentInstance.loadError.subscribe((msg) => fallbackErrors.push(msg));

    fixture2.detectChanges();
    await flushMicrotasks();
    fixture2.detectChanges();

    expect(fallbackErrors).toEqual(['Erro inesperado ao carregar editor visual DMN sob demanda.']);
    fixture2.destroy();
  });

  it('deve retornar null se getContent rejeitar ou exceder timeout e ignorar erro transitório em setContent', async () => {
    fixture = TestBed.createComponent(DmnVisualEditorHostComponent);
    fixture.componentRef.setInput('initialXml', '<definitions/>');
    fixture.detectChanges();
    await flushMicrotasks();

    // Rejeição de getContent retorna null em vez de propagar exceção
    handleMock.getContent.mockRejectedValueOnce(new Error('envelope fechado'));
    expect(await fixture.componentInstance.readLatestXml()).toBeNull();

    // Timeout de 1500ms em getContent pendente também resolve para null sem travar UI
    vi.useFakeTimers();
    try {
      handleMock.getContent.mockImplementationOnce(() => new Promise<string>(() => undefined));
      let settled = false;
      const timedRead = fixture.componentInstance.readLatestXml().then((res) => {
        settled = true;
        return res;
      });
      await vi.advanceTimersByTimeAsync(1499);
      expect(settled).toBe(false);
      await vi.advanceTimersByTimeAsync(1);
      expect(await timedRead).toBeNull();
    } finally {
      vi.useRealTimers();
    }

    // Rejeição de setContent não propaga falha
    handleMock.setContent.mockRejectedValueOnce(new Error('setContent indisponível'));
    await expect(fixture.componentInstance.syncExternalXml('<definitions id="safe"/>')).resolves.toBeUndefined();
  });

  it('deve repassar readOnly=true sem assinar alterações de conteúdo no modo somente leitura', async () => {
    fixture = TestBed.createComponent(DmnVisualEditorHostComponent);
    fixture.componentRef.setInput('initialXml', '<definitions id="ro"/>');
    fixture.componentRef.setInput('readOnly', true);

    fixture.detectChanges();
    await flushMicrotasks();
    fixture.detectChanges();

    const callArgs = loaderMock.openEditor.mock.calls[0][0] as {
      initialXml: string;
      readOnly?: boolean;
    };
    expect(callArgs.initialXml).toBe('<definitions id="ro"/>');
    expect(callArgs.readOnly).toBe(true);
    expect(handleMock.subscribeToContentChanges).not.toHaveBeenCalled();

    fixture.destroy();
    expect(handleMock.unsubscribeToContentChanges).not.toHaveBeenCalled();
    expect(handleMock.close).toHaveBeenCalledTimes(1);
  });
});
