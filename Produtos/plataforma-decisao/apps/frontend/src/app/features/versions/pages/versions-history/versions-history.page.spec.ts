import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { VersionsHistoryPageComponent } from './versions-history.page';

describe('VersionsHistoryPageComponent', () => {
  let controller: HttpTestingController;

  const sampleEngine = {
    id: 'eng-1',
    engineKey: 'elegibilidade-credito',
    name: 'Elegibilidade Crédito',
    description: null,
    inputFields: [{ name: 'score', type: 'NUMBER', required: true, description: null }],
    outputFields: [{ name: 'aprovado', type: 'BOOLEAN', description: null }],
    latestPublishedVersion: null,
    version: 0,
    createdAt: '2026-11-20T18:00:00Z',
    updatedAt: '2026-11-20T18:00:00Z',
  };

  const sampleDraft = {
    id: 'd-1',
    engineKey: 'elegibilidade-credito',
    ruleType: 'DECISION_TABLE',
    hitPolicy: 'PRIORITY',
    rules: [
      {
        id: 'regra-vip',
        priority: 100,
        description: 'Score >= 750',
        enabled: true,
        conditions: [{ field: 'score', operator: 'GREATER_OR_EQUAL', value: 750 }],
        outputs: { aprovado: true },
      },
    ],
    defaultOutput: { aprovado: false },
    basedOnVersion: null,
    version: 1,
    updatedBy: 'ana',
    createdAt: '2026-11-20T18:10:00Z',
    updatedAt: '2026-11-20T18:15:00Z',
  };

  async function flushMicrotasks(): Promise<void> {
    for (let i = 0; i < 6; i += 1) {
      await Promise.resolve();
    }
  }

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [VersionsHistoryPageComponent],
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
      ],
    });
    controller = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    controller.verify();
  });

  it('deve manter botão Publicar desabilitado enquanto carregando ou sem motor', async () => {
    const fixture = TestBed.createComponent(VersionsHistoryPageComponent);
    fixture.componentRef.setInput('engineKey', 'ausente');
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    const headerPublishBtn = Array.from(el.querySelectorAll('button')).find(
      (b) => b.textContent?.trim() === 'Publicar'
    )!;
    expect(headerPublishBtn.disabled).toBe(true);
    expect(el.querySelector('app-publish-version-dialog [role="dialog"]')).toBeNull();

    controller
      .expectOne('/api/v1/engines/ausente')
      .flush({ code: 'ENGINE_NOT_FOUND', detail: 'Motor não encontrado' }, { status: 404, statusText: 'Not Found' });
    controller
      .expectOne('/api/v1/engines/ausente/draft')
      .flush({ code: 'DRAFT_NOT_FOUND', detail: 'Sem rascunho' }, { status: 404, statusText: 'Not Found' });
    controller
      .expectOne('/api/v1/engines/ausente/versions?page=0&size=20')
      .flush({ code: 'ENGINE_NOT_FOUND', detail: 'Motor não encontrado' }, { status: 404, statusText: 'Not Found' });

    await flushMicrotasks();
    fixture.detectChanges();

    // engine() é null -> continua desabilitado mesmo com loading=false
    expect(headerPublishBtn.disabled).toBe(true);
    expect(el.textContent).toContain('ENGINE_NOT_FOUND');
  });

  it('CT-07: deve publicar versão, manter modal aberto em erro, limpar erro ao fechar/reabrir e paginar', async () => {
    const fixture = TestBed.createComponent(VersionsHistoryPageComponent);
    fixture.componentRef.setInput('engineKey', 'elegibilidade-credito');
    fixture.detectChanges();

    controller.expectOne('/api/v1/engines/elegibilidade-credito').flush(sampleEngine);
    controller.expectOne('/api/v1/engines/elegibilidade-credito/draft').flush(sampleDraft);
    controller
      .expectOne('/api/v1/engines/elegibilidade-credito/versions?page=0&size=20')
      .flush({ items: [], page: 0, size: 20, totalElements: 0, totalPages: 0 });

    await flushMicrotasks();
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    const headerPublishBtn = Array.from(el.querySelectorAll('button')).find(
      (b) => b.textContent?.trim() === 'Publicar'
    )!;
    expect(headerPublishBtn.disabled).toBe(false);
    expect(el.querySelector('app-publish-version-dialog [role="dialog"]')).toBeNull();

    // Abre modal e recebe erro RN-006 mantendo diálogo aberto
    headerPublishBtn.click();
    fixture.detectChanges();

    Array.from(el.querySelectorAll('button'))
      .find((b) => b.textContent?.includes('Confirmar publicação'))!
      .click();
    fixture.detectChanges();

    // Botão Publicar no cabeçalho fica desabilitado durante publishing() e closePublishDialog ignora fechamento
    expect(headerPublishBtn.disabled).toBe(true);
    (fixture.componentInstance as unknown as { closePublishDialog(): void }).closePublishDialog();
    fixture.detectChanges();
    expect(el.querySelector('app-publish-version-dialog [role="dialog"]')).not.toBeNull();

    controller
      .expectOne('/api/v1/engines/elegibilidade-credito/publish')
      .flush({ code: 'RN-006', detail: 'Regra inválida' }, { status: 422, statusText: 'Unprocessable Content' });

    await flushMicrotasks();
    fixture.detectChanges();
    expect(el.querySelector('app-publish-version-dialog [role="dialog"]')).not.toBeNull();
    expect(el.textContent).toContain('RN-006');

    // Fecha modal -> erro deve ser limpo ao cancelar e reabrir
    Array.from(el.querySelectorAll('button'))
      .find((b) => b.textContent?.trim() === 'Cancelar')!
      .click();
    fixture.detectChanges();
    expect(el.querySelector('app-publish-version-dialog [role="dialog"]')).toBeNull();

    headerPublishBtn.click();
    fixture.detectChanges();
    expect(el.querySelector('app-publish-version-dialog [role="alert"]')).toBeNull();

    const notesInput = el.querySelector('#publish-release-notes') as HTMLTextAreaElement;
    notesInput.value = 'Versão 1 inicial';
    notesInput.dispatchEvent(new Event('input'));
    fixture.detectChanges();

    Array.from(el.querySelectorAll('button'))
      .find((b) => b.textContent?.includes('Confirmar publicação'))!
      .click();
    fixture.detectChanges();

    const snapshotV1 = {
      id: 'snap-1',
      engineKey: 'elegibilidade-credito',
      versionNumber: 1,
      contractSnapshot: { inputFields: sampleEngine.inputFields, outputFields: sampleEngine.outputFields },
      ruleType: 'DECISION_TABLE',
      hitPolicy: 'PRIORITY',
      rules: sampleDraft.rules,
      defaultOutput: sampleDraft.defaultOutput,
      checksumSha256: 'e'.repeat(64),
      releaseNotes: 'Versão 1 inicial',
      publicationStatus: 'SENT',
      publishedBy: 'ana',
      publishedAt: '2026-11-20T19:00:00Z',
    };

    const pubReq = controller.expectOne('/api/v1/engines/elegibilidade-credito/publish');
    expect(pubReq.request.headers.get('Idempotency-Key')).toBeTruthy();
    pubReq.flush(snapshotV1);

    await flushMicrotasks();
    const updatedEngine = { ...sampleEngine, latestPublishedVersion: 1 };
    controller.match('/api/v1/engines/elegibilidade-credito').forEach((r) => r.flush(updatedEngine));
    controller.expectOne('/api/v1/engines/elegibilidade-credito/draft').flush({
      ...sampleDraft,
      basedOnVersion: 1,
    });
    controller.expectOne('/api/v1/engines/elegibilidade-credito/versions?page=0&size=20').flush({
      items: [
        {
          id: 'snap-1',
          engineKey: 'elegibilidade-credito',
          versionNumber: 2,
          checksumSha256: 'e'.repeat(64),
          releaseNotes: 'Versão 1 inicial',
          publicationStatus: 'SENT',
          publishedBy: 'ana',
          publishedAt: '2026-11-20T19:00:00Z',
          ruleCount: 1,
          activeRuleCount: 1,
        },
      ],
      page: 0,
      size: 20,
      totalElements: 21,
      totalPages: 2,
    });

    await flushMicrotasks();
    controller.match('/api/v1/engines/elegibilidade-credito').forEach((r) => r.flush(updatedEngine));
    await flushMicrotasks();
    fixture.detectChanges();

    expect(el.querySelector('app-publish-version-dialog [role="dialog"]')).toBeNull();
    expect(el.textContent).toContain('Versão v1 publicada com sucesso');
    expect(el.textContent).toContain('Página 1 de 2');

    // Inspeciona snapshot e fecha gaveta
    Array.from(el.querySelectorAll('button'))
      .find((b) => b.textContent?.includes('Visualizar snapshot'))!
      .click();
    controller.expectOne('/api/v1/engines/elegibilidade-credito/versions/2').flush({
      ...snapshotV1,
      versionNumber: 2,
    });
    await flushMicrotasks();
    fixture.detectChanges();
    expect(el.textContent).toContain('Versão v2 — elegibilidade-credito');

    el.querySelector<HTMLButtonElement>('app-version-snapshot-drawer footer button')!.click();
    fixture.detectChanges();
    expect(el.querySelector('app-version-snapshot-drawer aside[role="dialog"]')).toBeNull();

    // Paginação Próxima -> Anterior
    Array.from(el.querySelectorAll('button'))
      .find((b) => b.textContent?.trim() === 'Próxima')!
      .click();
    controller.expectOne('/api/v1/engines/elegibilidade-credito/versions?page=1&size=20').flush({
      items: [
        {
          id: 'snap-0',
          engineKey: 'elegibilidade-credito',
          versionNumber: 1,
          checksumSha256: 'd'.repeat(64),
          releaseNotes: null,
          publicationStatus: 'SENT',
          publishedBy: 'ana',
          publishedAt: '2026-11-20T18:00:00Z',
          ruleCount: 1,
          activeRuleCount: 1,
        },
      ],
      page: 1,
      size: 20,
      totalElements: 21,
      totalPages: 2,
    });
    await flushMicrotasks();
    fixture.detectChanges();
    expect(el.textContent).toContain('Página 2 de 2');

    Array.from(el.querySelectorAll('button'))
      .find((b) => b.textContent?.trim() === 'Anterior')!
      .click();
    controller.expectOne('/api/v1/engines/elegibilidade-credito/versions?page=0&size=20').flush({
      items: [],
      page: 0,
      size: 20,
      totalElements: 21,
      totalPages: 2,
    });
    await flushMicrotasks();
    fixture.detectChanges();
  });
});
