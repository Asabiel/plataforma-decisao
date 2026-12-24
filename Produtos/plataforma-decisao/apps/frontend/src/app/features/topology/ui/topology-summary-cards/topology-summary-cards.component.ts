import { DecimalPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { TopologyResponse } from '../../models/topology.model';

@Component({
  selector: 'app-topology-summary-cards',
  standalone: true,
  imports: [DecimalPipe],
  template: `
    <div class="summary-grid" role="region" aria-label="Resumo da topologia em tempo real">
      <article class="card summary-card">
        <span class="summary-card__label">Motores na Topologia</span>
        <strong class="summary-card__value">{{ topology()?.totalEngines ?? 0 }}</strong>
      </article>

      <article class="card summary-card summary-card--online">
        <span class="summary-card__label">Instâncias ONLINE</span>
        <strong class="summary-card__value">{{ topology()?.totalOnlineInstances ?? 0 }}</strong>
      </article>

      <article class="card summary-card summary-card--offline">
        <span class="summary-card__label">Instâncias OFFLINE</span>
        <strong class="summary-card__value">{{ topology()?.totalOfflineInstances ?? 0 }}</strong>
      </article>

      <article class="card summary-card summary-card--outdated">
        <span class="summary-card__label">Instâncias DEFASADAS</span>
        <strong class="summary-card__value">{{ topology()?.totalOutOfSyncInstances ?? 0 }}</strong>
      </article>

      <article class="card summary-card summary-card--executions">
        <span class="summary-card__label">Execuções (últ. 1 min)</span>
        <strong class="summary-card__value">
          {{ topology()?.totalExecutionsLastMinute ?? 0 | number: '1.0-0' }}
        </strong>
      </article>
    </div>
  `,
  styles: `
    .summary-grid {
      display: grid;
      grid-template-columns: repeat(auto-fit, minmax(180px, 1fr));
      gap: 1rem;
      margin-bottom: 1.25rem;
    }

    .summary-card {
      display: flex;
      flex-direction: column;
      gap: 0.35rem;
      padding: 1rem 1.25rem;
    }

    .summary-card__label {
      font-size: 0.8125rem;
      color: var(--color-text-muted);
      font-weight: 600;
    }

    .summary-card__value {
      font-size: 1.75rem;
      line-height: 1.1;
    }

    .summary-card--online .summary-card__value {
      color: var(--color-success);
    }

    .summary-card--offline .summary-card__value {
      color: var(--color-danger);
    }

    .summary-card--outdated .summary-card__value {
      color: var(--color-warning);
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class TopologySummaryCardsComponent {
  readonly topology = input<TopologyResponse | null>(null);
}
