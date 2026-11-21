import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  effect,
  inject,
  input,
  output,
} from '@angular/core';
import { AutoRefreshIntervalMs } from '../../models/topology.model';

@Component({
  selector: 'app-auto-refresh-controls',
  standalone: true,
  template: `
    <div class="refresh-controls" role="group" aria-label="Controles de atualização da topologia">
      <label class="refresh-controls__field">
        <span>Auto-refresh</span>
        <select
          aria-label="Intervalo de atualização automática"
          [value]="intervalMs()"
          (change)="onIntervalSelect($event)"
        >
          <option [value]="5000">A cada 5s</option>
          <option [value]="10000">A cada 10s</option>
          <option [value]="0">Pausado</option>
        </select>
      </label>

      <button
        type="button"
        class="btn btn--secondary"
        [disabled]="loading()"
        (click)="refreshNow.emit()"
      >
        {{ loading() ? 'Atualizando...' : 'Atualizar agora' }}
      </button>
    </div>
  `,
  styles: `
    .refresh-controls {
      display: flex;
      flex-wrap: wrap;
      align-items: flex-end;
      gap: 0.75rem;
    }

    .refresh-controls__field {
      display: flex;
      flex-direction: column;
      gap: 0.25rem;
      font-size: 0.8125rem;
      font-weight: 600;
      color: var(--color-text-muted);

      select {
        min-height: 2.375rem;
        padding: 0.4rem 0.65rem;
        border: 1px solid var(--color-border);
        border-radius: var(--radius-sm);
        background: var(--color-surface);
        color: var(--color-text);
        font: inherit;
      }
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AutoRefreshControlsComponent {
  private readonly destroyRef = inject(DestroyRef);

  readonly intervalMs = input<AutoRefreshIntervalMs>(10000);
  readonly loading = input<boolean>(false);

  readonly intervalChange = output<AutoRefreshIntervalMs>();
  readonly refreshNow = output<void>();

  private activeTimer: ReturnType<typeof setInterval> | null = null;

  constructor() {
    this.destroyRef.onDestroy(() => {
      this.clearActiveTimer();
    });

    effect(() => {
      const currentInterval = this.intervalMs();
      this.clearActiveTimer();
      if (currentInterval > 0) {
        this.activeTimer = setInterval(() => {
          this.refreshNow.emit();
        }, currentInterval);
      }
    });
  }

  protected onIntervalSelect(event: Event): void {
    const raw = Number((event.target as HTMLSelectElement).value);
    const parsed: AutoRefreshIntervalMs = raw === 5000 || raw === 10000 ? raw : 0;
    this.intervalChange.emit(parsed);
  }

  private clearActiveTimer(): void {
    if (this.activeTimer !== null) {
      clearInterval(this.activeTimer);
      this.activeTimer = null;
    }
  }
}
