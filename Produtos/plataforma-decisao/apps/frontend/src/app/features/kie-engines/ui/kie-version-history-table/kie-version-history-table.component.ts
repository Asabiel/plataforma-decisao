import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
import { RouterLink } from '@angular/router';
import {
  KieDmnVersionSummaryResponse,
  KiePublicationDispatchStatus,
  formatChecksumShort,
  formatXmlSize,
} from '../../models/kie-dmn-version.model';

@Component({
  selector: 'app-kie-version-history-table',
  standalone: true,
  imports: [RouterLink],
  template: `
    <div class="data-table-wrap">
      <table class="data-table" aria-label="Histórico de versões DMN publicadas">
        <thead>
          <tr>
            <th scope="col">Versão</th>
            <th scope="col">Modelo DMN</th>
            <th scope="col">SHA-256 / Tamanho</th>
            <th scope="col">Notas da versão</th>
            <th scope="col">Autor</th>
            <th scope="col">Publicada em (UTC)</th>
            <th scope="col">Distribuição Kafka</th>
            <th scope="col">Ações</th>
          </tr>
        </thead>
        <tbody>
          @for (item of versions(); track item.snapshotId) {
            <tr [attr.data-version]="item.versionNumber">
              <td>
                <div class="version-cell">
                  <strong class="mono">v{{ item.versionNumber }}</strong>
                  @if (item.versionNumber === activeVersionNumber()) {
                    <span class="badge badge--active">Versão ativa</span>
                  }
                  @if (item.rollbackOfVersion) {
                    <span class="badge badge--rollback">Rollback de v{{ item.rollbackOfVersion }}</span>
                  }
                </div>
              </td>
              <td>
                <div class="model-cell">
                  <strong>{{ item.modelName }}</strong>
                  <span class="meta-text">{{ item.decisionCount }} decisão(ões)</span>
                </div>
              </td>
              <td>
                <div class="model-cell">
                  <code class="mono">{{ shortSha(item.checksumSha256) }}</code>
                  <span class="meta-text">{{ formatSize(item.xmlSizeBytes) }}</span>
                </div>
              </td>
              <td>{{ item.releaseNotes ?? '—' }}</td>
              <td>{{ item.publishedBy ?? 'portal-user' }}</td>
              <td class="mono">{{ formatUtc(item.publishedAt) }}</td>
              <td>
                <span class="status-pill" [class]="statusClass(item.dispatchStatus)">
                  {{ statusLabel(item.dispatchStatus) }}
                </span>
              </td>
              <td>
                <div class="row-actions">
                  <button
                    type="button"
                    class="btn btn--secondary btn--sm"
                    [disabled]="loading()"
                    (click)="inspectRequested.emit(item.versionNumber)"
                  >
                    Visualizar snapshot
                  </button>
                  <a
                    class="btn btn--secondary btn--sm"
                    [routerLink]="['/kie-engines', engineKey(), 'versions', 'diff']"
                    [queryParams]="{ from: item.versionNumber, to: 'DRAFT' }"
                  >
                    Comparar com DRAFT
                  </a>
                  @if (item.versionNumber !== activeVersionNumber()) {
                    <button
                      type="button"
                      class="btn btn--secondary btn--sm"
                      [disabled]="loading()"
                      (click)="rollbackRequested.emit(item.versionNumber)"
                    >
                      Restaurar versão
                    </button>
                  }
                  <a
                    class="btn btn--secondary btn--sm"
                    [routerLink]="['/kie-engines', engineKey(), 'sandbox']"
                    [queryParams]="{ target: 'PUBLISHED', version: item.versionNumber }"
                  >
                    Simular no Sandbox
                  </a>
                </div>
              </td>
            </tr>
          }
        </tbody>
      </table>
    </div>
  `,
  styles: `
    .version-cell {
      display: flex;
      align-items: center;
      gap: 0.5rem;
      flex-wrap: wrap;
    }

    .model-cell {
      display: grid;
      gap: 0.15rem;
    }

    .meta-text {
      font-size: 0.78rem;
      color: var(--color-text-muted);
    }

    .badge {
      display: inline-flex;
      padding: 0.125rem 0.5rem;
      border-radius: 999px;
      font-size: 0.75rem;
      font-weight: 700;

      &--active {
        background: #dbeafe;
        color: #1d4ed8;
      }

      &--rollback {
        background: #fef3c7;
        color: #92400e;
      }
    }

    .status-pill {
      display: inline-flex;
      padding: 0.15rem 0.6rem;
      border-radius: 999px;
      font-size: 0.75rem;
      font-weight: 700;

      &--sent {
        background: #dcfce7;
        color: #166534;
      }

      &--pending {
        background: #fef3c7;
        color: #92400e;
      }

      &--failed {
        background: #fee2e2;
        color: #991b1b;
      }
    }

    .row-actions {
      display: flex;
      gap: 0.5rem;
      flex-wrap: wrap;
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class KieVersionHistoryTableComponent {
  readonly engineKey = input.required<string>();
  readonly versions = input.required<readonly KieDmnVersionSummaryResponse[]>();
  readonly activeVersionNumber = input<number | null>(null);
  readonly loading = input(false);

  readonly inspectRequested = output<number>();
  readonly rollbackRequested = output<number>();

  protected shortSha(checksum: string): string {
    return formatChecksumShort(checksum);
  }

  protected formatSize(bytes: number): string {
    return formatXmlSize(bytes);
  }

  protected formatUtc(iso: string): string {
    return iso.replace('T', ' ').replace(/\.\d+Z$/, 'Z');
  }

  protected statusLabel(status: KiePublicationDispatchStatus): string {
    switch (status) {
      case 'SENT':
        return 'SENT · Enviada';
      case 'PENDING':
        return 'PENDING · Outbox';
      case 'FAILED':
        return 'FAILED · Erro envio';
    }
  }

  protected statusClass(status: KiePublicationDispatchStatus): string {
    switch (status) {
      case 'SENT':
        return 'status-pill status-pill--sent';
      case 'PENDING':
        return 'status-pill status-pill--pending';
      case 'FAILED':
        return 'status-pill status-pill--failed';
    }
  }
}
