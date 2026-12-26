import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { EngineDetailPageComponent } from './engine-detail.page';

describe('EngineDetailPageComponent', () => {
  let controller: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [EngineDetailPageComponent],
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
      ],
    }).compileComponents();

    controller = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    controller.verify();
  });

  it('CT-03: deve exibir detalhes do motor e contratos de entrada/saída', async () => {
    const fixture = TestBed.createComponent(EngineDetailPageComponent);
    fixture.componentRef.setInput('engineKey', 'elegibilidade-credito');
    fixture.detectChanges();

    controller.expectOne('/api/v1/engines/elegibilidade-credito').flush({
      id: 'id-1',
      engineKey: 'elegibilidade-credito',
      name: 'Elegibilidade de Crédito',
      description: 'Crédito PF',
      inputFields: [{ name: 'idade', type: 'NUMBER', required: true, description: 'Idade' }],
      outputFields: [{ name: 'aprovado', type: 'BOOLEAN', description: 'Status' }],
      latestPublishedVersion: null,
      version: 0,
      createdAt: '2026-11-20T17:15:00Z',
      updatedAt: '2026-11-20T17:15:00Z',
    });
    await Promise.resolve();
    await Promise.resolve();
    fixture.detectChanges();

    controller.expectOne('/api/v1/engines/elegibilidade-credito/ml-bindings').flush([]);
    controller.expectOne('/api/v1/engines/elegibilidade-credito/instances').flush({
      engineKey: 'elegibilidade-credito',
      engineName: 'Elegibilidade de Crédito',
      registered: true,
      latestPublishedVersion: null,
      onlineCount: 1,
      offlineCount: 0,
      outOfSyncCount: 0,
      totalExecutionsLastMinute: 19,
      instances: [
        {
          instanceId: 'credito-01',
          engineKey: 'elegibilidade-credito',
          activeVersion: null,
          connectivityStatus: 'ONLINE',
          syncStatus: 'NO_PUBLISHED_VERSION',
          outdated: false,
          hostAddress: '172.18.0.10',
          nodeName: 'k8s-node-a',
          executionsLastMinute: 19,
          startedAt: '2026-11-20T17:15:00Z',
          lastHeartbeatAt: '2026-11-20T17:16:00Z',
        },
      ],
    });
    await Promise.resolve();
    await Promise.resolve();
    await fixture.whenStable();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('Elegibilidade de Crédito');
    expect(el.textContent).toContain('idade');
    expect(el.textContent).toContain('aprovado');
    expect(el.textContent).toContain('Instâncias em execução');
    expect(el.textContent).toContain('credito-01');
    expect(el.textContent).toContain('Últ. 1 min:');
    expect(el.textContent).toContain('19');
    expect(el.textContent).toContain('k8s-node-a');
    expect(el.querySelector('a[href="/engines/elegibilidade-credito/edit"]')).not.toBeNull();
  });

  it('CT-09: deve exibir ProblemDetail acessível quando motor não existir (404)', async () => {
    const fixture = TestBed.createComponent(EngineDetailPageComponent);
    fixture.componentRef.setInput('engineKey', 'motor-inexistente');
    fixture.detectChanges();

    controller.expectOne('/api/v1/engines/motor-inexistente').flush(
      {
        title: 'Motor de decisão não encontrado',
        status: 404,
        detail: "Motor de decisão 'motor-inexistente' não encontrado.",
        code: 'ENGINE_NOT_FOUND',
      },
      { status: 404, statusText: 'Not Found' }
    );
    await Promise.resolve();
    await Promise.resolve();
    await fixture.whenStable();

    const el = fixture.nativeElement as HTMLElement;
    const alert = el.querySelector('[role="alert"]');
    expect(alert?.textContent).toContain('ENGINE_NOT_FOUND');
    expect(alert?.textContent).toContain('motor-inexistente');
  });
});
