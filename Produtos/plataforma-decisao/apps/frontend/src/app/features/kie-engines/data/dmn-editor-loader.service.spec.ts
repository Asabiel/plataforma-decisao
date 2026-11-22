import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { DmnEditorLoaderService, StandaloneDmnEditorHandle } from './dmn-editor-loader.service';

describe('DmnEditorLoaderService', () => {
  let service: DmnEditorLoaderService;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection()],
    });
    service = TestBed.inject(DmnEditorLoaderService);
  });

  afterEach(() => {
    delete (window as unknown as { DmnEditor?: unknown }).DmnEditor;
    document.querySelectorAll('script[data-kie-dmn-editor="true"]').forEach((el) => el.remove());
  });

  it('deve injetar script lazy uma única vez, aguardar requisições simultâneas e abrir editor', async () => {
    expect(DmnEditorLoaderService.SCRIPT_SRC).toBe('/assets/dmn-editor/index.js');

    const mockHandle = { close: vi.fn() } as unknown as StandaloneDmnEditorHandle;
    const openSpy = vi.fn().mockReturnValue(mockHandle);
    const onErrorCb = vi.fn();
    const container = document.createElement('div');

    const firstOpen = service.openEditor({ container, initialXml: '<definitions id="1"/>', onError: onErrorCb });
    const secondOpen = service.openEditor({ container, initialXml: '<definitions id="2"/>', readOnly: true });

    const scripts = document.querySelectorAll('script[data-kie-dmn-editor="true"]');
    expect(scripts.length).toBe(1);
    const script = scripts[0] as HTMLScriptElement;
    expect(script.getAttribute('src')).toBe('/assets/dmn-editor/index.js');
    expect(script.async).toBe(true);
    expect(script.dataset['kieDmnEditor']).toBe('true');

    (window as unknown as { DmnEditor: { open: typeof openSpy } }).DmnEditor = { open: openSpy };
    script.dispatchEvent(new Event('load'));

    expect(await firstOpen).toBe(mockHandle);
    expect(await secondOpen).toBe(mockHandle);
    expect(openSpy).toHaveBeenCalledTimes(2);

    const firstArgs = openSpy.mock.calls[0][0];
    expect(firstArgs.container).toBe(container);
    expect(firstArgs.initialFileNormalizedPosixPathRelativeToTheWorkspaceRoot).toBe('model.dmn');
    expect(firstArgs.readOnly).toBe(false);
    expect(firstArgs.locale).toBe('en');
    expect(firstArgs.onError).toBe(onErrorCb);
    expect(await firstArgs.initialContent).toBe('<definitions id="1"/>');

    const secondArgs = openSpy.mock.calls[1][0];
    expect(secondArgs.readOnly).toBe(true);
    expect(await secondArgs.initialContent).toBe('<definitions id="2"/>');

    // Quando window.DmnEditor já está carregado, não injeta novo script nem espera evento
    script.remove();
    const thirdHandle = await service.openEditor({ container, initialXml: '<definitions id="3"/>' });
    expect(thirdHandle).toBe(mockHandle);
    expect(document.querySelectorAll('script[data-kie-dmn-editor="true"]').length).toBe(0);
    expect(openSpy).toHaveBeenCalledTimes(3);
  });

  it('deve reaproveitar script pré-existente no DOM sem duplicar e tratar erro', async () => {
    const mockHandle = { close: vi.fn() } as unknown as StandaloneDmnEditorHandle;
    const openSpy = vi.fn().mockReturnValue(mockHandle);
    const container = document.createElement('div');

    // Simula script pré-existente no head antes do carregamento concluir
    const existingScript = document.createElement('script');
    existingScript.dataset['kieDmnEditor'] = 'true';
    document.head.appendChild(existingScript);

    const existingErrPromise = service.openEditor({ container, initialXml: '<definitions/>' });
    expect(document.querySelectorAll('script[data-kie-dmn-editor="true"]').length).toBe(1);
    existingScript.dispatchEvent(new Event('error'));
    await expect(existingErrPromise).rejects.toThrow(
      'Falha ao carregar o bundle lazy do editor visual DMN (@kie-tools/dmn-editor-standalone).'
    );

    // Após falha em script existente, novo load na tag existente funciona ao expor global
    const existingOkPromise = service.openEditor({ container, initialXml: '<definitions/>' });
    (window as unknown as { DmnEditor: { open: typeof openSpy } }).DmnEditor = { open: openSpy };
    existingScript.dispatchEvent(new Event('load'));
    expect(await existingOkPromise).toBe(mockHandle);
  });

  it('deve limpar estado pendente quando script falhar ou DmnEditor estiver ausente permitindo nova tentativa', async () => {
    const mockHandle = { close: vi.fn() } as unknown as StandaloneDmnEditorHandle;
    const openSpy = vi.fn().mockReturnValue(mockHandle);
    const container = document.createElement('div');

    // Script novo carrega mas não expõe window.DmnEditor
    const missingGlobal = service.openEditor({ container, initialXml: '<definitions/>' });
    const script1 = document.querySelector('script[data-kie-dmn-editor="true"]') as HTMLScriptElement;
    script1.dispatchEvent(new Event('load'));
    await expect(missingGlobal).rejects.toThrow(
      'Objeto global DmnEditor não foi exposto após carregamento sob demanda.'
    );
    script1.remove();

    // Script novo falha com evento error e limpa pendingLoad permitindo sucesso seguinte
    const networkFail = service.openEditor({ container, initialXml: '<definitions/>' });
    const script2 = document.querySelector('script[data-kie-dmn-editor="true"]') as HTMLScriptElement;
    script2.dispatchEvent(new Event('error'));
    await expect(networkFail).rejects.toThrow(
      'Falha ao carregar o bundle lazy do editor visual DMN (@kie-tools/dmn-editor-standalone).'
    );
    script2.remove();

    const retryOk = service.openEditor({ container, initialXml: '<definitions/>' });
    const script3 = document.querySelector('script[data-kie-dmn-editor="true"]') as HTMLScriptElement;
    (window as unknown as { DmnEditor: { open: typeof openSpy } }).DmnEditor = { open: openSpy };
    script3.dispatchEvent(new Event('load'));
    expect(await retryOk).toBe(mockHandle);
  });
});
