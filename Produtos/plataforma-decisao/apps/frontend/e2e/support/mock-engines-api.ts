import { createHash } from 'node:crypto';
import { Page } from '@playwright/test';

interface MockInputField {
  readonly name: string;
  readonly type: string;
  readonly required: boolean;
  readonly description: string | null;
}

interface MockOutputField {
  readonly name: string;
  readonly type: string;
  readonly description: string | null;
}

interface MockEngineRecord {
  id: string;
  engineKey: string;
  name: string;
  description: string | null;
  inputFields: readonly MockInputField[];
  outputFields: readonly MockOutputField[];
  latestPublishedVersion: number | null;
  version: number;
  createdAt: string;
  updatedAt: string;
}

interface MockRuleCondition {
  readonly field: string;
  readonly operator: string;
  readonly value: unknown;
}

interface MockDecisionRule {
  readonly id: string;
  readonly order?: number;
  readonly priority: number;
  readonly description: string | null;
  readonly enabled: boolean;
  readonly conditions: readonly MockRuleCondition[];
  readonly outputs: Readonly<Record<string, unknown>>;
}

interface MockRuleDraftRecord {
  id: string;
  engineKey: string;
  ruleType: 'DECISION_TABLE';
  hitPolicy: 'FIRST' | 'PRIORITY';
  rules: readonly MockDecisionRule[];
  defaultOutput: Readonly<Record<string, unknown>>;
  basedOnVersion: number | null;
  version: number;
  updatedBy: string | null;
  createdAt: string;
  updatedAt: string;
}

interface MockRuleSnapshotRecord {
  id: string;
  engineKey: string;
  versionNumber: number;
  contractSnapshot: {
    readonly inputFields: readonly MockInputField[];
    readonly outputFields: readonly MockOutputField[];
  };
  ruleType: 'DECISION_TABLE';
  hitPolicy: 'FIRST' | 'PRIORITY';
  rules: readonly MockDecisionRule[];
  defaultOutput: Readonly<Record<string, unknown>>;
  checksumSha256: string;
  releaseNotes: string | null;
  publicationStatus: 'PENDING' | 'SENT' | 'FAILED';
  publishedBy: string | null;
  publishedAt: string;
}

interface PublishBody {
  readonly expectedDraftVersion: number;
  readonly releaseNotes: string | null;
}

interface CreateOrUpdateBody {
  readonly engineKey?: string;
  readonly name: string;
  readonly description: string | null;
  readonly inputFields: readonly MockInputField[];
  readonly outputFields: readonly MockOutputField[];
  readonly version?: number;
}

interface SaveDraftBody {
  readonly ruleType?: 'DECISION_TABLE';
  readonly hitPolicy: 'FIRST' | 'PRIORITY';
  readonly rules: readonly MockDecisionRule[];
  readonly defaultOutput?: Readonly<Record<string, unknown>>;
  readonly version: number | null;
}

interface SimulateBody {
  readonly target?: 'DRAFT' | 'PUBLISHED';
  readonly versionNumber?: number | null;
  readonly input: Readonly<Record<string, unknown>> | null;
}

function evaluateMockCondition(cond: MockRuleCondition, actual: unknown): boolean {
  if (actual === undefined || actual === null) {
    return false;
  }
  switch (cond.operator) {
    case 'EQUALS':
      return typeof actual === 'number' && typeof cond.value === 'number'
        ? actual === cond.value
        : JSON.stringify(actual) === JSON.stringify(cond.value);
    case 'NOT_EQUALS':
      return typeof actual === 'number' && typeof cond.value === 'number'
        ? actual !== cond.value
        : JSON.stringify(actual) !== JSON.stringify(cond.value);
    case 'GREATER_THAN':
      return Number(actual) > Number(cond.value);
    case 'GREATER_OR_EQUAL':
      return Number(actual) >= Number(cond.value);
    case 'LESS_THAN':
      return Number(actual) < Number(cond.value);
    case 'LESS_OR_EQUAL':
      return Number(actual) <= Number(cond.value);
    case 'CONTAINS':
      return Array.isArray(actual)
        ? actual.some((item) => item === cond.value)
        : String(actual).includes(String(cond.value));
    case 'IN':
      return Array.isArray(cond.value) && cond.value.some((item) => item === actual);
    default:
      return false;
  }
}

export interface MockTopologyInstance {
  readonly instanceId: string;
  readonly engineType?: 'NATIVE' | 'APACHE_KIE_DMN';
  readonly engineKey: string;
  readonly activeVersion: number | null;
  readonly connectivityStatus: 'ONLINE' | 'OFFLINE';
  readonly syncStatus: 'SYNCHRONIZED' | 'OUT_OF_SYNC' | 'NO_PUBLISHED_VERSION';
  readonly outdated: boolean;
  readonly hostAddress: string | null;
  readonly nodeName?: string | null;
  readonly podNamespace?: string | null;
  readonly executionsLastMinute?: number;
  readonly startedAt: string;
  readonly lastHeartbeatAt: string;
}

export interface MockKieEngineRecord {
  id: string;
  engineKey: string;
  engineType: 'APACHE_KIE_DMN';
  name: string;
  description: string | null;
  modelNamespace: string;
  modelName: string;
  latestPublishedVersion: number | null;
  version: number;
  createdAt: string;
  updatedAt: string;
}

export interface MockKieDmnDraftRecord {
  id: string;
  engineKey: string;
  dmnXml: string;
  modelSummary: {
    modelNamespace: string;
    modelName: string;
    decisionNames: string[];
    inputDataNames: string[];
  };
  xmlSizeBytes: number;
  basedOnVersion: number | null;
  version: number;
  updatedBy: string;
  createdAt: string;
  updatedAt: string;
}

export interface MockKieSnapshotRecord {
  snapshotId: string;
  engineKey: string;
  versionNumber: number;
  dmnXml: string;
  modelSummary: {
    modelNamespace: string;
    modelName: string;
    decisionNames: string[];
    inputDataNames: string[];
  };
  xmlSizeBytes: number;
  checksumSha256: string;
  releaseNotes: string | null;
  publishedBy: string | null;
  publishedAt: string;
  publicationDispatch: {
    eventId: string;
    status: 'PENDING' | 'SENT' | 'FAILED';
    attempts: number;
    lastAttemptAt: string | null;
    publishedToKafkaAt: string | null;
    lastError: string | null;
  };
}

function toMockKieVersionSummary(snap: MockKieSnapshotRecord) {
  return {
    snapshotId: snap.snapshotId,
    engineKey: snap.engineKey,
    versionNumber: snap.versionNumber,
    modelNamespace: snap.modelSummary.modelNamespace,
    modelName: snap.modelSummary.modelName,
    decisionCount: snap.modelSummary.decisionNames.length,
    xmlSizeBytes: snap.xmlSizeBytes,
    checksumSha256: snap.checksumSha256,
    releaseNotes: snap.releaseNotes,
    publishedBy: snap.publishedBy,
    publishedAt: snap.publishedAt,
    dispatchStatus: snap.publicationDispatch.status,
    publishedToKafkaAt: snap.publicationDispatch.publishedToKafkaAt,
  };
}

export async function installEnginesApiMock(
  page: Page,
  initialEngines: readonly MockEngineRecord[] = [],
  initialTopologyInstances: readonly MockTopologyInstance[] = [],
  initialKieEngines: readonly MockKieEngineRecord[] = [],
  initialKieDrafts: readonly MockKieDmnDraftRecord[] = []
): Promise<void> {
  if (process.env['E2E_LIVE_BACKEND'] === 'true') {
    return;
  }

  const store = new Map<string, MockEngineRecord>(
    initialEngines.map((engine) => [engine.engineKey, engine])
  );
  const kieStore = new Map<string, MockKieEngineRecord>(
    initialKieEngines.map((engine) => [engine.engineKey, engine])
  );
  const kieDraftStore = new Map<string, MockKieDmnDraftRecord>(
    initialKieDrafts.map((draft) => [draft.engineKey, draft])
  );
  const kieSnapshotsStore = new Map<string, MockKieSnapshotRecord[]>();
  const kieVersionSequenceStore = new Map<string, number>();
  const kieIdempotencyStore = new Map<
    string,
    { requestHash: string; snapshot: MockKieSnapshotRecord }
  >();
  const draftStore = new Map<string, MockRuleDraftRecord>();
  const snapshotsStore = new Map<string, MockRuleSnapshotRecord[]>();
  const idempotencyStore = new Map<string, { requestHash: string; snapshot: MockRuleSnapshotRecord }>();
  const topologyInstances = [...initialTopologyInstances];

  const buildEngineSummary = (
    engineType: 'NATIVE' | 'APACHE_KIE_DMN',
    engineKey: string,
    statusFilter: string | null,
    syncFilter: string | null
  ) => {
    const engine = engineType === 'APACHE_KIE_DMN' ? kieStore.get(engineKey) : store.get(engineKey);
    const matching = topologyInstances
      .map((inst) => ({
        ...inst,
        engineType: inst.engineType ?? ('NATIVE' as const),
        executionsLastMinute: inst.connectivityStatus === 'OFFLINE' ? 0 : (inst.executionsLastMinute ?? 0),
        nodeName: inst.nodeName ?? null,
        podNamespace: inst.podNamespace ?? null,
      }))
      .filter((inst) => {
        if (inst.engineType !== engineType || inst.engineKey !== engineKey) return false;
        if (statusFilter && inst.connectivityStatus !== statusFilter) return false;
        if (syncFilter && inst.syncStatus !== syncFilter) return false;
        return true;
      });
    const onlineCount = matching.filter((i) => i.connectivityStatus === 'ONLINE').length;
    const offlineCount = matching.length - onlineCount;
    const outOfSyncCount = matching.filter((i) => i.outdated).length;
    return {
      engineType,
      engineKey,
      engineName: engine?.name ?? engineKey,
      registered: Boolean(engine),
      latestPublishedVersion: engine?.latestPublishedVersion ?? null,
      onlineCount,
      offlineCount,
      outOfSyncCount,
      totalExecutionsLastMinute: matching.reduce((acc, i) => acc + i.executionsLastMinute, 0),
      instances: matching,
    };
  };

  await page.route('**/api/v1/topology**', async (route) => {
    const request = route.request();
    const url = new URL(request.url());
    const engineFilter = (url.searchParams.get('engineKey') ?? '').trim();
    const typeFilter = (url.searchParams.get('engineType') ?? '').trim();
    const statusFilter = url.searchParams.get('status');
    const syncFilter = url.searchParams.get('syncStatus');

    const groupKeys = new Map<string, { engineType: 'NATIVE' | 'APACHE_KIE_DMN'; engineKey: string }>();
    for (const k of store.keys()) {
      groupKeys.set(`NATIVE:${k}`, { engineType: 'NATIVE', engineKey: k });
    }
    for (const k of kieStore.keys()) {
      groupKeys.set(`APACHE_KIE_DMN:${k}`, { engineType: 'APACHE_KIE_DMN', engineKey: k });
    }
    for (const inst of topologyInstances) {
      const t = inst.engineType ?? 'NATIVE';
      groupKeys.set(`${t}:${inst.engineKey}`, { engineType: t, engineKey: inst.engineKey });
    }
    const hasInstanceFilter = Boolean(statusFilter || syncFilter);
    const engines = Array.from(groupKeys.values())
      .sort((a, b) => a.engineKey.localeCompare(b.engineKey) || a.engineType.localeCompare(b.engineType))
      .filter((g) => !typeFilter || g.engineType === typeFilter)
      .filter((g) => !engineFilter || g.engineKey === engineFilter)
      .map((g) => buildEngineSummary(g.engineType, g.engineKey, statusFilter, syncFilter))
      .filter((g) => !hasInstanceFilter || g.instances.length > 0);

    await route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify({
        evaluatedAt: new Date().toISOString(),
        heartbeatTimeoutSeconds: 30,
        totalEngines: engines.length,
        totalOnlineInstances: engines.reduce((acc, g) => acc + g.onlineCount, 0),
        totalOfflineInstances: engines.reduce((acc, g) => acc + g.offlineCount, 0),
        totalOutOfSyncInstances: engines.reduce((acc, g) => acc + g.outOfSyncCount, 0),
        totalExecutionsLastMinute: engines.reduce((acc, g) => acc + g.totalExecutionsLastMinute, 0),
        engines,
      }),
    });
  });

  await page.route('**/api/v1/engines**', async (route) => {
    const request = route.request();
    const url = new URL(request.url());
    const pathname = url.pathname;
    const method = request.method();

    if (pathname === '/api/v1/engines' && method === 'GET') {
      const search = (url.searchParams.get('search') ?? '').trim().toLowerCase();
      const sort = url.searchParams.get('sort') ?? 'createdAt,desc';
      const pageIdx = Number.parseInt(url.searchParams.get('page') ?? '0', 10) || 0;
      const size = Number.parseInt(url.searchParams.get('size') ?? '20', 10) || 20;

      let records = Array.from(store.values());
      if (search.length > 0) {
        records = records.filter(
          (item) =>
            item.engineKey.toLowerCase().includes(search) ||
            item.name.toLowerCase().includes(search)
        );
      }

      if (sort === 'name,asc') {
        records.sort((a, b) => a.name.localeCompare(b.name));
      } else if (sort === 'engineKey,asc') {
        records.sort((a, b) => a.engineKey.localeCompare(b.engineKey));
      } else {
        records.sort((a, b) => b.createdAt.localeCompare(a.createdAt));
      }

      const totalElements = records.length;
      const totalPages = totalElements === 0 ? 0 : Math.ceil(totalElements / size);
      const sliced = records.slice(pageIdx * size, pageIdx * size + size).map((item) => ({
        id: item.id,
        engineKey: item.engineKey,
        name: item.name,
        description: item.description,
        inputFieldCount: item.inputFields.length,
        outputFieldCount: item.outputFields.length,
        latestPublishedVersion: item.latestPublishedVersion,
        version: item.version,
        createdAt: item.createdAt,
        updatedAt: item.updatedAt,
      }));

      await route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify({
          items: sliced,
          page: pageIdx,
          size,
          totalElements,
          totalPages,
        }),
      });
      return;
    }

    if (pathname === '/api/v1/engines' && method === 'POST') {
      const body = request.postDataJSON() as CreateOrUpdateBody;
      const key = (body.engineKey ?? '').trim();

      if (store.has(key)) {
        await route.fulfill({
          status: 409,
          contentType: 'application/problem+json',
          body: JSON.stringify({
            type: 'https://api.plataforma-decisao.local/errors/conflict',
            title: 'Conflito de cadastro de motor',
            status: 409,
            detail: `Já existe um motor cadastrado com o engineKey '${key}'.`,
            instance: '/api/v1/engines',
            code: 'RN-001',
            correlationId: 'e2e-corr-rn001',
            errors: [{ field: 'engineKey', message: 'engineKey já cadastrado.' }],
          }),
        });
        return;
      }

      const now = new Date().toISOString();
      const created: MockEngineRecord = {
        id: `eng-${store.size + 1}`,
        engineKey: key,
        name: body.name,
        description: body.description,
        inputFields: body.inputFields,
        outputFields: body.outputFields,
        latestPublishedVersion: null,
        version: 0,
        createdAt: now,
        updatedAt: now,
      };
      store.set(key, created);

      await route.fulfill({
        status: 201,
        headers: { Location: `/api/v1/engines/${encodeURIComponent(key)}` },
        contentType: 'application/json',
        body: JSON.stringify(created),
      });
      return;
    }

    // Intercepta /api/v1/engines/{engineKey}/simulate antes da rota genérica
    const simulateMatch = /^\/api\/v1\/engines\/([^/]+)\/simulate$/.exec(pathname);
    if (simulateMatch && method === 'POST') {
      const key = decodeURIComponent(simulateMatch[1]);
      const existingEngine = store.get(key);
      if (!existingEngine) {
        await route.fulfill({
          status: 404,
          contentType: 'application/problem+json',
          body: JSON.stringify({
            type: 'https://api.plataforma-decisao.local/errors/not-found',
            title: 'Motor não encontrado',
            status: 404,
            detail: `Motor '${key}' não encontrado.`,
            instance: pathname,
            code: 'ENGINE_NOT_FOUND',
          }),
        });
        return;
      }

      const body = request.postDataJSON() as SimulateBody;
      const target = body.target ?? 'DRAFT';
      let evalSource: {
        hitPolicy: 'FIRST' | 'PRIORITY';
        rules: readonly MockDecisionRule[];
        defaultOutput: Readonly<Record<string, unknown>>;
        ruleVersion: number | null;
      };

      if (target === 'PUBLISHED') {
        const snapshots = snapshotsStore.get(key) ?? [];
        const chosen =
          body.versionNumber !== undefined && body.versionNumber !== null
            ? snapshots.find((s) => s.versionNumber === body.versionNumber)
            : snapshots[snapshots.length - 1];
        if (!chosen) {
          await route.fulfill({
            status: 404,
            contentType: 'application/problem+json',
            body: JSON.stringify({
              type: 'https://api.plataforma-decisao.local/errors/snapshot-not-found',
              title: 'Snapshot publicado não encontrado',
              status: 404,
              detail: `O motor '${key}' não possui a versão publicada solicitada.`,
              instance: pathname,
              code: 'SNAPSHOT_NOT_FOUND',
            }),
          });
          return;
        }
        evalSource = {
          hitPolicy: chosen.hitPolicy,
          rules: chosen.rules,
          defaultOutput: chosen.defaultOutput,
          ruleVersion: chosen.versionNumber,
        };
      } else {
        const existingDraft = draftStore.get(key);
        if (!existingDraft) {
          await route.fulfill({
            status: 404,
            contentType: 'application/problem+json',
            body: JSON.stringify({
              type: 'https://api.plataforma-decisao.local/errors/draft-not-found',
              title: 'Rascunho de regras não encontrado',
              status: 404,
              detail: `O motor '${key}' ainda não possui rascunho salvo.`,
              instance: pathname,
              code: 'DRAFT_NOT_FOUND',
            }),
          });
          return;
        }
        evalSource = {
          hitPolicy: existingDraft.hitPolicy,
          rules: existingDraft.rules,
          defaultOutput: existingDraft.defaultOutput,
          ruleVersion: null,
        };
      }

      const inputMap = body.input ?? {};
      const missingRequired = existingEngine.inputFields.filter(
        (f) => f.required && (inputMap[f.name] === undefined || inputMap[f.name] === null)
      );
      if (missingRequired.length > 0) {
        await route.fulfill({
          status: 422,
          contentType: 'application/problem+json',
          body: JSON.stringify({
            type: 'https://api.plataforma-decisao.local/errors/business-rule-violation',
            title: 'Payload de entrada inválido',
            status: 422,
            detail: 'O payload de entrada não atende ao contrato do motor.',
            instance: pathname,
            code: 'INVALID_EVALUATION_INPUT',
            errors: missingRequired.map((f) => ({
              field: f.name,
              message: `O campo obrigatório '${f.name}' está ausente ou nulo.`,
            })),
          }),
        });
        return;
      }

      let winner: MockDecisionRule | null = null;
      let fallbackRule: MockDecisionRule | null = null;
      const evaluatedRules: Array<Record<string, unknown>> = [];

      for (let i = 0; i < evalSource.rules.length; i += 1) {
        const rule = evalSource.rules[i];
        if (!rule.enabled) {
          evaluatedRules.push({
            ruleId: rule.id,
            order: rule.order ?? i,
            priority: rule.priority,
            description: rule.description,
            status: 'SKIPPED_DISABLED',
            fallback: rule.conditions.length === 0,
            conditionResults: [],
          });
          continue;
        }
        if (rule.conditions.length === 0) {
          fallbackRule = rule;
          evaluatedRules.push({
            ruleId: rule.id,
            order: rule.order ?? i,
            priority: rule.priority,
            description: rule.description,
            status: 'NOT_MATCHED',
            fallback: true,
            conditionResults: [],
          });
          continue;
        }
        if (evalSource.hitPolicy === 'FIRST' && winner) {
          evaluatedRules.push({
            ruleId: rule.id,
            order: rule.order ?? i,
            priority: rule.priority,
            description: rule.description,
            status: 'SKIPPED_AFTER_FIRST',
            fallback: false,
            conditionResults: [],
          });
          continue;
        }
        const condTraces = rule.conditions.map((cond) => ({
          field: cond.field,
          operator: cond.operator,
          expectedValue: cond.value,
          actualValue: inputMap[cond.field] ?? null,
          satisfied: evaluateMockCondition(cond, inputMap[cond.field]),
        }));
        const allOk = condTraces.every((c) => c.satisfied);
        evaluatedRules.push({
          ruleId: rule.id,
          order: rule.order ?? i,
          priority: rule.priority,
          description: rule.description,
          status: allOk ? 'MATCHED' : 'NOT_MATCHED',
          fallback: false,
          conditionResults: condTraces,
        });
        if (
          allOk &&
          (!winner ||
            (evalSource.hitPolicy === 'PRIORITY' && rule.priority > winner.priority))
        ) {
          winner = rule;
        }
      }

      if (!winner && fallbackRule) {
        const fbTrace = evaluatedRules.find((r) => r['ruleId'] === fallbackRule!.id);
        if (fbTrace) {
          fbTrace['status'] = 'MATCHED';
        }
      }

      const applied = winner ?? fallbackRule;
      const fallbackApplied = !winner && fallbackRule !== null;

      await route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify({
          engineKey: key,
          target,
          ruleVersion: evalSource.ruleVersion,
          matched: applied !== null,
          fallbackApplied,
          appliedRuleId: applied?.id ?? null,
          appliedRuleDescription: applied?.description ?? null,
          output: applied?.outputs ?? evalSource.defaultOutput,
          evaluatedRules,
          evaluationTimeMs: 0.42,
        }),
      });
      return;
    }

    // Intercepta /api/v1/engines/{engineKey}/publish
    const publishMatch = /^\/api\/v1\/engines\/([^/]+)\/publish$/.exec(pathname);
    if (publishMatch && method === 'POST') {
      const key = decodeURIComponent(publishMatch[1]);
      const existingEngine = store.get(key);
      if (!existingEngine) {
        await route.fulfill({
          status: 404,
          contentType: 'application/problem+json',
          body: JSON.stringify({
            type: 'https://api.plataforma-decisao.local/errors/not-found',
            title: 'Motor não encontrado',
            status: 404,
            detail: `Motor '${key}' não encontrado.`,
            instance: pathname,
            code: 'ENGINE_NOT_FOUND',
          }),
        });
        return;
      }

      const body = request.postDataJSON() as PublishBody;
      const idempKey = request.headers()['idempotency-key'];
      const requestHash = `${key}:${body.expectedDraftVersion}:${body.releaseNotes ?? ''}`;
      if (idempKey && idempotencyStore.has(`${key}:${idempKey}`)) {
        const prev = idempotencyStore.get(`${key}:${idempKey}`)!;
        if (prev.requestHash !== requestHash) {
          await route.fulfill({
            status: 409,
            contentType: 'application/problem+json',
            body: JSON.stringify({
              type: 'https://api.plataforma-decisao.local/errors/idempotency-conflict',
              title: 'Conflito de idempotência',
              status: 409,
              detail: 'Idempotency-Key reutilizada com payload diferente.',
              instance: pathname,
              code: 'IDEMPOTENCY_CONFLICT',
            }),
          });
          return;
        }
        await route.fulfill({
          status: 200,
          contentType: 'application/json',
          body: JSON.stringify(prev.snapshot),
        });
        return;
      }

      const existingDraft = draftStore.get(key);
      if (!existingDraft) {
        await route.fulfill({
          status: 404,
          contentType: 'application/problem+json',
          body: JSON.stringify({
            type: 'https://api.plataforma-decisao.local/errors/draft-not-found',
            title: 'Rascunho de regras não encontrado',
            status: 404,
            detail: `O motor '${key}' ainda não possui rascunho salvo.`,
            instance: pathname,
            code: 'DRAFT_NOT_FOUND',
          }),
        });
        return;
      }

      if (body.expectedDraftVersion !== existingDraft.version) {
        await route.fulfill({
          status: 409,
          contentType: 'application/problem+json',
          body: JSON.stringify({
            type: 'https://api.plataforma-decisao.local/errors/optimistic-lock-conflict',
            title: 'Conflito de concorrência otimista',
            status: 409,
            detail: 'Versão do rascunho desatualizada.',
            instance: pathname,
            code: 'OPTIMISTIC_LOCK_CONFLICT',
          }),
        });
        return;
      }

      const activeRules = existingDraft.rules.filter((r) => r.enabled);
      if (activeRules.length < 1) {
        await route.fulfill({
          status: 422,
          contentType: 'application/problem+json',
          body: JSON.stringify({
            type: 'https://api.plataforma-decisao.local/errors/business-rule-violation',
            title: 'Regra de negócio violada',
            status: 422,
            detail: `Não é possível publicar '${key}' sem ao menos 1 regra ativa (RN-006).`,
            instance: pathname,
            code: 'RN-006',
          }),
        });
        return;
      }

      const snapshots = snapshotsStore.get(key) ?? [];
      const versionNumber = snapshots.length + 1;
      const now = new Date().toISOString();
      const snapshot: MockRuleSnapshotRecord = {
        id: `snap-${key}-${versionNumber}`,
        engineKey: key,
        versionNumber,
        contractSnapshot: {
          inputFields: existingEngine.inputFields,
          outputFields: existingEngine.outputFields,
        },
        ruleType: 'DECISION_TABLE',
        hitPolicy: existingDraft.hitPolicy,
        rules: existingDraft.rules,
        defaultOutput: existingDraft.defaultOutput,
        checksumSha256: `${String(versionNumber).repeat(64).slice(0, 64)}`,
        releaseNotes: body.releaseNotes?.trim() ? body.releaseNotes.trim() : null,
        publicationStatus: 'SENT',
        publishedBy: request.headers()['x-actor-id'] ?? 'e2e-user',
        publishedAt: now,
      };
      snapshots.push(snapshot);
      snapshotsStore.set(key, snapshots);
      existingEngine.latestPublishedVersion = versionNumber;
      existingEngine.updatedAt = now;
      existingDraft.basedOnVersion = versionNumber;
      if (idempKey) {
        idempotencyStore.set(`${key}:${idempKey}`, { requestHash, snapshot });
      }

      await route.fulfill({
        status: 201,
        headers: { Location: `/api/v1/engines/${encodeURIComponent(key)}/versions/${versionNumber}` },
        contentType: 'application/json',
        body: JSON.stringify(snapshot),
      });
      return;
    }

    // Intercepta /api/v1/engines/{engineKey}/versions...
    const versionsListMatch = /^\/api\/v1\/engines\/([^/]+)\/versions$/.exec(pathname);
    if (versionsListMatch && method === 'GET') {
      const key = decodeURIComponent(versionsListMatch[1]);
      if (!store.has(key)) {
        await route.fulfill({ status: 404, contentType: 'application/problem+json', body: JSON.stringify({ status: 404, code: 'ENGINE_NOT_FOUND', detail: 'Motor não encontrado' }) });
        return;
      }
      const pageIdx = Number.parseInt(url.searchParams.get('page') ?? '0', 10) || 0;
      const size = Number.parseInt(url.searchParams.get('size') ?? '20', 10) || 20;
      const all = [...(snapshotsStore.get(key) ?? [])].sort((a, b) => b.versionNumber - a.versionNumber);
      const totalElements = all.length;
      const totalPages = totalElements === 0 ? 0 : Math.ceil(totalElements / size);
      const items = all.slice(pageIdx * size, pageIdx * size + size).map((s) => ({
        id: s.id,
        engineKey: s.engineKey,
        versionNumber: s.versionNumber,
        checksumSha256: s.checksumSha256,
        releaseNotes: s.releaseNotes,
        publicationStatus: s.publicationStatus,
        publishedBy: s.publishedBy,
        publishedAt: s.publishedAt,
        ruleCount: s.rules.length,
        activeRuleCount: s.rules.filter((r) => r.enabled).length,
      }));
      await route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify({ items, page: pageIdx, size, totalElements, totalPages }),
      });
      return;
    }

    const versionDetailMatch = /^\/api\/v1\/engines\/([^/]+)\/versions\/([^/]+)$/.exec(pathname);
    if (versionDetailMatch) {
      const key = decodeURIComponent(versionDetailMatch[1]);
      const verParam = versionDetailMatch[2];
      if (method !== 'GET') {
        await route.fulfill({
          status: 405,
          contentType: 'application/problem+json',
          body: JSON.stringify({ status: 405, code: 'METHOD_NOT_ALLOWED', detail: 'Snapshot publicado é imutável.' }),
        });
        return;
      }
      const snapshots = snapshotsStore.get(key) ?? [];
      const found =
        verParam === 'latest'
          ? snapshots[snapshots.length - 1]
          : snapshots.find((s) => s.versionNumber === Number.parseInt(verParam, 10));
      if (!found) {
        await route.fulfill({
          status: 404,
          contentType: 'application/problem+json',
          body: JSON.stringify({ status: 404, code: 'SNAPSHOT_NOT_FOUND', detail: 'Snapshot não encontrado.' }),
        });
        return;
      }
      await route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(found) });
      return;
    }

    // Intercepta /api/v1/engines/{engineKey}/draft antes da rota genérica /api/v1/engines/{engineKey}
    const draftMatch = /^\/api\/v1\/engines\/([^/]+)\/draft$/.exec(pathname);
    if (draftMatch) {
      const key = decodeURIComponent(draftMatch[1]);
      const existingEngine = store.get(key);

      if (!existingEngine) {
        await route.fulfill({
          status: 404,
          contentType: 'application/problem+json',
          body: JSON.stringify({
            type: 'https://api.plataforma-decisao.local/errors/not-found',
            title: 'Motor não encontrado',
            status: 404,
            detail: `Motor '${key}' não encontrado.`,
            instance: pathname,
            code: 'ENGINE_NOT_FOUND',
          }),
        });
        return;
      }

      if (method === 'GET') {
        const existingDraft = draftStore.get(key);
        if (!existingDraft) {
          await route.fulfill({
            status: 404,
            contentType: 'application/problem+json',
            body: JSON.stringify({
              type: 'https://api.plataforma-decisao.local/errors/not-found',
              title: 'Rascunho de regras não encontrado',
              status: 404,
              detail: `O motor '${key}' ainda não possui rascunho de Tabela de Decisão.`,
              instance: pathname,
              code: 'DRAFT_NOT_FOUND',
            }),
          });
          return;
        }

        await route.fulfill({
          status: 200,
          contentType: 'application/json',
          body: JSON.stringify(existingDraft),
        });
        return;
      }

      if (method === 'PUT') {
        const body = request.postDataJSON() as SaveDraftBody;
        const existingDraft = draftStore.get(key);

        if (
          (existingDraft && body.version !== existingDraft.version) ||
          (!existingDraft && body.version !== null && body.version !== undefined)
        ) {
          await route.fulfill({
            status: 409,
            contentType: 'application/problem+json',
            body: JSON.stringify({
              type: 'https://api.plataforma-decisao.local/errors/conflict',
              title: 'Conflito de concorrência otimista',
              status: 409,
              detail: 'O rascunho foi modificado por outro usuário.',
              instance: pathname,
              code: 'OPTIMISTIC_LOCK_CONFLICT',
            }),
          });
          return;
        }

        const seenIds = new Set<string>();
        let fallbackCount = 0;
        for (const rule of body.rules ?? []) {
          if (seenIds.has(rule.id)) {
            await route.fulfill({
              status: 422,
              contentType: 'application/problem+json',
              body: JSON.stringify({
                type: 'https://api.plataforma-decisao.local/errors/unprocessable-entity',
                title: 'Definição de regra inválida',
                status: 422,
                detail: `Identificador de regra duplicado na tabela: '${rule.id}'.`,
                instance: pathname,
                code: 'INVALID_RULE_DEFINITION',
                errors: [{ field: 'rules.id', message: `ID duplicado: '${rule.id}'.` }],
              }),
            });
            return;
          }
          seenIds.add(rule.id);

          if ((rule.conditions?.length ?? 0) === 0) {
            fallbackCount += 1;
            if (fallbackCount > 1) {
              await route.fulfill({
                status: 422,
                contentType: 'application/problem+json',
                body: JSON.stringify({
                  type: 'https://api.plataforma-decisao.local/errors/unprocessable-entity',
                  title: 'Definição de regra inválida',
                  status: 422,
                  detail:
                    'A tabela de decisão permite no máximo 1 linha fallback sem condições (RN-004).',
                  instance: pathname,
                  code: 'INVALID_RULE_DEFINITION',
                  errors: [{ field: 'rules', message: 'Mais de uma linha fallback detectada.' }],
                }),
              });
              return;
            }
          }
        }

        const now = new Date().toISOString();
        const normalizedRules: MockDecisionRule[] = (body.rules ?? []).map((rule, index) => ({
          ...rule,
          order: index,
        }));

        const savedDraft: MockRuleDraftRecord = {
          id: existingDraft?.id ?? `draft-${draftStore.size + 1}`,
          engineKey: key,
          ruleType: 'DECISION_TABLE',
          hitPolicy: body.hitPolicy,
          rules: normalizedRules,
          defaultOutput: body.defaultOutput ?? {},
          basedOnVersion: existingDraft?.basedOnVersion ?? null,
          version: existingDraft ? existingDraft.version + 1 : 0,
          updatedBy: existingDraft?.updatedBy ?? null,
          createdAt: existingDraft?.createdAt ?? now,
          updatedAt: now,
        };
        draftStore.set(key, savedDraft);

        await route.fulfill({
          status: 200,
          contentType: 'application/json',
          body: JSON.stringify(savedDraft),
        });
        return;
      }
    }

    const instancesMatch = pathname.match(/^\/api\/v1\/engines\/([^/]+)\/instances$/);
    if (instancesMatch && method === 'GET') {
      const key = decodeURIComponent(instancesMatch[1]);
      if (!store.has(key)) {
        await route.fulfill({
          status: 404,
          contentType: 'application/problem+json',
          body: JSON.stringify({
            type: 'https://api.plataforma-decisao.local/errors/not-found',
            title: 'Motor não encontrado',
            status: 404,
            detail: `Motor '${key}' não encontrado.`,
            instance: pathname,
            code: 'ENGINE_NOT_FOUND',
          }),
        });
        return;
      }
      await route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify(buildEngineSummary('NATIVE', key, null, null)),
      });
      return;
    }

    const prefix = '/api/v1/engines/';
    if (pathname.startsWith(prefix)) {
      const key = decodeURIComponent(pathname.slice(prefix.length));
      const existing = store.get(key);

      if (!existing) {
        await route.fulfill({
          status: 404,
          contentType: 'application/problem+json',
          body: JSON.stringify({
            type: 'https://api.plataforma-decisao.local/errors/not-found',
            title: 'Motor não encontrado',
            status: 404,
            detail: `Motor '${key}' não encontrado.`,
            instance: pathname,
            code: 'ENGINE_NOT_FOUND',
          }),
        });
        return;
      }

      if (method === 'GET') {
        await route.fulfill({
          status: 200,
          contentType: 'application/json',
          body: JSON.stringify(existing),
        });
        return;
      }

      if (method === 'PUT') {
        const body = request.postDataJSON() as CreateOrUpdateBody;
        if (body.version !== existing.version) {
          await route.fulfill({
            status: 409,
            contentType: 'application/problem+json',
            body: JSON.stringify({
              type: 'https://api.plataforma-decisao.local/errors/conflict',
              title: 'Conflito de concorrência otimista',
              status: 409,
              detail: 'O motor foi atualizado por outro usuário.',
              instance: pathname,
              code: 'OPTIMISTIC_LOCK_CONFLICT',
            }),
          });
          return;
        }

        const updated: MockEngineRecord = {
          ...existing,
          name: body.name,
          description: body.description,
          inputFields: body.inputFields,
          outputFields: body.outputFields,
          version: existing.version + 1,
          updatedAt: new Date().toISOString(),
        };
        store.set(key, updated);

        await route.fulfill({
          status: 200,
          contentType: 'application/json',
          body: JSON.stringify(updated),
        });
        return;
      }
    }

    await route.continue();
  });

  await page.route('**/api/v1/kie-engines**', async (route) => {
    const request = route.request();
    const url = new URL(request.url());
    const pathname = url.pathname;
    const method = request.method();

    if (pathname === '/api/v1/kie-engines' && method === 'GET') {
      const search = (url.searchParams.get('search') ?? '').trim().toLowerCase();
      const sort = url.searchParams.get('sort') ?? 'createdAt,desc';
      const pageIndex = Number(url.searchParams.get('page') ?? '0');
      const size = Number(url.searchParams.get('size') ?? '20');

      const all = Array.from(kieStore.values()).filter((item) => {
        if (!search) return true;
        return (
          item.engineKey.toLowerCase().includes(search) ||
          item.name.toLowerCase().includes(search) ||
          (item.description ?? '').toLowerCase().includes(search) ||
          item.modelName.toLowerCase().includes(search)
        );
      });

      const [sortField, sortDir] = sort.split(',');
      all.sort((a, b) => {
        let cmp = 0;
        if (sortField === 'name') {
          cmp = a.name.localeCompare(b.name);
        } else if (sortField === 'engineKey') {
          cmp = a.engineKey.localeCompare(b.engineKey);
        } else {
          cmp = a.createdAt.localeCompare(b.createdAt);
        }
        return sortDir === 'asc' ? cmp : -cmp;
      });

      const start = pageIndex * size;
      const sliced = all.slice(start, start + size);
      const totalPages = size > 0 ? Math.ceil(all.length / size) : 0;

      await route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify({
          items: sliced,
          page: pageIndex,
          size,
          totalElements: all.length,
          totalPages,
        }),
      });
      return;
    }

    if (pathname === '/api/v1/kie-engines' && method === 'POST') {
      const body = request.postDataJSON() as {
        engineKey: string;
        name: string;
        description: string | null;
        modelNamespace: string;
        modelName: string;
      };
      if (kieStore.has(body.engineKey)) {
        await route.fulfill({
          status: 409,
          contentType: 'application/problem+json',
          body: JSON.stringify({
            type: 'https://api.plataforma-decisao.local/errors/kie-engine-already-exists',
            title: 'Conflito de cadastro de motor DMN (KIE)',
            status: 409,
            detail: `Já existe um motor DMN (KIE) cadastrado com o engineKey '${body.engineKey}'.`,
            instance: pathname,
            code: 'KIE_ENGINE_ALREADY_EXISTS',
            errors: [{ field: 'engineKey', message: 'engineKey já cadastrado.' }],
          }),
        });
        return;
      }

      const now = new Date().toISOString();
      const created: MockKieEngineRecord = {
        id: `kie-${Date.now()}`,
        engineKey: body.engineKey,
        engineType: 'APACHE_KIE_DMN',
        name: body.name,
        description: body.description ?? null,
        modelNamespace: body.modelNamespace,
        modelName: body.modelName,
        latestPublishedVersion: null,
        version: 0,
        createdAt: now,
        updatedAt: now,
      };
      kieStore.set(created.engineKey, created);
      await route.fulfill({
        status: 201,
        contentType: 'application/json',
        body: JSON.stringify(created),
      });
      return;
    }

    const kiePrefix = '/api/v1/kie-engines/';
    if (pathname.startsWith(kiePrefix)) {
      const remainder = pathname.slice(kiePrefix.length);
      if (remainder.endsWith('/instances') && method === 'GET') {
        const key = decodeURIComponent(remainder.slice(0, -'/instances'.length));
        if (!kieStore.has(key)) {
          await route.fulfill({
            status: 404,
            contentType: 'application/problem+json',
            body: JSON.stringify({
              type: 'https://api.plataforma-decisao.local/errors/kie-engine-not-found',
              title: 'Motor DMN (KIE) não encontrado',
              status: 404,
              detail: `Motor DMN (KIE) '${key}' não encontrado.`,
              instance: pathname,
              code: 'KIE_ENGINE_NOT_FOUND',
            }),
          });
          return;
        }
        await route.fulfill({
          status: 200,
          contentType: 'application/json',
          body: JSON.stringify(buildEngineSummary('APACHE_KIE_DMN', key, null, null)),
        });
        return;
      }
      if (remainder.endsWith('/draft')) {
        const key = decodeURIComponent(remainder.slice(0, -'/draft'.length));
        const existingEngine = kieStore.get(key);
        if (!existingEngine) {
          await route.fulfill({
            status: 404,
            contentType: 'application/problem+json',
            body: JSON.stringify({
              type: 'https://api.plataforma-decisao.local/errors/kie-engine-not-found',
              title: 'Motor DMN (KIE) não encontrado',
              status: 404,
              detail: `Motor DMN (KIE) '${key}' não encontrado.`,
              instance: pathname,
              code: 'KIE_ENGINE_NOT_FOUND',
            }),
          });
          return;
        }

        const currentDraft = kieDraftStore.get(key);
        if (method === 'GET') {
          if (!currentDraft) {
            await route.fulfill({
              status: 404,
              contentType: 'application/problem+json',
              body: JSON.stringify({
                type: 'https://api.plataforma-decisao.local/errors/kie-draft-not-found',
                title: 'Rascunho DMN não encontrado',
                status: 404,
                detail: `Nenhum rascunho DMN encontrado para o motor '${key}'.`,
                instance: pathname,
                code: 'KIE_DRAFT_NOT_FOUND',
              }),
            });
            return;
          }
          await route.fulfill({
            status: 200,
            contentType: 'application/json',
            body: JSON.stringify(currentDraft),
          });
          return;
        }

        if (method === 'PUT') {
          const body = request.postDataJSON() as { dmnXml?: string; version?: number | null };
          const dmnXml = body?.dmnXml ?? '';
          const xmlSizeBytes = Buffer.byteLength(dmnXml, 'utf8');

          if (xmlSizeBytes > 524_288) {
            await route.fulfill({
              status: 400,
              contentType: 'application/problem+json',
              body: JSON.stringify({
                type: 'https://api.plataforma-decisao.local/errors/dmn-payload-too-large',
                title: 'Payload DMN acima do limite permitido',
                status: 400,
                detail: `O payload XML DMN (${xmlSizeBytes} bytes) excede o limite de 524.288 bytes (512 KB).`,
                instance: pathname,
                code: 'DMN_PAYLOAD_TOO_LARGE',
              }),
            });
            return;
          }

          if (/<!\s*(DOCTYPE|ENTITY)\b/i.test(dmnXml)) {
            await route.fulfill({
              status: 400,
              contentType: 'application/problem+json',
              body: JSON.stringify({
                type: 'https://api.plataforma-decisao.local/errors/dmn-security-violation',
                title: 'Violação de segurança XML no modelo DMN',
                status: 400,
                detail: 'Declarações DOCTYPE ou ENTITY não são permitidas no XML DMN (proteção XXE).',
                instance: pathname,
                code: 'DMN_SECURITY_VIOLATION',
              }),
            });
            return;
          }

          const hasDefinitions = /<([a-z0-9_-]+:)?definitions\b/i.test(dmnXml);
          const decisionMatches = Array.from(
            dmnXml.matchAll(/<(?:[a-z0-9_-]+:)?decision\b[^>]*\bname=["']([^"']+)["']/gi),
            (m) => m[1]
          );
          if (!hasDefinitions || decisionMatches.length === 0) {
            await route.fulfill({
              status: 422,
              contentType: 'application/problem+json',
              body: JSON.stringify({
                type: 'https://api.plataforma-decisao.local/errors/invalid-dmn-model',
                title: 'Modelo DMN inválido',
                status: 422,
                detail: 'O arquivo DMN precisa conter <definitions> e ao menos um elemento <decision> nomeado.',
                instance: pathname,
                code: 'INVALID_DMN_MODEL',
              }),
            });
            return;
          }

          const expectedVersion = currentDraft ? currentDraft.version : null;
          if ((body.version ?? null) !== expectedVersion) {
            await route.fulfill({
              status: 409,
              contentType: 'application/problem+json',
              body: JSON.stringify({
                type: 'https://api.plataforma-decisao.local/errors/optimistic-lock-conflict',
                title: 'Conflito de concorrência otimista',
                status: 409,
                detail: 'O rascunho DMN foi alterado por outro usuário.',
                instance: pathname,
                code: 'KIE_DRAFT_CONCURRENCY_CONFLICT',
              }),
            });
            return;
          }

          const inputMatches = Array.from(
            dmnXml.matchAll(/<(?:[a-z0-9_-]+:)?inputData\b[^>]*\bname=["']([^"']+)["']/gi),
            (m) => m[1]
          );
          const nsMatch = dmnXml.match(/\bnamespace=["']([^"']+)["']/i);
          const modelNameMatch = dmnXml.match(
            /<(?:[a-z0-9_-]+:)?definitions\b[^>]*\bname=["']([^"']+)["']/i
          );
          const now = new Date().toISOString();
          const savedDraft: MockKieDmnDraftRecord = {
            id: currentDraft?.id ?? `kie-draft-${Date.now()}`,
            engineKey: key,
            dmnXml,
            modelSummary: {
              modelNamespace: nsMatch?.[1] ?? existingEngine.modelNamespace,
              modelName: modelNameMatch?.[1] ?? existingEngine.modelName,
              decisionNames: Array.from(new Set(decisionMatches)).sort(),
              inputDataNames: Array.from(new Set(inputMatches)).sort(),
            },
            xmlSizeBytes,
            basedOnVersion: currentDraft?.basedOnVersion ?? null,
            version: currentDraft ? currentDraft.version + 1 : 0,
            updatedBy: 'e2e-portal-user',
            createdAt: currentDraft?.createdAt ?? now,
            updatedAt: now,
          };
          kieDraftStore.set(key, savedDraft);

          await route.fulfill({
            status: 200,
            contentType: 'application/json',
            body: JSON.stringify(savedDraft),
          });
          return;
        }
      }

      if (remainder.endsWith('/publish') && method === 'POST') {
        const key = decodeURIComponent(remainder.slice(0, -'/publish'.length));
        const existingEngine = kieStore.get(key);
        if (!existingEngine) {
          await route.fulfill({
            status: 404,
            contentType: 'application/problem+json',
            body: JSON.stringify({
              type: 'https://api.plataforma-decisao.local/errors/kie-engine-not-found',
              title: 'Motor DMN (KIE) não encontrado',
              status: 404,
              detail: `Motor DMN (KIE) '${key}' não encontrado.`,
              instance: pathname,
              code: 'KIE_ENGINE_NOT_FOUND',
            }),
          });
          return;
        }

        const body = request.postDataJSON() as PublishBody;
        const releaseNotes = body.releaseNotes?.trim() ? body.releaseNotes.trim() : null;
        const idemKey = request.headers()['idempotency-key']?.trim();
        const requestHash = JSON.stringify({
          engineKey: key,
          expectedDraftVersion: body.expectedDraftVersion,
          releaseNotes,
        });

        if (idemKey) {
          const replay = kieIdempotencyStore.get(`${key}:${idemKey}`);
          if (replay) {
            if (replay.requestHash !== requestHash) {
              await route.fulfill({
                status: 409,
                contentType: 'application/problem+json',
                body: JSON.stringify({
                  type: 'https://api.plataforma-decisao.local/errors/idempotency-conflict',
                  title: 'Conflito de Idempotency-Key',
                  status: 409,
                  detail: `Idempotency-Key '${idemKey}' já utilizada com parâmetros divergentes.`,
                  instance: pathname,
                  code: 'IDEMPOTENCY_CONFLICT',
                }),
              });
              return;
            }
            await route.fulfill({
              status: 200,
              contentType: 'application/json',
              body: JSON.stringify(replay.snapshot),
            });
            return;
          }
        }

        const currentDraft = kieDraftStore.get(key);
        if (!currentDraft) {
          await route.fulfill({
            status: 404,
            contentType: 'application/problem+json',
            body: JSON.stringify({
              type: 'https://api.plataforma-decisao.local/errors/kie-draft-not-found',
              title: 'Rascunho DMN não encontrado',
              status: 404,
              detail: `Nenhum rascunho DMN encontrado para o motor '${key}'.`,
              instance: pathname,
              code: 'KIE_DRAFT_NOT_FOUND',
            }),
          });
          return;
        }

        if (body.expectedDraftVersion !== currentDraft.version) {
          await route.fulfill({
            status: 409,
            contentType: 'application/problem+json',
            body: JSON.stringify({
              type: 'https://api.plataforma-decisao.local/errors/optimistic-lock-conflict',
              title: 'Conflito de concorrência otimista',
              status: 409,
              detail: 'O rascunho DMN foi alterado antes da publicação.',
              instance: pathname,
              code: 'KIE_DRAFT_CONCURRENCY_CONFLICT',
            }),
          });
          return;
        }

        const nextVersion = Math.max(
          kieVersionSequenceStore.get(key) ?? existingEngine.latestPublishedVersion ?? 0,
          existingEngine.latestPublishedVersion ?? 0
        ) + 1;
        kieVersionSequenceStore.set(key, nextVersion);

        const checksumSha256 = createHash('sha256').update(currentDraft.dmnXml, 'utf8').digest('hex');
        const now = new Date().toISOString();
        const actor = request.headers()['x-actor-id']?.trim() || 'e2e-portal-user';

        const snapshot: MockKieSnapshotRecord = {
          snapshotId: `kie-snap-${key}-${nextVersion}`,
          engineKey: key,
          versionNumber: nextVersion,
          dmnXml: currentDraft.dmnXml,
          modelSummary: currentDraft.modelSummary,
          xmlSizeBytes: currentDraft.xmlSizeBytes,
          checksumSha256,
          releaseNotes,
          publishedBy: actor,
          publishedAt: now,
          publicationDispatch: {
            eventId: `evt-kie-${key}-${nextVersion}`,
            status: 'SENT',
            attempts: 1,
            lastAttemptAt: now,
            publishedToKafkaAt: now,
            lastError: null,
          },
        };

        const existingSnaps = kieSnapshotsStore.get(key) ?? [];
        kieSnapshotsStore.set(key, [snapshot, ...existingSnaps]);
        kieStore.set(key, {
          ...existingEngine,
          latestPublishedVersion: nextVersion,
          updatedAt: now,
        });
        kieDraftStore.set(key, {
          ...currentDraft,
          basedOnVersion: nextVersion,
        });

        if (idemKey) {
          kieIdempotencyStore.set(`${key}:${idemKey}`, { requestHash, snapshot });
        }

        await route.fulfill({
          status: 201,
          contentType: 'application/json',
          headers: { Location: `/api/v1/kie-engines/${key}/versions/${nextVersion}` },
          body: JSON.stringify(snapshot),
        });
        return;
      }

      if (remainder.endsWith('/versions')) {
        const key = decodeURIComponent(remainder.slice(0, -'/versions'.length));
        const existingEngine = kieStore.get(key);
        if (!existingEngine) {
          await route.fulfill({
            status: 404,
            contentType: 'application/problem+json',
            body: JSON.stringify({
              type: 'https://api.plataforma-decisao.local/errors/kie-engine-not-found',
              title: 'Motor DMN (KIE) não encontrado',
              status: 404,
              detail: `Motor DMN (KIE) '${key}' não encontrado.`,
              instance: pathname,
              code: 'KIE_ENGINE_NOT_FOUND',
            }),
          });
          return;
        }
        if (method === 'GET') {
          const pageIndex = Number.parseInt(url.searchParams.get('page') ?? '0', 10) || 0;
          const size = Number.parseInt(url.searchParams.get('size') ?? '20', 10) || 20;
          const all = (kieSnapshotsStore.get(key) ?? [])
            .slice()
            .sort((a, b) => b.versionNumber - a.versionNumber);
          const start = pageIndex * size;
          const items = all.slice(start, start + size).map(toMockKieVersionSummary);
          const totalPages = size > 0 ? Math.ceil(all.length / size) : 0;

          await route.fulfill({
            status: 200,
            contentType: 'application/json',
            body: JSON.stringify({
              items,
              page: pageIndex,
              size,
              totalElements: all.length,
              totalPages,
            }),
          });
          return;
        }
      }

      const kieVersionMatch = remainder.match(/^([^/]+)\/versions\/(latest|\d+)$/);
      if (kieVersionMatch) {
        const key = decodeURIComponent(kieVersionMatch[1]);
        const verToken = kieVersionMatch[2];
        const existingEngine = kieStore.get(key);
        if (!existingEngine) {
          await route.fulfill({
            status: 404,
            contentType: 'application/problem+json',
            body: JSON.stringify({
              type: 'https://api.plataforma-decisao.local/errors/kie-engine-not-found',
              title: 'Motor DMN (KIE) não encontrado',
              status: 404,
              detail: `Motor DMN (KIE) '${key}' não encontrado.`,
              instance: pathname,
              code: 'KIE_ENGINE_NOT_FOUND',
            }),
          });
          return;
        }

        if (method !== 'GET') {
          await route.fulfill({
            status: 405,
            contentType: 'application/problem+json',
            body: JSON.stringify({
              type: 'https://api.plataforma-decisao.local/errors/method-not-allowed',
              title: 'Método não permitido',
              status: 405,
              detail: 'Snapshots DMN publicados são imutáveis e somente leitura.',
              instance: pathname,
              code: 'METHOD_NOT_ALLOWED',
            }),
          });
          return;
        }

        const snaps = (kieSnapshotsStore.get(key) ?? [])
          .slice()
          .sort((a, b) => b.versionNumber - a.versionNumber);
        const found =
          verToken === 'latest'
            ? snaps[0]
            : snaps.find((s) => s.versionNumber === Number.parseInt(verToken, 10));

        if (!found) {
          await route.fulfill({
            status: 404,
            contentType: 'application/problem+json',
            body: JSON.stringify({
              type: 'https://api.plataforma-decisao.local/errors/kie-snapshot-not-found',
              title: 'Snapshot DMN publicado não encontrado',
              status: 404,
              detail:
                verToken === 'latest'
                  ? `O motor DMN '${key}' ainda não possui versão publicada.`
                  : `A versão publicada ${verToken} não foi encontrada para o motor DMN '${key}'.`,
              instance: pathname,
              code: 'KIE_SNAPSHOT_NOT_FOUND',
            }),
          });
          return;
        }

        await route.fulfill({
          status: 200,
          contentType: 'application/json',
          body: JSON.stringify(found),
        });
        return;
      }

      if (remainder.endsWith('/simulate') && method === 'POST') {
        const key = decodeURIComponent(remainder.slice(0, -'/simulate'.length));
        const existingEngine = kieStore.get(key);
        if (!existingEngine) {
          await route.fulfill({
            status: 404,
            contentType: 'application/problem+json',
            body: JSON.stringify({
              type: 'https://api.plataforma-decisao.local/errors/kie-engine-not-found',
              title: 'Motor DMN (KIE) não encontrado',
              status: 404,
              detail: `Motor DMN (KIE) '${key}' não encontrado.`,
              instance: pathname,
              code: 'KIE_ENGINE_NOT_FOUND',
            }),
          });
          return;
        }

        const body = request.postDataJSON() as {
          target?: 'DRAFT' | 'PUBLISHED';
          versionNumber?: number | null;
          input?: Record<string, unknown>;
          decisionNames?: string[];
        };
        const target = body?.target ?? 'DRAFT';

        let evalXml = '';
        let evalSummary: MockKieDmnDraftRecord['modelSummary'];
        let resolvedRuleVersion: number | null = null;

        if (target === 'PUBLISHED') {
          if (body.versionNumber !== null && body.versionNumber !== undefined && body.versionNumber <= 0) {
            await route.fulfill({
              status: 400,
              contentType: 'application/problem+json',
              body: JSON.stringify({
                type: 'https://api.plataforma-decisao.local/errors/validation-error',
                title: 'Requisição inválida',
                status: 400,
                detail: 'versionNumber deve ser maior que zero quando informado.',
                instance: pathname,
                code: 'INVALID_KIE_ENGINE_METADATA',
                errors: [{ field: 'versionNumber', message: 'versionNumber deve ser maior que zero.' }],
              }),
            });
            return;
          }

          const snaps = (kieSnapshotsStore.get(key) ?? [])
            .slice()
            .sort((a, b) => b.versionNumber - a.versionNumber);
          const selectedSnapshot =
            body.versionNumber != null
              ? snaps.find((s) => s.versionNumber === body.versionNumber)
              : snaps[0];

          if (!selectedSnapshot) {
            await route.fulfill({
              status: 404,
              contentType: 'application/problem+json',
              body: JSON.stringify({
                type: 'https://api.plataforma-decisao.local/errors/kie-snapshot-not-found',
                title: 'Snapshot DMN publicado não encontrado',
                status: 404,
                detail:
                  body.versionNumber != null
                    ? `A versão publicada ${body.versionNumber} não foi encontrada para o motor DMN '${key}'.`
                    : `O motor DMN '${key}' ainda não possui versão publicada.`,
                instance: pathname,
                code: 'KIE_SNAPSHOT_NOT_FOUND',
              }),
            });
            return;
          }

          evalXml = selectedSnapshot.dmnXml;
          evalSummary = selectedSnapshot.modelSummary;
          resolvedRuleVersion = selectedSnapshot.versionNumber;
        } else {
          const currentDraft = kieDraftStore.get(key);
          if (!currentDraft) {
            await route.fulfill({
              status: 404,
              contentType: 'application/problem+json',
              body: JSON.stringify({
                type: 'https://api.plataforma-decisao.local/errors/kie-draft-not-found',
                title: 'Rascunho DMN não encontrado',
                status: 404,
                detail: `Nenhum rascunho DMN encontrado para o motor '${key}'.`,
                instance: pathname,
                code: 'KIE_DRAFT_NOT_FOUND',
              }),
            });
            return;
          }
          evalXml = currentDraft.dmnXml;
          evalSummary = currentDraft.modelSummary;
        }

        const cutoffMatch = evalXml.match(/(?:&gt;=|>=)\s*(\d+)/);
        const scoreCutoff = cutoffMatch ? Number.parseInt(cutoffMatch[1], 10) : 700;
        const score = typeof body?.input?.['score'] === 'number' ? body.input['score'] : 0;
        const modelDecisions = evalSummary.decisionNames;
        const allDecisions = modelDecisions.map((name, idx) => {
          const resultValue =
            name === 'FaixaRisco' ? (score >= scoreCutoff ? 750 : 150) : score >= scoreCutoff ? 'APROVADO' : 'REPROVADO';
          return {
            decisionId: `_dec_${idx + 1}`,
            decisionName: name,
            status: 'SUCCEEDED',
            result: resultValue,
            messages: [] as string[],
          };
        });

        const requested = Array.isArray(body?.decisionNames) ? body.decisionNames.filter(Boolean) : [];
        const unknownRequested = requested.filter((name) => !modelDecisions.includes(name));
        const selectedDecisions =
          requested.length > 0
            ? allDecisions.filter((d) => requested.includes(d.decisionName))
            : allDecisions;

        const outputs: Record<string, unknown> = {};
        for (const dec of selectedDecisions) {
          outputs[dec.decisionName] = dec.result;
        }

        const messages = unknownRequested.map((name) => ({
          severity: 'ERROR',
          messageType: 'DECISION_NOT_FOUND',
          sourceId: null,
          text: `Decisão '${name}' não encontrada no modelo DMN.`,
        }));

        await route.fulfill({
          status: 200,
          contentType: 'application/json',
          body: JSON.stringify({
            engineKey: key,
            target,
            ruleVersion: resolvedRuleVersion,
            modelNamespace: evalSummary.modelNamespace,
            modelName: evalSummary.modelName,
            hasErrors: unknownRequested.length > 0,
            evaluationTimeMs: 1.42,
            outputs,
            decisions: selectedDecisions,
            messages,
          }),
        });
        return;
      }

      const key = decodeURIComponent(remainder);
      const existing = kieStore.get(key);
      if (!existing) {
        await route.fulfill({
          status: 404,
          contentType: 'application/problem+json',
          body: JSON.stringify({
            type: 'https://api.plataforma-decisao.local/errors/kie-engine-not-found',
            title: 'Motor DMN (KIE) não encontrado',
            status: 404,
            detail: `Motor DMN (KIE) '${key}' não encontrado.`,
            instance: pathname,
            code: 'KIE_ENGINE_NOT_FOUND',
          }),
        });
        return;
      }

      if (method === 'GET') {
        await route.fulfill({
          status: 200,
          contentType: 'application/json',
          body: JSON.stringify(existing),
        });
        return;
      }

      if (method === 'PUT') {
        const body = request.postDataJSON() as {
          name: string;
          description: string | null;
          modelNamespace: string;
          modelName: string;
          version: number;
        };
        if (body.version !== existing.version) {
          await route.fulfill({
            status: 409,
            contentType: 'application/problem+json',
            body: JSON.stringify({
              type: 'https://api.plataforma-decisao.local/errors/optimistic-lock-conflict',
              title: 'Conflito de concorrência otimista',
              status: 409,
              detail: 'O motor DMN foi atualizado por outro usuário.',
              instance: pathname,
              code: 'KIE_ENGINE_CONCURRENCY_CONFLICT',
            }),
          });
          return;
        }

        const updated: MockKieEngineRecord = {
          ...existing,
          name: body.name,
          description: body.description ?? null,
          modelNamespace: body.modelNamespace,
          modelName: body.modelName,
          version: existing.version + 1,
          updatedAt: new Date().toISOString(),
        };
        kieStore.set(key, updated);
        await route.fulfill({
          status: 200,
          contentType: 'application/json',
          body: JSON.stringify(updated),
        });
        return;
      }
    }

    await route.continue();
  });
}
