import { describe, expect, it, vi } from 'vitest';
import { TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { of, throwError } from 'rxjs';
import { ExperimentsApiService } from './experiments-api.service';
import { ExperimentsStore } from './experiments.store';
import { divergenceRate, ExperimentDto } from '../models/experiment.model';

const sampleExp: ExperimentDto = {
  id: 'exp-1',
  engineType: 'NATIVE',
  engineKey: 'credito',
  mode: 'SPLIT',
  status: 'ACTIVE',
  championVersion: 1,
  challengerVersion: 2,
  challengerPercentage: 20,
  routingKeyField: 'clienteId',
  policyVersion: 1,
  dispatchStatus: 'SENT',
  createdBy: 'alice',
  approvedBy: null,
  promotedVersionNumber: null,
  createdAt: '2026-12-25T12:00:00Z',
  endedAt: null,
  version: 3,
  totalComparisons: 200,
  divergentCount: 15,
};

function makeApiMock() {
  return {
    getActive: vi.fn().mockReturnValue(of(sampleExp)),
    list: vi.fn().mockReturnValue(of({ items: [sampleExp], page: 0, size: 20, totalElements: 1, totalPages: 1 })),
    divergences: vi.fn().mockReturnValue(
      of({
        items: [
          {
            id: 'cmp-1',
            experimentId: 'exp-1',
            decisionId: 'dec-1',
            championVersion: 1,
            challengerVersion: 2,
            divergent: true,
            championSummary: { decisao: 'APROVADO' },
            challengerSummary: { decisao: 'NEGADO' },
            diffFields: ['decisao'],
            championTimeMs: 1,
            challengerTimeMs: 1.2,
            occurredAt: '2026-12-25T12:00:00Z',
          },
        ],
        page: 0,
        size: 20,
        totalElements: 1,
        totalPages: 1,
      })
    ),
    create: vi.fn().mockReturnValue(of({ status: 'ACTIVE' })),
    updatePercentage: vi.fn().mockReturnValue(of(sampleExp)),
    promote: vi.fn().mockReturnValue(of({ status: 'PROMOTED' })),
    stop: vi.fn().mockReturnValue(of({ ...sampleExp, status: 'STOPPED' })),
  };
}

function setup(api = makeApiMock()) {
  TestBed.configureTestingModule({ providers: [{ provide: ExperimentsApiService, useValue: api }] });
  return { api, store: TestBed.inject(ExperimentsStore) };
}

function httpError(status: number, code: string, detail: string): HttpErrorResponse {
  return new HttpErrorResponse({
    status,
    statusText: 'Error',
    error: { title: code, status, detail, code },
  });
}

describe('ExperimentsStore & model', () => {
  it('calcula taxa de divergência corretamente e trata bordas', () => {
    expect(divergenceRate(sampleExp)).toBe(7.5);
    expect(divergenceRate({ ...sampleExp, totalComparisons: 3, divergentCount: 1 })).toBe(33.3);
    expect(divergenceRate({ ...sampleExp, totalComparisons: 0, divergentCount: 0 })).toBe(0);
    expect(divergenceRate({ ...sampleExp, totalComparisons: -5, divergentCount: 2 })).toBe(0);
    expect(divergenceRate({ ...sampleExp, totalComparisons: Number.NaN, divergentCount: 2 })).toBe(0);
  });

  it('carrega experimento ativo, histórico e divergências com sucesso', async () => {
    const { api, store } = setup();

    await store.load('NATIVE', 'credito');

    expect(api.getActive).toHaveBeenCalledWith('NATIVE', 'credito');
    expect(api.list).toHaveBeenCalledWith('NATIVE', 'credito', 0, 20);
    expect(api.divergences).toHaveBeenCalledWith('NATIVE', 'credito', 'exp-1', true, 0, 20);
    expect(store.loading()).toBe(false);
    expect(store.error()).toBeNull();
    expect(store.hasActive()).toBe(true);
    expect(store.active()?.id).toBe('exp-1');
    expect(store.history()).toHaveLength(1);
    expect(store.divergences()).toHaveLength(1);
  });

  it('limpa divergências quando não há experimento ativo e trata items nulos', async () => {
    const api = makeApiMock();
    api.getActive.mockReturnValue(of(null));
    api.list.mockReturnValue(of({ items: null, page: 0, size: 20, totalElements: 0, totalPages: 0 }));
    const { store } = setup(api);

    // primeiro carrega com ativo para garantir que divergências são limpas
    api.getActive.mockReturnValueOnce(of(sampleExp));
    api.list.mockReturnValueOnce(of({ items: [sampleExp], page: 0, size: 20, totalElements: 1, totalPages: 1 }));
    await store.load('NATIVE', 'credito');
    expect(store.divergences()).toHaveLength(1);

    api.divergences.mockClear();
    await store.load('NATIVE', 'credito');
    expect(store.active()).toBeNull();
    expect(store.hasActive()).toBe(false);
    expect(store.history()).toEqual([]);
    expect(store.divergences()).toEqual([]);
    expect(api.divergences).not.toHaveBeenCalled();
  });

  it('trata div.items nulo e erro HTTP em load()', async () => {
    const api = makeApiMock();
    api.divergences.mockReturnValueOnce(of({ items: null, page: 0, size: 20, totalElements: 0, totalPages: 0 }));
    const { store } = setup(api);

    await store.load('NATIVE', 'credito');
    expect(store.divergences()).toEqual([]);

    api.getActive.mockReturnValueOnce(throwError(() => httpError(500, 'INTERNAL_ERROR', 'Falha ao carregar')));
    await store.load('NATIVE', 'credito');
    expect(store.loading()).toBe(false);
    expect(store.error()?.code).toBe('INTERNAL_ERROR');
  });

  it('cria experimento nos fluxos direto, 4-olhos e erro HTTP', async () => {
    const api = makeApiMock();
    api.create
      .mockReturnValueOnce(of({ status: 'PENDING_APPROVAL' }))
      .mockReturnValueOnce(of({ status: 'ACTIVE' }))
      .mockReturnValueOnce(throwError(() => httpError(409, 'EXPERIMENT_ALREADY_ACTIVE', 'Já existe')));
    const { store } = setup(api);
    const payload = { mode: 'SHADOW' as const, championVersion: 1, challengerVersion: 2, challengerPercentage: 0 };

    const okPending = await store.create('NATIVE', 'credito', payload);
    expect(okPending).toBe(true);
    expect(api.create).toHaveBeenCalledWith('NATIVE', 'credito', payload);
    expect(store.feedback()).toBe('Solicitação enviada para aprovação 4-olhos.');
    expect(store.error()).toBeNull();
    expect(api.getActive).toHaveBeenCalledTimes(1);

    const okActive = await store.create('NATIVE', 'credito', payload);
    expect(okActive).toBe(true);
    expect(store.feedback()).toBe('Experimento ativado com sucesso.');
    expect(api.getActive).toHaveBeenCalledTimes(2);

    const failed = await store.create('NATIVE', 'credito', payload);
    expect(failed).toBe(false);
    expect(store.feedback()).toBeNull();
    expect(store.error()?.code).toBe('EXPERIMENT_ALREADY_ACTIVE');
  });

  it('ajusta percentual com sucesso e trata erro HTTP', async () => {
    const api = makeApiMock();
    api.updatePercentage
      .mockReturnValueOnce(of({ ...sampleExp, challengerPercentage: 35 }))
      .mockReturnValueOnce(throwError(() => httpError(422, 'INVALID_PERCENTAGE', 'Percentual inválido')));
    const { store } = setup(api);

    await store.adjustPercentage('NATIVE', 'credito', sampleExp, 35);
    expect(api.updatePercentage).toHaveBeenCalledWith('NATIVE', 'credito', 'exp-1', 35, 3);
    expect(store.feedback()).toBe('Percentual ajustado para 35% Challenger.');
    expect(store.error()).toBeNull();
    expect(api.getActive).toHaveBeenCalledTimes(1);

    await store.adjustPercentage('NATIVE', 'credito', sampleExp, 150);
    expect(store.error()?.code).toBe('INVALID_PERCENTAGE');
  });

  it('promove challenger nos fluxos direto, 4-olhos e erro HTTP', async () => {
    const api = makeApiMock();
    api.promote
      .mockReturnValueOnce(of({ status: 'PENDING_APPROVAL' }))
      .mockReturnValueOnce(of({ status: 'PROMOTED' }))
      .mockReturnValueOnce(throwError(() => httpError(409, 'INVALID_STATE', 'Não ativo')));
    const { store } = setup(api);

    await store.promote('NATIVE', 'credito', sampleExp, 'Validado');
    expect(api.promote).toHaveBeenCalledWith('NATIVE', 'credito', 'exp-1', 'Validado');
    expect(store.feedback()).toBe('Promoção enviada para aprovação 4-olhos.');
    expect(store.error()).toBeNull();
    expect(api.getActive).toHaveBeenCalledTimes(1);

    await store.promote('NATIVE', 'credito', sampleExp, 'Aprovado');
    expect(store.feedback()).toBe('Challenger promovida para 100%.');
    expect(api.getActive).toHaveBeenCalledTimes(2);

    await store.promote('NATIVE', 'credito', sampleExp, 'Falha');
    expect(store.error()?.code).toBe('INVALID_STATE');
  });

  it('encerra experimento com sucesso e trata erro HTTP', async () => {
    const api = makeApiMock();
    api.stop
      .mockReturnValueOnce(of({ ...sampleExp, status: 'STOPPED' }))
      .mockReturnValueOnce(throwError(() => httpError(404, 'EXPERIMENT_NOT_FOUND', 'Não encontrado')));
    const { store } = setup(api);

    await store.stop('NATIVE', 'credito', sampleExp, 'Rollback manual');
    expect(api.stop).toHaveBeenCalledWith('NATIVE', 'credito', 'exp-1', 'Rollback manual');
    expect(store.feedback()).toBe('Experimento encerrado (100% Champion).');
    expect(store.error()).toBeNull();
    expect(api.getActive).toHaveBeenCalledTimes(1);

    await store.stop('NATIVE', 'credito', sampleExp, 'Erro');
    expect(store.error()?.code).toBe('EXPERIMENT_NOT_FOUND');
  });
});
