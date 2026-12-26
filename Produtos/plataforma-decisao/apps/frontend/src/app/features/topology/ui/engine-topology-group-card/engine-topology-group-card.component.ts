import { DatePipe, DecimalPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { EngineTopologyResponse } from '../../models/topology.model';
import { InstanceStatusBadgeComponent } from '../instance-status-badge/instance-status-badge.component';

@Component({
  selector: 'app-engine-topology-group-card',
  standalone: true,
  imports: [DatePipe, DecimalPipe, RouterLink, InstanceStatusBadgeComponent],
  template: `
    <article [class.card]="!instancesOnly()" [class.group-card]="!instancesOnly()">
      @if (!instancesOnly()) {
      <header class="group-card__header">
        <div>
          <div class="group-card__title">
            <h2>{{ group().engineName }}</h2>
            <span
              class="type-pill"
              [class.type-pill--kie]="isKie()"
              [attr.aria-label]="isKie() ? 'Motor Apache KIE DMN' : 'Motor Nativo'"
            >
              {{ isKie() ? 'KIE DMN' : 'Nativo' }}
            </span>
            @if (!group().registered) {
              <span class="orphan-pill" aria-label="Motor não cadastrado no Portal">Não cadastrado</span>
            }
            @if (experimentBadge(); as expLabel) {
              <span class="exp-pill" data-testid="topology-experiment-badge">{{ expLabel }}</span>
            }
          </div>
          <p class="mono group-card__key">{{ group().engineKey }}</p>
        </div>

        <div class="group-card__meta">
          <span class="meta-chip">
            Publicada:
            <strong>{{ group().latestPublishedVersion !== null ? 'v' + group().latestPublishedVersion : 'Nenhuma' }}</strong>
          </span>
          <span class="meta-chip">Online: <strong>{{ group().onlineCount }}</strong></span>
          <span class="meta-chip">Offline: <strong>{{ group().offlineCount }}</strong></span>
          <span class="meta-chip">
            Últ. 1 min: <strong>{{ group().totalExecutionsLastMinute | number: '1.0-0' }}</strong>
          </span>
          @if (group().outOfSyncCount > 0) {
            <span class="meta-chip meta-chip--warn">Defasadas: <strong>{{ group().outOfSyncCount }}</strong></span>
          }
          @if (group().registered) {
            <a class="btn btn--secondary" [routerLink]="detailRoute()">Detalhes</a>
          }
        </div>
      </header>
      }

      @if (group().instances.length === 0) {
        <p class="group-card__empty">Nenhuma instância em execução detectada para este motor.</p>
      } @else {
        <div class="data-table-wrap">
          <table class="data-table">
            <thead>
              <tr>
                <th scope="col">Instância</th>
                <th scope="col">Status</th>
                <th scope="col">Versão Ativa</th>
                <th scope="col">Execuções (1 min)</th>
                <th scope="col">Host / IP</th>
                <th scope="col">Último Heartbeat</th>
                <th scope="col">Iniciada em</th>
              </tr>
            </thead>
            <tbody>
              @for (inst of group().instances; track inst.engineType + ':' + inst.instanceId) {
                <tr>
                  <td class="mono">{{ inst.instanceId }}</td>
                  <td>
                    <app-instance-status-badge
                      [connectivityStatus]="inst.connectivityStatus"
                      [outdated]="inst.outdated"
                    />
                  </td>
                  <td class="mono">
                    {{ inst.activeVersion !== null ? 'v' + inst.activeVersion : 'Sem snapshot' }}
                  </td>
                  <td class="mono">{{ inst.executionsLastMinute | number: '1.0-0' }}</td>
                  <td class="mono">
                    {{ inst.hostAddress || '—' }}
                    @if (inst.nodeName) {
                      <span class="node-label" [attr.title]="'Nó Kubernetes: ' + inst.nodeName">
                        {{ inst.nodeName }}
                      </span>
                    }
                  </td>
                  <td>{{ inst.lastHeartbeatAt | date: 'dd/MM/yyyy HH:mm:ss' : 'UTC' }} UTC</td>
                  <td>{{ inst.startedAt | date: 'dd/MM/yyyy HH:mm:ss' : 'UTC' }} UTC</td>
                </tr>
              }
            </tbody>
          </table>
        </div>
      }
    </article>
  `,
  styles: `
    .group-card {
      margin-bottom: 1rem;
    }

    .group-card__header {
      display: flex;
      flex-wrap: wrap;
      justify-content: space-between;
      align-items: flex-start;
      gap: 1rem;
      margin-bottom: 1rem;
    }

    .group-card__title {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 0.6rem;

      h2 {
        margin: 0;
        font-size: 1.15rem;
      }
    }

    .group-card__key {
      margin: 0.2rem 0 0;
      color: var(--color-text-muted);
      font-size: 0.875rem;
    }

    .group-card__meta {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 0.5rem;
    }

    .meta-chip {
      padding: 0.25rem 0.625rem;
      border-radius: var(--radius-sm);
      background: var(--color-surface-alt);
      font-size: 0.8125rem;
    }

    .meta-chip--warn {
      background: var(--color-warning-bg);
      color: var(--color-warning);
      border: 1px solid var(--color-warning-border);
    }

    .type-pill {
      padding: 0.15rem 0.55rem;
      border-radius: 999px;
      background: #e2e8f0;
      color: #1e293b;
      font-size: 0.75rem;
      font-weight: 700;
    }

    .type-pill--kie {
      background: #dbeafe;
      color: #1e40af;
    }

    .orphan-pill {
      padding: 0.15rem 0.5rem;
      border-radius: 999px;
      background: var(--color-warning-bg);
      color: var(--color-warning);
      border: 1px solid var(--color-warning-border);
      font-size: 0.75rem;
      font-weight: 600;
    }

    .exp-pill {
      padding: 0.15rem 0.55rem;
      border-radius: 999px;
      background: #ede9fe;
      color: #5b21b6;
      border: 1px solid #c4b5fd;
      font-size: 0.75rem;
      font-weight: 700;
    }

    .group-card__empty {
      margin: 0;
      color: var(--color-text-muted);
      font-size: 0.9rem;
    }

    .node-label {
      display: block;
      color: var(--color-text-muted);
      font-size: 0.75rem;
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class EngineTopologyGroupCardComponent {
  readonly instancesOnly = input(false);
  readonly group = input.required<EngineTopologyResponse>();

  protected readonly isKie = computed(() => this.group().engineType === 'APACHE_KIE_DMN');

  protected readonly detailRoute = computed(() =>
    this.isKie() ? ['/kie-engines', this.group().engineKey] : ['/engines', this.group().engineKey]
  );

  protected readonly experimentBadge = computed(() => {
    const exp = this.group().activeExperiment;
    if (!exp) return null;
    return exp.mode === 'SHADOW'
      ? 'EXP: SHADOW'
      : `EXP: ${100 - exp.challengerPercentage}/${exp.challengerPercentage}`;
  });
}
