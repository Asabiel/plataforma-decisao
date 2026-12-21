import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { KieVersionsStore } from './kie-versions.store';

describe('KieVersionsStore', () => {
  let store: KieVersionsStore;
  let controller: HttpTestingController;

  const flushMicrotasks = async (cycles = 6): Promise<void> => {
    for (let i = 0; i < cycles; i++) {
      await Promise.resolve();
    }
  };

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

  const sampleDraft = (version = 1) => ({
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
    releaseNotes: 'Notas',
    publishedBy: 'ana',
    publishedAt: '2026-11-22T11:00:00Z',
    dispatchStatus: 'SENT',
    publishedToKafkaAt: '2026-11-22T11:00:01Z',
  });

  const snapshotPayload = (versionNumber = 1) => ({
    snapshotId: `snap-${versionNumber}`,
    engineKey: 'credito-dmn',
    versionNumber,
    dmnXml: '<definitions name="CreditoPF"/>',
    modelSummary: {
      modelNamespace: 'https://plataforma-decisao.local/dmn/credito-dmn',
      modelName: 'CreditoPF',
      decisionNames: ['Classificacao'],
      inputDataNames: ['score'],
    },
    xmlSizeBytes: 512,
    checksumSha256: 'a'.repeat(64),
    releaseNotes: 'Versão inicial',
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
  });

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting()],
    });
    store = TestBed.inject(KieVersionsStore);
    controller = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    controller.verify();
    store.reset();
  });

  it('deve gerenciar estados iniciais, loading, KIE_DRAFT_NOT_FOUND opcional e publicação sem rascunho', async () => {
    expect(store.loading()).toBe(false);
    expect(store.loadingSnapshot()).toBe(false);
    expect(store.publishing()).toBe(false);
    expect(store.canPublish()).toBe(false);

    const loadPromise = store.loadContext('credito-dmn');
    expect(store.loading()).toBe(true);
    expect(store.isEmpty()).toBe(false);

    controller.expectOne('/api/v1/kie-engines/credito-dmn').flush(sampleEngine(null));
    controller.expectOne('/api/v1/kie-engines/credito-dmn/draft').flush(
      { title: 'Não encontrado', status: 404, detail: 'Sem draft', code: 'KIE_DRAFT_NOT_FOUND' },
      { status: 404, statusText: 'Not Found' }
    );
    controller
      .expectOne('/api/v1/kie-engines/credito-dmn/versions?page=0&size=20')
      .flush({ items: [], page: 0, size: 15, totalElements: 0, totalPages: 0 });

    await loadPromise;

    expect(store.loading()).toBe(false);
    expect(store.error()).toBeNull();
    expect(store.draft()).toBeNull();
    expect(store.size()).toBe(15);
    expect(store.page()).toBe(0);
    expect(store.totalElements()).toBe(0);
    expect(store.totalPages()).toBe(0);
    expect(store.isEmpty()).toBe(true);
    expect(store.canPublish()).toBe(false);
    expect(store.activeVersionNumber()).toBeNull();

    // Tentar publicar sem rascunho retorna erro KIE_DRAFT_NOT_FOUND client-side completo
    const rejected = await store.publish('credito-dmn', 'Teste');
    expect(rejected).toBeNull();
    expect(store.publishError()).toEqual({
      type: 'about:blank',
      title: 'Rascunho DMN ausente',
      status: 404,
      detail: 'Salve um modelo DMN válido no Editor DMN antes de publicar.',
      code: 'KIE_DRAFT_NOT_FOUND',
    });
    store.clearErrors();
    expect(store.publishError()).toBeNull();
  });

  it('deve publicar com Idempotency-Key, normalizar notas vazias, paginar, inspecionar e resetar sinais', async () => {
    const loadPromise = store.loadContext('credito-dmn');
    controller.expectOne('/api/v1/kie-engines/credito-dmn').flush(sampleEngine(null));
    controller.expectOne('/api/v1/kie-engines/credito-dmn/draft').flush(sampleDraft(2));
    controller
      .expectOne('/api/v1/kie-engines/credito-dmn/versions?page=0&size=20')
      .flush({ items: [], page: 0, size: 20, totalElements: 0, totalPages: 0 });
    await loadPromise;

    expect(store.canPublish()).toBe(true);
    expect(store.draftSummary()?.decisionCount).toBe(1);

    const publishPromise = store.publish('credito-dmn', '  Versão inicial  ', 'idem-fixed');
    expect(store.publishing()).toBe(true);
    expect(store.canPublish()).toBe(false);

    // Segunda chamada simultânea é ignorada enquanto publishing() === true
    expect(await store.publish('credito-dmn', 'Duplicado', 'idem-2')).toBeNull();

    const pubReq = controller.expectOne('/api/v1/kie-engines/credito-dmn/publish');
    expect(pubReq.request.headers.get('Idempotency-Key')).toBe('idem-fixed');
    expect(pubReq.request.body).toEqual({ expectedDraftVersion: 2, releaseNotes: 'Versão inicial' });

    const snap = snapshotPayload(1);
    pubReq.flush(snap, { status: 201, statusText: 'Created' });
    await flushMicrotasks();

    // Onda 1 do refreshAfterPublish: Promise.all([engine, draft, versions])
    controller.expectOne('/api/v1/kie-engines/credito-dmn').flush(sampleEngine(1));
    controller.expectOne('/api/v1/kie-engines/credito-dmn/draft').flush(sampleDraft(2));
    controller
      .expectOne('/api/v1/kie-engines/credito-dmn/versions?page=0&size=20')
      .flush({ items: [sampleVersionSummary(1)], page: 0, size: 10, totalElements: 21, totalPages: 3 });
    await flushMicrotasks();

    // Onda 2 do refreshAfterPublish: enginesStore.loadEngineByKey
    controller.expectOne('/api/v1/kie-engines/credito-dmn').flush(sampleEngine(1));

    const published = await publishPromise;
    expect(published?.versionNumber).toBe(1);
    expect(store.publishing()).toBe(false);
    expect(store.lastPublishedVersion()).toBe(1);
    expect(store.activeVersionNumber()).toBe(1);
    expect(store.page()).toBe(0);
    expect(store.size()).toBe(10);
    expect(store.totalElements()).toBe(21);
    expect(store.totalPages()).toBe(3);
    expect(store.hasNextPage()).toBe(true);
    expect(store.hasPreviousPage()).toBe(false);

    // Publicar com notas apenas espaços envia null e limpa lastPublishedVersion ao iniciar
    const pubBlankPromise = store.publish('credito-dmn', '   ');
    expect(store.lastPublishedVersion()).toBeNull();
    const blankReq = controller.expectOne('/api/v1/kie-engines/credito-dmn/publish');
    expect(blankReq.request.body).toEqual({ expectedDraftVersion: 2, releaseNotes: null });
    blankReq.flush(snapshotPayload(2), { status: 201, statusText: 'Created' });
    await flushMicrotasks();
    controller.expectOne('/api/v1/kie-engines/credito-dmn').flush(sampleEngine(2));
    controller.expectOne('/api/v1/kie-engines/credito-dmn/draft').flush(sampleDraft(2));
    controller
      .expectOne('/api/v1/kie-engines/credito-dmn/versions?page=0&size=10')
      .flush({ items: [sampleVersionSummary(2)], page: 0, size: 10, totalElements: 21, totalPages: 3 });
    await flushMicrotasks();
    controller.expectOne('/api/v1/kie-engines/credito-dmn').flush(sampleEngine(2));
    await pubBlankPromise;

    // Paginação
    const pagePromise = store.loadPage('credito-dmn', 1);
    expect(store.loading()).toBe(true);
    controller
      .expectOne('/api/v1/kie-engines/credito-dmn/versions?page=1&size=10')
      .flush({ items: [sampleVersionSummary(1)], page: 1, size: 15, totalElements: 30, totalPages: 2 });
    await pagePromise;
    expect(store.loading()).toBe(false);
    expect(store.versions()).toHaveLength(1);
    expect(store.page()).toBe(1);
    expect(store.size()).toBe(15);
    expect(store.totalElements()).toBe(30);
    expect(store.totalPages()).toBe(2);
    expect(store.hasPreviousPage()).toBe(true);
    expect(store.hasNextPage()).toBe(false);

    // Inspecionar snapshot e verificar estados de loadingSnapshot e reset
    const inspectPromise = store.inspectVersion('credito-dmn', 1);
    expect(store.loadingSnapshot()).toBe(true);
    controller.expectOne('/api/v1/kie-engines/credito-dmn/versions/1').flush(snap);
    await inspectPromise;
    expect(store.loadingSnapshot()).toBe(false);
    expect(store.selectedSnapshot()?.versionNumber).toBe(1);

    // loadContext subsequente limpa snapshot selecionado anterior
    const reloadPromise = store.loadContext('credito-dmn');
    controller.expectOne('/api/v1/kie-engines/credito-dmn').flush(sampleEngine(2));
    controller.expectOne('/api/v1/kie-engines/credito-dmn/draft').flush(sampleDraft(2));
    controller
      .expectOne('/api/v1/kie-engines/credito-dmn/versions?page=0&size=15')
      .flush({ items: [sampleVersionSummary(2)], page: 0, size: 15, totalElements: 2, totalPages: 1 });
    await reloadPromise;
    expect(store.selectedSnapshot()).toBeNull();

    store.closeSnapshot();
    expect(store.selectedSnapshot()).toBeNull();

    store.reset();
    expect(store.engine()).toBeNull();
    expect(store.draft()).toBeNull();
    expect(store.versions()).toEqual([]);
    expect(store.page()).toBe(0);
    expect(store.totalElements()).toBe(0);
    expect(store.totalPages()).toBe(0);
    expect(store.lastPublishedVersion()).toBeNull();
    expect(store.error()).toBeNull();
    expect(store.publishError()).toBeNull();
  });

  it('deve capturar erros HTTP (incluindo 404 com código distinto em draft) e restaurar flags em finally', async () => {
    // 404 com código != KIE_DRAFT_NOT_FOUND no draft NÃO é ignorado
    const loadOther404 = store.loadContext('missing');
    controller.expectOne('/api/v1/kie-engines/missing').flush(sampleEngine(null));
    controller.expectOne('/api/v1/kie-engines/missing/draft').flush(
      { title: 'Motor não encontrado', status: 404, detail: 'Ausente', code: 'KIE_ENGINE_NOT_FOUND' },
      { status: 404, statusText: 'Not Found' }
    );
    controller
      .expectOne('/api/v1/kie-engines/missing/versions?page=0&size=20')
      .flush({ items: [], page: 0, size: 20, totalElements: 0, totalPages: 0 });
    await loadOther404;
    expect(store.loading()).toBe(false);
    expect(store.error()?.code).toBe('KIE_ENGINE_NOT_FOUND');

    const pageFail = store.loadPage('credito-dmn', 0);
    controller.expectOne('/api/v1/kie-engines/credito-dmn/versions?page=0&size=20').flush(
      { title: 'Erro', status: 500, detail: 'Falha' },
      { status: 500, statusText: 'Server Error' }
    );
    await pageFail;
    expect(store.loading()).toBe(false);
    expect(store.error()?.status).toBe(500);

    const inspectFail = store.inspectVersion('credito-dmn', 99);
    expect(store.loadingSnapshot()).toBe(true);
    controller.expectOne('/api/v1/kie-engines/credito-dmn/versions/99').flush(
      { title: 'Não encontrado', status: 404, detail: 'Ausente', code: 'KIE_SNAPSHOT_NOT_FOUND' },
      { status: 404, statusText: 'Not Found' }
    );
    expect(await inspectFail).toBeNull();
    expect(store.loadingSnapshot()).toBe(false);
    expect(store.error()?.code).toBe('KIE_SNAPSHOT_NOT_FOUND');

    // Publicação com falha limpa loading/publishing em finally e mantém publishError
    const okLoad = store.loadContext('credito-dmn');
    controller.expectOne('/api/v1/kie-engines/credito-dmn').flush(sampleEngine(null));
    controller.expectOne('/api/v1/kie-engines/credito-dmn/draft').flush(sampleDraft(0));
    controller
      .expectOne('/api/v1/kie-engines/credito-dmn/versions?page=0&size=20')
      .flush({ items: [sampleVersionSummary(3)], page: 0, size: 20, totalElements: 1, totalPages: 1 });
    await okLoad;
    expect(store.error()).toBeNull();
    expect(store.activeVersionNumber()).toBe(3);

    const pubFail = store.publish('credito-dmn', null, 'idem-dup');
    controller.expectOne('/api/v1/kie-engines/credito-dmn/publish').flush(
      { title: 'Conflito', status: 409, detail: 'Payload divergente', code: 'IDEMPOTENCY_CONFLICT' },
      { status: 409, statusText: 'Conflict' }
    );
    expect(await pubFail).toBeNull();
    expect(store.publishing()).toBe(false);
    expect(store.publishError()?.code).toBe('IDEMPOTENCY_CONFLICT');
    store.clearPublishError();
    expect(store.publishError()).toBeNull();
  });
});
