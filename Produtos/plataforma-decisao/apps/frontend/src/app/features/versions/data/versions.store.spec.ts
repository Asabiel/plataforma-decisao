import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { EngineResponse } from '../../engines/models/engine.model';
import { RuleDraftResponse } from '../../rules/models/rule-draft.model';
import { VersionsStore } from './versions.store';

describe('VersionsStore', () => {
  let store: VersionsStore;
  let controller: HttpTestingController;

  const engineV0: EngineResponse = {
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

  const draftV1: RuleDraftResponse = {
    id: 'd-1',
    engineKey: 'elegibilidade-credito',
    ruleType: 'DECISION_TABLE',
    hitPolicy: 'PRIORITY',
    rules: [
      {
        id: 'r1',
        priority: 100,
        description: 'Score 750',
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

  async function flushMicrotasks(ticks = 6): Promise<void> {
    for (let i = 0; i < ticks; i += 1) {
      await Promise.resolve();
    }
  }

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting()],
    });
    store = TestBed.inject(VersionsStore);
    controller = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    controller.verify();
  });

  it('deve gerenciar estados iniciais, limpar erros ao recarregar, tolerar 404 DRAFT_NOT_FOUND e paginar', async () => {
    expect(store.loading()).toBe(false);
    expect(store.isEmpty()).toBe(true);

    const loadPromise = store.loadContext('elegibilidade-credito');
    expect(store.loading()).toBe(true);
    expect(store.isEmpty()).toBe(false);

    controller.expectOne('/api/v1/engines/elegibilidade-credito').flush(engineV0);
    controller
      .expectOne('/api/v1/engines/elegibilidade-credito/draft')
      .flush({ code: 'DRAFT_NOT_FOUND', detail: 'Sem rascunho' }, { status: 404, statusText: 'Not Found' });
    controller
      .expectOne('/api/v1/engines/elegibilidade-credito/versions?page=0&size=20')
      .flush({ items: [], page: 0, size: 20, totalElements: 0, totalPages: 0 });

    await loadPromise;
    expect(store.loading()).toBe(false);
    expect(store.engine()?.engineKey).toBe('elegibilidade-credito');
    expect(store.draft()).toBeNull();
    expect(store.error()).toBeNull();
    expect(store.isEmpty()).toBe(true);
    expect(store.activeVersionNumber()).toBeNull();
    expect(store.page()).toBe(0);
    expect(store.size()).toBe(20);
    expect(store.totalElements()).toBe(0);
    expect(store.totalPages()).toBe(0);
    expect(store.hasPreviousPage()).toBe(false);
    expect(store.hasNextPage()).toBe(false);

    // Sem rascunho retorna erro local completo
    const noDraftRes = await store.publish('elegibilidade-credito', null);
    expect(noDraftRes).toBeNull();
    expect(store.publishError()).toEqual({
      type: 'about:blank',
      title: 'Rascunho ausente',
      status: 404,
      detail: 'Crie e salve ao menos uma regra ativa no rascunho antes de publicar.',
      code: 'DRAFT_NOT_FOUND',
    });

    // Paginação com size e totalElements atualizados
    const pagePromise = store.loadPage('elegibilidade-credito', 0);
    expect(store.loading()).toBe(true);
    controller.expectOne('/api/v1/engines/elegibilidade-credito/versions?page=0&size=20').flush({
      items: [
        {
          id: 's-2',
          engineKey: 'elegibilidade-credito',
          versionNumber: 2,
          checksumSha256: 'a'.repeat(64),
          releaseNotes: 'v2',
          publicationStatus: 'SENT',
          publishedBy: 'ana',
          publishedAt: '2026-11-20T19:00:00Z',
          ruleCount: 1,
          activeRuleCount: 1,
        },
      ],
      page: 0,
      size: 10,
      totalElements: 15,
      totalPages: 2,
    });
    await pagePromise;
    expect(store.loading()).toBe(false);
    expect(store.page()).toBe(0);
    expect(store.size()).toBe(10);
    expect(store.totalElements()).toBe(15);
    expect(store.totalPages()).toBe(2);
    expect(store.hasPreviousPage()).toBe(false);
    expect(store.hasNextPage()).toBe(true);
    expect(store.activeVersionNumber()).toBe(2);

    const page2Promise = store.loadPage('elegibilidade-credito', 1);
    controller.expectOne('/api/v1/engines/elegibilidade-credito/versions?page=1&size=10').flush({
      items: [],
      page: 1,
      size: 10,
      totalElements: 15,
      totalPages: 2,
    });
    await page2Promise;
    expect(store.hasPreviousPage()).toBe(true);
    expect(store.hasNextPage()).toBe(false);

    // 404 cujo code NÃO é DRAFT_NOT_FOUND deve virar error no loadContext
    const wrong404Promise = store.loadContext('elegibilidade-credito');
    expect(store.publishError()).toBeNull();
    controller.expectOne('/api/v1/engines/elegibilidade-credito').flush(engineV0);
    controller
      .expectOne('/api/v1/engines/elegibilidade-credito/draft')
      .flush({ code: 'ENGINE_NOT_FOUND', detail: 'Outro 404' }, { status: 404, statusText: 'Not Found' });
    controller
      .expectOne('/api/v1/engines/elegibilidade-credito/versions?page=0&size=10')
      .flush({ items: [], page: 0, size: 10, totalElements: 0, totalPages: 0 });
    await wrong404Promise;
    expect(store.error()?.code).toBe('ENGINE_NOT_FOUND');
    expect(store.isEmpty()).toBe(false);
  });

  it('CT-01 / CT-03 / CT-05: deve publicar com notes null/texto, atualizar sinais e tratar erros de API', async () => {
    const loadPromise = store.loadContext('elegibilidade-credito');
    controller.expectOne('/api/v1/engines/elegibilidade-credito').flush(engineV0);
    controller.expectOne('/api/v1/engines/elegibilidade-credito/draft').flush(draftV1);
    controller
      .expectOne('/api/v1/engines/elegibilidade-credito/versions?page=0&size=20')
      .flush({ items: [], page: 0, size: 20, totalElements: 0, totalPages: 0 });
    await loadPromise;

    const pub1 = store.publish('elegibilidade-credito', '   ', 'key-1');
    expect(store.publishing()).toBe(true);
    const concurrentBlocked = await store.publish('elegibilidade-credito', 'Duplicado', 'key-2');
    expect(concurrentBlocked).toBeNull();

    const pubReq1 = controller.expectOne('/api/v1/engines/elegibilidade-credito/publish');
    expect(pubReq1.request.headers.get('Idempotency-Key')).toBe('key-1');
    expect(pubReq1.request.body).toEqual({ expectedDraftVersion: 1, releaseNotes: null });

    const snapshotV1 = {
      id: 'snap-1',
      engineKey: 'elegibilidade-credito',
      versionNumber: 1,
      contractSnapshot: { inputFields: engineV0.inputFields, outputFields: engineV0.outputFields },
      ruleType: 'DECISION_TABLE' as const,
      hitPolicy: 'PRIORITY' as const,
      rules: draftV1.rules,
      defaultOutput: draftV1.defaultOutput,
      checksumSha256: 'b'.repeat(64),
      releaseNotes: null,
      publicationStatus: 'SENT' as const,
      publishedBy: 'ana',
      publishedAt: '2026-11-20T19:00:00Z',
    };
    pubReq1.flush(snapshotV1);

    await flushMicrotasks();
    const engineAfter1 = { ...engineV0, latestPublishedVersion: 1 };
    const draftAfter1 = { ...draftV1, basedOnVersion: 1 };
    controller.match('/api/v1/engines/elegibilidade-credito').forEach((req) => req.flush(engineAfter1));
    controller.expectOne('/api/v1/engines/elegibilidade-credito/draft').flush(draftAfter1);
    controller.expectOne('/api/v1/engines/elegibilidade-credito/versions?page=0&size=20').flush({
      items: [
        {
          id: 'snap-1',
          engineKey: 'elegibilidade-credito',
          versionNumber: 1,
          checksumSha256: 'b'.repeat(64),
          releaseNotes: null,
          publicationStatus: 'SENT',
          publishedBy: 'ana',
          publishedAt: '2026-11-20T19:00:00Z',
          ruleCount: 1,
          activeRuleCount: 1,
        },
      ],
      page: 0,
      size: 20,
      totalElements: 1,
      totalPages: 1,
    });
    await flushMicrotasks();
    controller.match('/api/v1/engines/elegibilidade-credito').forEach((req) => req.flush(engineAfter1));

    const result1 = await pub1;
    expect(store.publishing()).toBe(false);
    expect(result1?.versionNumber).toBe(1);
    expect(store.lastPublishedVersion()).toBe(1);
    expect(store.activeVersionNumber()).toBe(1);
    expect(store.draft()?.basedOnVersion).toBe(1);
    expect(store.page()).toBe(0);
    expect(store.totalElements()).toBe(1);
    expect(store.totalPages()).toBe(1);

    // Publicação falhada seguido de publicação com releaseNotes preenchida limpa publishError e lastPublishedVersion
    const failPub = store.publish('elegibilidade-credito', 'Notas', 'key-2');
    expect(store.lastPublishedVersion()).toBeNull();
    controller
      .expectOne('/api/v1/engines/elegibilidade-credito/publish')
      .flush({ code: 'RN-006', detail: 'Rascunho vazio' }, { status: 422, statusText: 'Unprocessable Content' });
    expect(await failPub).toBeNull();
    expect(store.publishError()?.code).toBe('RN-006');

    const pub2 = store.publish('elegibilidade-credito', '  Com nota válida  ', 'key-3');
    expect(store.publishError()).toBeNull();
    const pubReq2 = controller.expectOne('/api/v1/engines/elegibilidade-credito/publish');
    expect(pubReq2.request.body).toEqual({ expectedDraftVersion: 1, releaseNotes: 'Com nota válida' });
    pubReq2.flush({ ...snapshotV1, versionNumber: 2, releaseNotes: 'Com nota válida' });

    await flushMicrotasks();
    const engineAfter2 = { ...engineV0, latestPublishedVersion: 2 };
    controller.match('/api/v1/engines/elegibilidade-credito').forEach((req) => req.flush(engineAfter2));
    controller.expectOne('/api/v1/engines/elegibilidade-credito/draft').flush({ ...draftAfter1, basedOnVersion: 2 });
    controller.expectOne('/api/v1/engines/elegibilidade-credito/versions?page=0&size=20').flush({
      items: [],
      page: 0,
      size: 20,
      totalElements: 2,
      totalPages: 1,
    });
    await flushMicrotasks();
    controller.match('/api/v1/engines/elegibilidade-credito').forEach((req) => req.flush(engineAfter2));
    await pub2;
    expect(store.engine()?.latestPublishedVersion).toBe(2);

    // Inspecionar snapshot -> erro -> novo contexto limpa selectedSnapshot e error
    const inspectPromise = store.inspectVersion('elegibilidade-credito', 1);
    controller.expectOne('/api/v1/engines/elegibilidade-credito/versions/1').flush(snapshotV1);
    await inspectPromise;
    expect(store.selectedSnapshot()?.versionNumber).toBe(1);

    const reloadCtx = store.loadContext('elegibilidade-credito');
    expect(store.selectedSnapshot()).toBeNull();
    controller.expectOne('/api/v1/engines/elegibilidade-credito').flush(engineAfter2);
    controller.expectOne('/api/v1/engines/elegibilidade-credito/draft').flush(draftAfter1);
    controller
      .expectOne('/api/v1/engines/elegibilidade-credito/versions?page=0&size=20')
      .flush({ items: [], page: 0, size: 20, totalElements: 2, totalPages: 1 });
    await reloadCtx;

    // Erros em loadPage e inspectVersion
    const inspectErr = store.inspectVersion('elegibilidade-credito', 99);
    controller
      .expectOne('/api/v1/engines/elegibilidade-credito/versions/99')
      .flush({ code: 'SNAPSHOT_NOT_FOUND', detail: 'Não encontrado' }, { status: 404, statusText: 'Not Found' });
    expect(await inspectErr).toBeNull();
    expect(store.error()?.code).toBe('SNAPSHOT_NOT_FOUND');

    const errPagePromise = store.loadPage('elegibilidade-credito', 0);
    expect(store.error()).toBeNull();
    controller
      .expectOne('/api/v1/engines/elegibilidade-credito/versions?page=0&size=20')
      .flush({ code: 'INTERNAL_ERROR', detail: 'Falha' }, { status: 500, statusText: 'Error' });
    await errPagePromise;
    expect(store.error()?.code).toBe('INTERNAL_ERROR');
  });
});
