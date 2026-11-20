import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';

@Component({
  selector: 'app-engine-status-badge',
  standalone: true,
  template: `
    <span
      class="badge"
      [class.badge--published]="isPublished()"
      [class.badge--draft]="!isPublished()"
      [attr.aria-label]="ariaLabel()"
    >
      {{ label() }}
    </span>
  `,
  styles: `
    .badge {
      display: inline-flex;
      align-items: center;
      padding: 0.2rem 0.625rem;
      border-radius: 999px;
      font-size: 0.75rem;
      font-weight: 600;
      border: 1px solid transparent;
      white-space: nowrap;
    }

    .badge--published {
      background: var(--color-success-bg);
      color: var(--color-success);
      border-color: var(--color-success-border);
    }

    .badge--draft {
      background: var(--color-warning-bg);
      color: var(--color-warning);
      border-color: var(--color-warning-border);
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class EngineStatusBadgeComponent {
  readonly latestPublishedVersion = input<number | null>(null);

  protected readonly isPublished = computed(() => this.latestPublishedVersion() !== null);

  protected readonly label = computed(() => {
    const version = this.latestPublishedVersion();
    return version === null ? 'Sem versão publicada' : `v${version}`;
  });

  protected readonly ariaLabel = computed(() => {
    const version = this.latestPublishedVersion();
    return version === null ? 'Status: Sem versão publicada' : `Status: Versão publicada ${version}`;
  });
}
