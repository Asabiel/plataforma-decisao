import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { ConnectivityStatus } from '../../models/topology.model';

@Component({
  selector: 'app-instance-status-badge',
  standalone: true,
  template: `
    <div class="status-badges">
      <span
        class="badge"
        [class.badge--online]="isOnline()"
        [class.badge--offline]="!isOnline()"
        [attr.aria-label]="connectivityAria()"
      >
        <span aria-hidden="true">{{ isOnline() ? '●' : '○' }}</span>
        {{ connectivityStatus() }}
      </span>

      @if (outdated()) {
        <span class="badge badge--outdated" aria-label="Versão da instância defasada">
          <span aria-hidden="true">⚠</span>
          DEFASADA
        </span>
      }
    </div>
  `,
  styles: `
    .status-badges {
      display: inline-flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 0.4rem;
    }

    .badge {
      display: inline-flex;
      align-items: center;
      gap: 0.3rem;
      padding: 0.2rem 0.625rem;
      border-radius: 999px;
      font-size: 0.75rem;
      font-weight: 700;
      border: 1px solid transparent;
      white-space: nowrap;
    }

    .badge--online {
      background: var(--color-success-bg);
      color: var(--color-success);
      border-color: var(--color-success-border);
    }

    .badge--offline {
      background: var(--color-danger-bg);
      color: var(--color-danger);
      border-color: var(--color-danger-border);
    }

    .badge--outdated {
      background: var(--color-warning-bg);
      color: var(--color-warning);
      border-color: var(--color-warning-border);
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class InstanceStatusBadgeComponent {
  readonly connectivityStatus = input.required<ConnectivityStatus>();
  readonly outdated = input<boolean>(false);

  protected readonly isOnline = computed(() => this.connectivityStatus() === 'ONLINE');

  protected readonly connectivityAria = computed(() =>
    this.isOnline() ? 'Conectividade: instância online' : 'Conectividade: instância offline'
  );
}
