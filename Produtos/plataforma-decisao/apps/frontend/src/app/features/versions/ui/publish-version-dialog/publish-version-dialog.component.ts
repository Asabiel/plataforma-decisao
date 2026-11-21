import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  computed,
  effect,
  input,
  output,
  signal,
  viewChild,
} from '@angular/core';
import { ProblemDetail } from '../../../../core/models/problem-detail.model';
import { ProblemDetailAlertComponent } from '../../../../shared/ui/problem-detail-alert/problem-detail-alert.component';
import { DraftRuleCounts, RELEASE_NOTES_MAX_LENGTH } from '../../models/version.model';

@Component({
  selector: 'app-publish-version-dialog',
  standalone: true,
  imports: [ProblemDetailAlertComponent],
  template: `
    @if (open()) {
      <div class="dialog-backdrop" (click)="onBackdropClick($event)">
        <section
          #dialogContainer
          class="dialog-panel"
          role="dialog"
          aria-modal="true"
          aria-labelledby="publish-dialog-title"
          tabindex="-1"
          (keydown)="onKeydown($event)"
        >
          <header class="dialog-panel__header">
            <div>
              <h2 id="publish-dialog-title">Publicar versão imutável — {{ engineKey() }}</h2>
              <p class="dialog-panel__subtitle">
                Esta ação gera um snapshot somente leitura e distribui o evento para os runtimes via Kafka.
              </p>
            </div>
            <button
              type="button"
              class="btn btn--ghost btn--sm"
              aria-label="Fechar janela de publicação"
              [disabled]="publishing()"
              (click)="onCancel()"
            >
              Fechar
            </button>
          </header>

          <div class="dialog-panel__summary" role="status" aria-live="polite">
            <div>
              <span class="summary-chip">Total no rascunho: {{ draftCounts().total }} regra(s)</span>
              <span class="summary-chip summary-chip--active">Ativas: {{ draftCounts().active }}</span>
              <span class="summary-chip summary-chip--muted">Desabilitadas: {{ draftCounts().disabled }}</span>
            </div>
            @if (draftCounts().active === 0) {
              <p class="summary-warning">
                Atenção: o rascunho atual não possui regras ativas. A publicação exige ao menos 1 regra ativa (RN-006).
              </p>
            }
          </div>

          <app-problem-detail-alert [problem]="problem()" />

          <div class="form-field">
            <label class="form-label" for="publish-release-notes">Notas da versão (opcional)</label>
            <textarea
              #notesInput
              id="publish-release-notes"
              class="form-textarea"
              rows="3"
              [value]="releaseNotes()"
              [disabled]="publishing()"
              [attr.aria-invalid]="notesTooLong()"
              placeholder="Ex.: Ajuste do corte de score para 750 no segmento PF."
              (input)="onNotesInput($any($event.target).value)"
            ></textarea>
            <span class="form-hint" [class.form-error]="notesTooLong()">
              {{ notesLength() }} / {{ maxNotesLength }} caracteres
            </span>
          </div>

          <footer class="dialog-panel__footer">
            <button
              type="button"
              class="btn btn--secondary"
              [disabled]="publishing()"
              (click)="onCancel()"
            >
              Cancelar
            </button>
            <button
              type="button"
              class="btn btn--primary"
              [disabled]="publishing() || notesTooLong()"
              (click)="onConfirm()"
            >
              {{ publishing() ? 'Publicando...' : 'Confirmar publicação' }}
            </button>
          </footer>
        </section>
      </div>
    }
  `,
  styles: `
    .dialog-backdrop {
      position: fixed;
      inset: 0;
      z-index: 60;
      display: flex;
      align-items: center;
      justify-content: center;
      padding: 1rem;
      background: rgba(15, 23, 42, 0.56);
    }

    .dialog-panel {
      width: min(100%, 36rem);
      padding: 1.5rem;
      border-radius: var(--radius-lg);
      background: var(--color-surface);
      border: 1px solid var(--color-border);
      box-shadow: 0 20px 45px rgba(15, 23, 42, 0.25);
      display: grid;
      gap: 1rem;

      &:focus {
        outline: none;
      }
    }

    .dialog-panel__header {
      display: flex;
      justify-content: space-between;
      align-items: flex-start;
      gap: 1rem;

      h2 {
        margin: 0;
        font-size: 1.125rem;
      }
    }

    .dialog-panel__subtitle {
      margin: 0.25rem 0 0;
      font-size: 0.875rem;
      color: var(--color-text-muted);
    }

    .dialog-panel__summary {
      padding: 0.75rem 1rem;
      border-radius: var(--radius-md);
      background: var(--color-surface-alt);
      border: 1px solid var(--color-border);
      display: grid;
      gap: 0.5rem;

      div {
        display: flex;
        flex-wrap: wrap;
        gap: 0.5rem;
      }
    }

    .summary-chip {
      display: inline-flex;
      padding: 0.15rem 0.55rem;
      border-radius: 999px;
      font-size: 0.8125rem;
      font-weight: 600;
      background: #e2e8f0;
      color: #1e293b;

      &--active {
        background: #dcfce7;
        color: #166534;
      }

      &--muted {
        background: #f1f5f9;
        color: #475569;
      }
    }

    .summary-warning {
      margin: 0;
      font-size: 0.8125rem;
      color: #92400e;
      font-weight: 500;
    }

    .dialog-panel__footer {
      display: flex;
      justify-content: flex-end;
      gap: 0.75rem;
      padding-top: 0.25rem;
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PublishVersionDialogComponent {
  readonly open = input.required<boolean>();
  readonly engineKey = input.required<string>();
  readonly draftCounts = input.required<DraftRuleCounts>();
  readonly publishing = input(false);
  readonly problem = input<ProblemDetail | null>(null);

  readonly confirmed = output<string | null>();
  readonly cancelled = output<void>();

  readonly dialogContainer = viewChild<ElementRef<HTMLElement>>('dialogContainer');
  readonly notesInput = viewChild<ElementRef<HTMLTextAreaElement>>('notesInput');

  protected readonly maxNotesLength = RELEASE_NOTES_MAX_LENGTH;
  protected readonly releaseNotes = signal('');
  protected readonly notesLength = computed(() => this.releaseNotes().trim().length);
  protected readonly notesTooLong = computed(() => this.notesLength() > RELEASE_NOTES_MAX_LENGTH);

  constructor() {
    effect(() => {
      if (this.open()) {
        this.releaseNotes.set('');
        queueMicrotask(() => {
          this.notesInput()?.nativeElement.focus();
        });
      }
    });
  }

  protected onNotesInput(value: string): void {
    this.releaseNotes.set(value);
  }

  protected onConfirm(): void {
    if (this.publishing() || this.notesTooLong()) {
      return;
    }
    const trimmed = this.releaseNotes().trim();
    this.confirmed.emit(trimmed.length > 0 ? trimmed : null);
  }

  protected onCancel(): void {
    if (this.publishing()) {
      return;
    }
    this.cancelled.emit();
  }

  protected onBackdropClick(event: MouseEvent): void {
    if (event.target === event.currentTarget) {
      this.onCancel();
    }
  }

  protected onKeydown(event: KeyboardEvent): void {
    if (event.key === 'Escape') {
      event.preventDefault();
      this.onCancel();
      return;
    }
    if (event.key !== 'Tab') {
      return;
    }
    const container = this.dialogContainer()?.nativeElement;
    if (!container) {
      return;
    }
    const focusables = Array.from(
      container.querySelectorAll<HTMLElement>(
        'button:not(:disabled), textarea:not(:disabled), input:not(:disabled), [href]'
      )
    );
    if (focusables.length === 0) {
      return;
    }
    const first = focusables[0];
    const last = focusables[focusables.length - 1];
    if (event.shiftKey && document.activeElement === first) {
      event.preventDefault();
      last.focus();
    } else if (!event.shiftKey && document.activeElement === last) {
      event.preventDefault();
      first.focus();
    }
  }
}
