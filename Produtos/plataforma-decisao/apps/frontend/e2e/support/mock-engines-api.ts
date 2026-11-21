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

export async function installEnginesApiMock(
  page: Page,
  initialEngines: readonly MockEngineRecord[] = []
): Promise<void> {
  if (process.env['E2E_LIVE_BACKEND'] === 'true') {
    return;
  }

  const store = new Map<string, MockEngineRecord>(
    initialEngines.map((engine) => [engine.engineKey, engine])
  );
  const draftStore = new Map<string, MockRuleDraftRecord>();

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
      if (target === 'PUBLISHED') {
        await route.fulfill({
          status: 404,
          contentType: 'application/problem+json',
          body: JSON.stringify({
            type: 'https://api.plataforma-decisao.local/errors/snapshot-not-found',
            title: 'Snapshot publicado não encontrado',
            status: 404,
            detail: `O motor '${key}' ainda não possui versão publicada.`,
            instance: pathname,
            code: 'SNAPSHOT_NOT_FOUND',
          }),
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

      for (let i = 0; i < existingDraft.rules.length; i += 1) {
        const rule = existingDraft.rules[i];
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
        if (existingDraft.hitPolicy === 'FIRST' && winner) {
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
            (existingDraft.hitPolicy === 'PRIORITY' && rule.priority > winner.priority))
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
          target: 'DRAFT',
          ruleVersion: null,
          matched: applied !== null,
          fallbackApplied,
          appliedRuleId: applied?.id ?? null,
          appliedRuleDescription: applied?.description ?? null,
          output: applied?.outputs ?? existingDraft.defaultOutput,
          evaluatedRules,
          evaluationTimeMs: 0.42,
        }),
      });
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
}
