import { ChangeDetectionStrategy, Component, inject, input, output } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ProblemDetailAlertComponent } from '../../shared/ui/problem-detail-alert/problem-detail-alert.component';
import { AiDraftSuggestion } from './ai-assistant-api.service';
import { AiAssistantStore } from './ai-assistant.store';

@Component({
  selector: 'app-ai-draft-drawer',
  standalone: true,
  imports: [FormsModule, ProblemDetailAlertComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="card" style="padding:1rem; margin-top:1rem;" data-testid="ai-draft-drawer">
      <h3>Assistente de Autoria por IA (somente DRAFT)</h3>
      <p>PII é automaticamente redigida antes do envio. Nunca publica diretamente (RN-030).</p>
      @if (store.error(); as err) {
        <app-problem-detail-alert [problem]="err" />
      }
      <textarea [(ngModel)]="prompt" rows="3" style="width:100%;" placeholder="Descreva a regra em linguagem natural..."></textarea>
      <button type="button" class="btn btn--primary" (click)="onGenerate()" [disabled]="store.loading() || !prompt.trim()">
        Gerar Rascunho com IA
      </button>
      @if (store.suggestion(); as s) {
        <div style="margin-top:0.75rem;" data-testid="ai-suggestion-result">
          <p><strong>Validação:</strong> {{ s.validationPassed ? 'Aprovada' : 'Com pendências' }} | PII redigida: {{ s.redactedPiiCount }}</p>
          @if (s.validationIssues.length > 0) {
            <ul>
              @for (issue of s.validationIssues; track issue) {
                <li>{{ issue }}</li>
              }
            </ul>
          }
          <button type="button" class="btn btn--secondary" (click)="applyDraft.emit(s)" [disabled]="!s.validationPassed">
            Aplicar no Rascunho
          </button>
        </div>
      }
    </section>
  `,
})
export class AiDraftDrawerComponent {
  readonly engineType = input.required<'NATIVE' | 'APACHE_KIE_DMN'>();
  readonly engineKey = input.required<string>();
  readonly applyDraft = output<AiDraftSuggestion>();

  protected readonly store = inject(AiAssistantStore);
  protected prompt = '';

  protected async onGenerate(): Promise<void> {
    await this.store.generateDraft(this.engineType(), this.engineKey(), this.prompt.trim());
  }
}
