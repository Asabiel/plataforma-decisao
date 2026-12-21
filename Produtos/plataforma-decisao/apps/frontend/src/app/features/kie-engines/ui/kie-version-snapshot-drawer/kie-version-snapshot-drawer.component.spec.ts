import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { DmnEditorLoaderService, StandaloneDmnEditorHandle } from '../../data/dmn-editor-loader.service';
import { KieDmnSnapshotResponse } from '../../models/kie-dmn-version.model';
import { KieVersionSnapshotDrawerComponent } from './kie-version-snapshot-drawer.component';

describe('KieVersionSnapshotDrawerComponent', () => {
  let fixture: ComponentFixture<KieVersionSnapshotDrawerComponent>;
  let capturedOnError: (() => unknown) | undefined;
  let loaderMock: { openEditor: ReturnType<typeof vi.fn> };

  const sampleSnapshot: KieDmnSnapshotResponse = {
    snapshotId: 'snap-2',
    engineKey: 'credito-dmn',
    versionNumber: 2,
    dmnXml: '<definitions name="CreditoPF"><decision name="Classificacao"/></definitions>',
    modelSummary: {
      modelNamespace: 'https://plataforma-decisao.local/dmn/credito-dmn',
      modelName: 'CreditoPF',
      decisionNames: ['Classificacao'],
      inputDataNames: ['score'],
    },
    xmlSizeBytes: 2048,
    checksumSha256: 'a1b2c3d4e5f67890a1b2c3d4e5f67890a1b2c3d4e5f67890a1b2c3d4e5f67890',
    releaseNotes: 'Publicação v2',
    publishedBy: 'ana.dmn',
    publishedAt: '2026-11-22T15:30:00.123Z',
    publicationDispatch: {
      eventId: 'evt-pub-2',
      status: 'SENT',
      attempts: 1,
      lastAttemptAt: '2026-11-22T15:30:01Z',
      publishedToKafkaAt: '2026-11-22T15:30:01Z',
      lastError: null,
    },
  };

  const flushMicrotasks = async (): Promise<void> => {
    await Promise.resolve();
    await Promise.resolve();
    await Promise.resolve();
  };

  beforeEach(async () => {
    capturedOnError = undefined;
    const handleMock: StandaloneDmnEditorHandle = {
      getContent: vi.fn().mockResolvedValue(sampleSnapshot.dmnXml),
      setContent: vi.fn().mockResolvedValue(undefined),
      subscribeToContentChanges: vi.fn((cb) => cb),
      unsubscribeToContentChanges: vi.fn(),
      markAsSaved: vi.fn(),
      close: vi.fn(),
    };
    loaderMock = {
      openEditor: vi.fn(async (opts: { onError?: () => unknown }) => {
        capturedOnError = opts.onError;
        return handleMock;
      }),
    };

    await TestBed.configureTestingModule({
      imports: [KieVersionSnapshotDrawerComponent],
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        { provide: DmnEditorLoaderService, useValue: loaderMock },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(KieVersionSnapshotDrawerComponent);
  });

  it('deve renderizar metadados imutáveis, host DMN readOnly, alertas de diagrama e aba XML sem controles de edição', async () => {
    fixture.componentRef.setInput('snapshot', null);
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('[role="dialog"]')).toBeNull();

    fixture.componentRef.setInput('snapshot', sampleSnapshot);
    fixture.detectChanges();
    await flushMicrotasks();
    fixture.detectChanges();

    const drawer = el.querySelector<HTMLElement>('[role="dialog"]')!;
    expect(document.activeElement).toBe(drawer);
    expect(el.textContent).toContain('Snapshot DMN somente leitura');
    expect(el.textContent).toContain('v2');
    expect(el.textContent).toContain('2026-11-22 15:30:00Z');
    expect(el.textContent).toContain(sampleSnapshot.checksumSha256);
    expect(el.textContent).toContain('evt-pub-2');
    expect(el.textContent).toContain('SENT · Enviada');
    expect(el.querySelector('.status-pill--sent')).not.toBeNull();
    expect(el.textContent).toContain('Classificacao');
    expect(el.textContent).toContain('score');
    expect(el.textContent).toContain('2.0 KB (2048 bytes)');

    expect(loaderMock.openEditor).toHaveBeenCalledWith(
      expect.objectContaining({
        readOnly: true,
        initialXml: sampleSnapshot.dmnXml,
      })
    );

    // Erro no host de diagrama exibe alerta fallback
    capturedOnError?.();
    fixture.detectChanges();
    expect(el.querySelector('.viewer-fallback')?.textContent).toContain('Não foi possível renderizar');

    const sandboxLink = el.querySelector<HTMLAnchorElement>('a[href*="/kie-engines/credito-dmn/sandbox"]');
    expect(sandboxLink?.getAttribute('href')).toContain('target=PUBLISHED');
    expect(sandboxLink?.getAttribute('href')).toContain('version=2');

    // Alterna para aba XML, copia XML com feedback e valida reset ao trocar snapshot
    const tabs = Array.from(el.querySelectorAll<HTMLButtonElement>('[role="tab"]'));
    tabs[1].click();
    fixture.detectChanges();
    expect(el.querySelector('pre.xml-pre')?.textContent).toContain('<decision name="Classificacao"/>');

    const writeTextMock = vi.fn().mockResolvedValue(undefined);
    Object.defineProperty(globalThis.navigator, 'clipboard', {
      value: { writeText: writeTextMock },
      configurable: true,
    });
    const copyXmlBtn = Array.from(el.querySelectorAll<HTMLButtonElement>('button')).find((b) =>
      b.textContent?.includes('Copiar XML DMN')
    )!;
    copyXmlBtn.click();
    await flushMicrotasks();
    fixture.detectChanges();
    expect(writeTextMock).toHaveBeenCalledWith(sampleSnapshot.dmnXml);
    expect(el.textContent).toContain('XML copiado!');

    // Ao trocar snapshot, volta para aba diagram e limpa copiedTarget e diagramLoadError
    fixture.componentRef.setInput('snapshot', {
      ...sampleSnapshot,
      snapshotId: 'snap-3',
      versionNumber: 3,
      publicationDispatch: { ...sampleSnapshot.publicationDispatch, status: 'PENDING', lastError: null },
    });
    fixture.detectChanges();
    await flushMicrotasks();
    fixture.detectChanges();
    expect(el.querySelector('.viewer-fallback')).toBeNull();
    expect(el.textContent).toContain('PENDING · Outbox');
    expect(el.querySelector('.status-pill--pending')).not.toBeNull();
    expect(el.textContent).toContain('Copiar SHA-256');
    expect(el.textContent).not.toContain('XML copiado!');
  });

  it('deve fechar com Escape/backdrop, tratar fallback de listas vazias, status FAILED e falha no clipboard', async () => {
    const failedSnap: KieDmnSnapshotResponse = {
      ...sampleSnapshot,
      releaseNotes: null,
      publishedBy: null,
      modelSummary: {
        ...sampleSnapshot.modelSummary,
        decisionNames: [],
        inputDataNames: [],
      },
      publicationDispatch: {
        eventId: 'evt-fail',
        status: 'FAILED',
        attempts: 3,
        lastAttemptAt: '2026-11-22T15:30:01Z',
        publishedToKafkaAt: null,
        lastError: 'Broker timeout',
      },
    };

    const rejectCopyMock = vi.fn().mockRejectedValue(new Error('Clipboard bloqueado'));
    Object.defineProperty(globalThis.navigator, 'clipboard', {
      value: { writeText: rejectCopyMock },
      configurable: true,
    });

    let closeCount = 0;
    fixture.componentInstance.closed.subscribe(() => {
      closeCount++;
    });

    fixture.componentRef.setInput('snapshot', failedSnap);
    fixture.detectChanges();
    await flushMicrotasks();
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('FAILED · Erro envio');
    expect(el.querySelector('.status-pill--failed')).not.toBeNull();
    expect(el.textContent).toContain('Broker timeout');
    expect(el.textContent).toContain('Sem notas informadas.');
    expect(el.textContent).toContain('Nenhuma decisão declarada');
    expect(el.textContent).toContain('Nenhuma entrada declarada');

    const copyShaBtn = Array.from(el.querySelectorAll<HTMLButtonElement>('button')).find((b) =>
      b.textContent?.includes('Copiar SHA-256')
    )!;
    copyShaBtn.click();
    await flushMicrotasks();
    fixture.detectChanges();
    expect(el.textContent).toContain('Copiar SHA-256');
    expect(el.textContent).not.toContain('SHA-256 copiado!');

    // Clique dentro do painel não fecha; Enter também não fecha nem previne default
    const panel = el.querySelector<HTMLElement>('[role="dialog"]')!;
    panel.click();
    const enterEv = new KeyboardEvent('keydown', { key: 'Enter', bubbles: true, cancelable: true });
    panel.dispatchEvent(enterEv);
    expect(closeCount).toBe(0);
    expect(enterEv.defaultPrevented).toBe(false);

    // Escape fecha com preventDefault
    const escEv = new KeyboardEvent('keydown', { key: 'Escape', bubbles: true, cancelable: true });
    panel.dispatchEvent(escEv);
    expect(closeCount).toBe(1);
    expect(escEv.defaultPrevented).toBe(true);

    // Backdrop fecha
    el.querySelector<HTMLElement>('.drawer-backdrop')!.click();
    expect(closeCount).toBe(2);

    // Botão Fechar emite closed
    el.querySelector<HTMLButtonElement>('button[aria-label="Fechar visualização de snapshot DMN"]')!.click();
    expect(closeCount).toBe(3);
  });
});
