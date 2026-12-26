import { ChangeDetectionStrategy, Component, effect, inject, input, signal, untracked } from '@angular/core';
import { RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { ProblemDetail, normalizeHttpError } from '../../core/models/problem-detail.model';
import { ProblemDetailAlertComponent } from '../../shared/ui/problem-detail-alert/problem-detail-alert.component';
import { MlModelBinding, MlModelsApiService } from './ml-models-api.service';

@Component({
  selector: 'app-engine-ml-bindings',
  standalone: true,
  imports: [RouterLink, ProblemDetailAlertComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="card" style="margin-top: 1.25rem;" data-testid="engine-ml-bindings">
      <div class="page-header" style="margin-bottom: 0.75rem;">
        <div>
          <h2>Modelos Preditivos (ML) Vinculados</h2>
          <p>
            {{ engineType() === 'APACHE_KIE_DMN' ? 'Suporta ONNX e PMML (RN-029).' : 'Suporta modelos ONNX (RN-029).' }}
          </p>
        </div>
        <div class="row-actions">
          <a class="btn btn--secondary" routerLink="/ml-models">Gerenciar Modelos ML</a>
        </div>
      </div>

      <app-problem-detail-alert [problem]="error()" />

      @if (loading()) {
        <p>Carregando vínculos ML...</p>
      } @else if (bindings().length === 0) {
        <p>Nenhum modelo ML vinculado a este motor.</p>
      } @else {
        <table class="data-table">
          <thead>
            <tr>
              <th>Modelo</th>
              <th>Versão</th>
              <th>Formato</th>
              <th>Ativo</th>
              <th>Política</th>
              <th>Ações</th>
            </tr>
          </thead>
          <tbody>
            @for (b of bindings(); track b.bindingId) {
              <tr>
                <td class="mono">{{ b.modelKey }}</td>
                <td class="mono">v{{ b.modelVersion }}</td>
                <td>{{ b.format }}</td>
                <td>{{ b.enabled ? 'Sim' : 'Não' }}</td>
                <td>{{ b.failClosed ? 'FAIL_CLOSED' : 'FAIL_OPEN' }}</td>
                <td>
                  <button type="button" class="btn btn--secondary btn--sm" (click)="removeBinding(b.bindingId)">
                    Desvincular
                  </button>
                </td>
              </tr>
            }
          </tbody>
        </table>
      }
    </section>
  `,
})
export class EngineMlBindingsComponent {
  readonly engineType = input.required<'NATIVE' | 'APACHE_KIE_DMN'>();
  readonly engineKey = input.required<string>();

  private readonly api = inject(MlModelsApiService);

  protected readonly bindings = signal<MlModelBinding[]>([]);
  protected readonly loading = signal(false);
  protected readonly error = signal<ProblemDetail | null>(null);

  constructor() {
    effect(() => {
      const type = this.engineType();
      const key = this.engineKey();
      if (key) {
        untracked(() => {
          void this.load(type, key);
        });
      }
    });
  }

  private async load(type: 'NATIVE' | 'APACHE_KIE_DMN', key: string): Promise<void> {
    this.loading.set(true);
    this.error.set(null);
    try {
      this.bindings.set(await firstValueFrom(this.api.getBindings(type, key)));
    } catch (err) {
      this.error.set(normalizeHttpError(err));
    } finally {
      this.loading.set(false);
    }
  }

  protected async removeBinding(bindingId: string): Promise<void> {
    const next = this.bindings().filter((b) => b.bindingId !== bindingId);
    this.error.set(null);
    try {
      this.bindings.set(await firstValueFrom(this.api.saveBindings(this.engineType(), this.engineKey(), next)));
    } catch (err) {
      this.error.set(normalizeHttpError(err));
    }
  }
}
