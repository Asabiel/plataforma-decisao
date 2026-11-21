import { ChangeDetectionStrategy, Component, ElementRef, effect, input, output, viewChild } from '@angular/core';
import { RouterLink } from '@angular/router';
import { formatTypedValue } from '../../../rules/models/rule-draft.model';
import { RuleSnapshotResponse } from '../../models/version.model';

@Component({
  selector: 'app-version-snapshot-drawer',
  standalone: true,
  imports: [RouterLink],
  template: `
    @if (snapshot(); as snap) {
      <div class="drawer-backdrop" (click)="onBackdropClick($event)">
        <aside
          #drawerPanel
          class="drawer-panel"
          role="dialog"
          aria-modal="true"
          aria-labelledby="snapshot-drawer-title"
          tabindex="-1"
          (keydown.escape)="closed.emit()"
        >
          <header class="drawer-panel__header">
            <div>
              <span class="readonly-pill">Somente leitura · Snapshot imutável</span>
              <h2 id="snapshot-drawer-title">Versão v{{ snap.versionNumber }} — {{ snap.engineKey }}</h2>
            </div>
            <button
              #closeButton
              type="button"
              class="btn btn--secondary btn--sm"
              (click)="closed.emit()"
            >
              Fechar
            </button>
          </header>

          <dl class="meta-grid">
            <div>
              <dt>Hit Policy</dt>
              <dd class="mono">{{ snap.hitPolicy }}</dd>
            </div>
            <div>
              <dt>Status Outbox / Kafka</dt>
              <dd class="mono">{{ snap.publicationStatus }}</dd>
            </div>
            <div>
              <dt>Autor</dt>
              <dd>{{ snap.publishedBy ?? 'portal-user' }}</dd>
            </div>
            <div>
              <dt>Publicado em (UTC)</dt>
              <dd class="mono">{{ snap.publishedAt }}</dd>
            </div>
            <div class="meta-grid__wide">
              <dt>Checksum SHA-256</dt>
              <dd><code class="mono checksum-code">{{ snap.checksumSha256 }}</code></dd>
            </div>
            <div class="meta-grid__wide">
              <dt>Notas da versão</dt>
              <dd>{{ snap.releaseNotes ?? 'Sem notas registradas.' }}</dd>
            </div>
          </dl>

          <section class="drawer-section" aria-label="Contrato congelado">
            <h3>Contrato congelado (RN-002)</h3>
            <div class="contract-cols">
              <div>
                <h4>Entrada ({{ snap.contractSnapshot.inputFields.length }})</h4>
                <ul>
                  @for (field of snap.contractSnapshot.inputFields; track field.name) {
                    <li>
                      <code class="mono">{{ field.name }}</code>
                      <span>({{ field.type }}{{ field.required ? ', obrigatório' : ', opcional' }})</span>
                    </li>
                  }
                </ul>
              </div>
              <div>
                <h4>Saída ({{ snap.contractSnapshot.outputFields.length }})</h4>
                <ul>
                  @for (field of snap.contractSnapshot.outputFields; track field.name) {
                    <li>
                      <code class="mono">{{ field.name }}</code>
                      <span>({{ field.type }})</span>
                    </li>
                  }
                </ul>
              </div>
            </div>
          </section>

          <section class="drawer-section" aria-label="Regras congeladas do snapshot">
            <h3>Regras do snapshot ({{ snap.rules.length }})</h3>
            <div class="rules-list">
              @for (rule of snap.rules; track rule.id) {
                <article class="rule-card" [class.rule-card--disabled]="!rule.enabled">
                  <div class="rule-card__head">
                    <strong class="mono">{{ rule.id }}</strong>
                    <span>Prioridade {{ rule.priority }} · {{ rule.enabled ? 'Ativa' : 'Desabilitada' }}</span>
                  </div>
                  @if (rule.description) {
                    <p class="rule-card__desc">{{ rule.description }}</p>
                  }
                  <div class="rule-card__body">
                    <div>
                      <span class="sublabel">Condições:</span>
                      <ul class="compact-list">
                        @for (cond of rule.conditions; track $index) {
                          <li class="mono">
                            {{ cond.field }} {{ cond.operator }} {{ formatVal(cond.value) }}
                          </li>
                        } @empty {
                          <li>Sem condições (sempre verdadeira)</li>
                        }
                      </ul>
                    </div>
                    <div>
                      <span class="sublabel">Saídas:</span>
                      <ul class="compact-list">
                        @for (entry of outputEntries(rule.outputs); track entry[0]) {
                          <li class="mono">{{ entry[0] }} = {{ formatVal(entry[1]) }}</li>
                        }
                      </ul>
                    </div>
                  </div>
                </article>
              }
            </div>

            <div class="default-output">
              <span class="sublabel">Saída padrão (fallback RN-009):</span>
              @if (outputEntries(snap.defaultOutput).length === 0) {
                <span>Não configurada</span>
              } @else {
                <span class="mono">{{ formatMap(snap.defaultOutput) }}</span>
              }
            </div>
          </section>

          <footer class="drawer-panel__footer">
            <a
              class="btn btn--primary"
              [routerLink]="['/engines', snap.engineKey, 'sandbox']"
              [queryParams]="{ target: 'PUBLISHED', version: snap.versionNumber }"
            >
              Simular esta versão no Sandbox
            </a>
            <button type="button" class="btn btn--secondary" (click)="closed.emit()">Fechar gaveta</button>
          </footer>
        </aside>
      </div>
    }
  `,
  styles: `
    .drawer-backdrop {
      position: fixed;
      inset: 0;
      z-index: 55;
      display: flex;
      justify-content: flex-end;
      background: rgba(15, 23, 42, 0.45);
    }

    .drawer-panel {
      width: min(100vw, 44rem);
      height: 100%;
      overflow-y: auto;
      padding: 1.5rem;
      background: var(--color-surface);
      border-left: 1px solid var(--color-border);
      box-shadow: -12px 0 36px rgba(15, 23, 42, 0.2);
      display: grid;
      gap: 1.25rem;
      align-content: start;
    }

    .drawer-panel__header {
      display: flex;
      justify-content: space-between;
      align-items: flex-start;
      gap: 1rem;
      border-bottom: 1px solid var(--color-border);
      padding-bottom: 1rem;

      h2 {
        margin: 0.35rem 0 0;
        font-size: 1.25rem;
      }
    }

    .readonly-pill {
      display: inline-flex;
      padding: 0.15rem 0.6rem;
      border-radius: 999px;
      background: #e0e7ff;
      color: #3730a3;
      font-size: 0.75rem;
      font-weight: 700;
    }

    .meta-grid {
      display: grid;
      grid-template-columns: repeat(auto-fit, minmax(12rem, 1fr));
      gap: 0.75rem;
      margin: 0;
      padding: 0.875rem;
      border-radius: var(--radius-md);
      background: var(--color-surface-alt);
      border: 1px solid var(--color-border);

      dt {
        font-size: 0.75rem;
        text-transform: uppercase;
        color: var(--color-text-muted);
        font-weight: 700;
      }

      dd {
        margin: 0.2rem 0 0;
        font-size: 0.875rem;
        word-break: break-word;
      }

      &__wide {
        grid-column: 1 / -1;
      }
    }

    .checksum-code {
      font-size: 0.78rem;
      color: var(--color-text);
    }

    .drawer-section {
      display: grid;
      gap: 0.75rem;

      h3 {
        margin: 0;
        font-size: 1rem;
      }

      h4 {
        margin: 0 0 0.35rem;
        font-size: 0.875rem;
      }
    }

    .contract-cols {
      display: grid;
      grid-template-columns: repeat(auto-fit, minmax(13rem, 1fr));
      gap: 1rem;

      ul {
        margin: 0;
        padding-left: 1.1rem;
        display: grid;
        gap: 0.25rem;
        font-size: 0.875rem;
      }
    }

    .rules-list {
      display: grid;
      gap: 0.75rem;
    }

    .rule-card {
      padding: 0.875rem;
      border: 1px solid var(--color-border);
      border-radius: var(--radius-md);
      background: var(--color-surface);
      display: grid;
      gap: 0.5rem;

      &--disabled {
        opacity: 0.65;
        background: var(--color-surface-alt);
      }

      &__head {
        display: flex;
        justify-content: space-between;
        gap: 0.5rem;
        font-size: 0.875rem;
      }

      &__desc {
        margin: 0;
        font-size: 0.875rem;
        color: var(--color-text-muted);
      }

      &__body {
        display: grid;
        grid-template-columns: repeat(auto-fit, minmax(12rem, 1fr));
        gap: 0.75rem;
        font-size: 0.8125rem;
      }
    }

    .sublabel {
      font-weight: 700;
      color: var(--color-text-muted);
      font-size: 0.75rem;
      text-transform: uppercase;
    }

    .compact-list {
      margin: 0.25rem 0 0;
      padding-left: 1rem;
    }

    .default-output {
      padding: 0.75rem;
      border-radius: var(--radius-sm);
      background: var(--color-surface-alt);
      display: flex;
      flex-wrap: wrap;
      gap: 0.5rem;
      align-items: center;
      font-size: 0.875rem;
    }

    .drawer-panel__footer {
      display: flex;
      justify-content: flex-end;
      gap: 0.75rem;
      padding-top: 0.75rem;
      border-top: 1px solid var(--color-border);
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class VersionSnapshotDrawerComponent {
  readonly snapshot = input<RuleSnapshotResponse | null>(null);
  readonly closed = output<void>();

  readonly closeButton = viewChild<ElementRef<HTMLButtonElement>>('closeButton');

  constructor() {
    effect(() => {
      if (this.snapshot()) {
        queueMicrotask(() => {
          this.closeButton()?.nativeElement.focus();
        });
      }
    });
  }

  protected onBackdropClick(event: MouseEvent): void {
    if (event.target === event.currentTarget) {
      this.closed.emit();
    }
  }

  protected formatVal(value: unknown): string {
    return formatTypedValue(value);
  }

  protected outputEntries(outputs: Readonly<Record<string, unknown>>): [string, unknown][] {
    return Object.entries(outputs ?? {});
  }

  protected formatMap(outputs: Readonly<Record<string, unknown>>): string {
    return Object.entries(outputs ?? {})
      .map(([k, v]) => `${k} = ${formatTypedValue(v)}`)
      .join(', ');
  }
}
