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
import { RouterLink } from '@angular/router';
import {
  KieDmnSnapshotResponse,
  KiePublicationDispatchStatus,
  formatXmlSize,
} from '../../models/kie-dmn-version.model';
import { DmnVisualEditorHostComponent } from '../dmn-visual-editor-host/dmn-visual-editor-host.component';

type DrawerViewTab = 'diagram' | 'xml';

@Component({
  selector: 'app-kie-version-snapshot-drawer',
  standalone: true,
  imports: [RouterLink, DmnVisualEditorHostComponent],
  template: `
    @if (snapshot(); as snap) {
      <div class="drawer-backdrop" (click)="onBackdropClick($event)">
        <aside
          #drawerPanel
          class="drawer-panel"
          role="dialog"
          aria-modal="true"
          aria-labelledby="kie-snapshot-drawer-title"
          tabindex="-1"
          (keydown)="onKeydown($event)"
        >
          <header class="drawer-panel__header">
            <div>
              <span class="readonly-pill">Snapshot DMN somente leitura (RN-006 / RN-014)</span>
              <h2 id="kie-snapshot-drawer-title">
                Versão <span class="mono">v{{ snap.versionNumber }}</span> — {{ snap.modelSummary.modelName }}
              </h2>
              <p class="drawer-panel__subtitle mono">{{ snap.modelSummary.modelNamespace }}</p>
            </div>
            <div class="header-actions">
              <a
                class="btn btn--secondary btn--sm"
                [routerLink]="['/kie-engines', snap.engineKey, 'sandbox']"
                [queryParams]="{ target: 'PUBLISHED', version: snap.versionNumber }"
              >
                Simular no Sandbox
              </a>
              <button
                type="button"
                class="btn btn--ghost btn--sm"
                aria-label="Fechar visualização de snapshot DMN"
                (click)="closed.emit()"
              >
                Fechar
              </button>
            </div>
          </header>

          <dl class="metadata-grid">
            <div>
              <dt>Status Outbox Kafka</dt>
              <dd>
                <span class="status-pill" [class]="statusClass(snap.publicationDispatch.status)">
                  {{ statusLabel(snap.publicationDispatch.status) }}
                </span>
                <span class="meta-detail mono">eventId: {{ snap.publicationDispatch.eventId }} ({{ snap.publicationDispatch.attempts }} tentativa(s))</span>
              </dd>
            </div>
            <div>
              <dt>Checksum SHA-256</dt>
              <dd class="copy-row">
                <code class="mono sha-code">{{ snap.checksumSha256 }}</code>
                <button type="button" class="btn btn--ghost btn--sm" (click)="copyText(snap.checksumSha256, 'sha')">
                  {{ copiedTarget() === 'sha' ? 'SHA-256 copiado!' : 'Copiar SHA-256' }}
                </button>
              </dd>
            </div>
            <div>
              <dt>Autor / Publicação (UTC)</dt>
              <dd>{{ snap.publishedBy ?? 'portal-user' }} · <span class="mono">{{ formatUtc(snap.publishedAt) }}</span></dd>
            </div>
            <div>
              <dt>Tamanho XML</dt>
              <dd>{{ formatSize(snap.xmlSizeBytes) }}</dd>
            </div>
            <div>
              <dt>Decisões ({{ snap.modelSummary.decisionNames.length }})</dt>
              <dd>{{ decisionListLabel() }}</dd>
            </div>
            <div>
              <dt>Entradas ({{ snap.modelSummary.inputDataNames.length }})</dt>
              <dd>{{ inputListLabel() }}</dd>
            </div>
            <div class="full-span">
              <dt>Notas da versão</dt>
              <dd>{{ snap.releaseNotes ?? 'Sem notas informadas.' }}</dd>
            </div>
            @if (snap.publicationDispatch.lastError) {
              <div class="full-span">
                <dt>Último erro de envio Kafka</dt>
                <dd class="error-detail mono">{{ snap.publicationDispatch.lastError }}</dd>
              </div>
            }
          </dl>

          <div class="viewer-tabs" role="tablist" aria-label="Modo de inspeção do snapshot DMN">
            <button
              type="button"
              role="tab"
              class="tab-btn"
              [class.tab-btn--active]="activeTab() === 'diagram'"
              [attr.aria-selected]="activeTab() === 'diagram'"
              (click)="selectTab('diagram')"
            >
              Diagrama DMN (somente leitura)
            </button>
            <button
              type="button"
              role="tab"
              class="tab-btn"
              [class.tab-btn--active]="activeTab() === 'xml'"
              [attr.aria-selected]="activeTab() === 'xml'"
              (click)="selectTab('xml')"
            >
              XML DMN (somente leitura)
            </button>
          </div>

          @if (activeTab() === 'diagram') {
            <div class="viewer-pane">
              @if (diagramLoadError()) {
                <div class="viewer-fallback" role="alert">
                  {{ diagramLoadError() }}
                </div>
              }
              <app-dmn-visual-editor-host
                [initialXml]="snap.dmnXml"
                [readOnly]="true"
                (loadError)="onDiagramError($event)"
              />
            </div>
          } @else {
            <div class="xml-pane">
              <div class="xml-pane__toolbar">
                <span>Artefato XML DMN imutável</span>
                <button type="button" class="btn btn--secondary btn--sm" (click)="copyText(snap.dmnXml, 'xml')">
                  {{ copiedTarget() === 'xml' ? 'XML copiado!' : 'Copiar XML DMN' }}
                </button>
              </div>
              <pre class="xml-pre"><code class="mono">{{ snap.dmnXml }}</code></pre>
            </div>
          }
        </aside>
      </div>
    }
  `,
  styles: `
    .drawer-backdrop {
      position: fixed;
      inset: 0;
      z-index: 60;
      display: flex;
      justify-content: flex-end;
      background: rgba(15, 23, 42, 0.56);
    }

    .drawer-panel {
      width: min(100vw, 60rem);
      height: 100%;
      overflow-y: auto;
      padding: 1.5rem;
      background: var(--color-surface);
      border-left: 1px solid var(--color-border);
      box-shadow: -12px 0 36px rgba(15, 23, 42, 0.25);
      display: grid;
      align-content: start;
      gap: 1.25rem;

      &:focus {
        outline: none;
      }
    }

    .drawer-panel__header {
      display: flex;
      justify-content: space-between;
      align-items: flex-start;
      flex-wrap: wrap;
      gap: 1rem;

      h2 {
        margin: 0.35rem 0 0;
        font-size: 1.25rem;
      }
    }

    .drawer-panel__subtitle {
      margin: 0.25rem 0 0;
      font-size: 0.8125rem;
      color: var(--color-text-muted);
      word-break: break-all;
    }

    .readonly-pill {
      display: inline-flex;
      padding: 0.15rem 0.6rem;
      border-radius: 999px;
      background: #e0f2fe;
      color: #0369a1;
      font-size: 0.75rem;
      font-weight: 700;
    }

    .header-actions {
      display: flex;
      gap: 0.5rem;
      flex-wrap: wrap;
    }

    .metadata-grid {
      display: grid;
      grid-template-columns: repeat(auto-fit, minmax(15rem, 1fr));
      gap: 0.85rem 1rem;
      margin: 0;
      padding: 1rem;
      border-radius: var(--radius-md);
      background: var(--color-surface-alt);
      border: 1px solid var(--color-border);

      dt {
        font-size: 0.75rem;
        font-weight: 700;
        text-transform: uppercase;
        letter-spacing: 0.03em;
        color: var(--color-text-muted);
      }

      dd {
        margin: 0.25rem 0 0;
        font-size: 0.875rem;
        word-break: break-word;
      }
    }

    .full-span {
      grid-column: 1 / -1;
    }

    .copy-row {
      display: flex;
      align-items: center;
      flex-wrap: wrap;
      gap: 0.5rem;
    }

    .sha-code {
      font-size: 0.75rem;
      word-break: break-all;
    }

    .meta-detail {
      display: block;
      margin-top: 0.25rem;
      font-size: 0.75rem;
      color: var(--color-text-muted);
    }

    .error-detail {
      color: #991b1b;
      font-size: 0.8125rem;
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

    .viewer-tabs {
      display: flex;
      gap: 0.5rem;
      border-bottom: 1px solid var(--color-border);
      padding-bottom: 0.5rem;
    }

    .tab-btn {
      padding: 0.45rem 0.9rem;
      border: 1px solid var(--color-border);
      border-radius: var(--radius-md);
      background: var(--color-surface);
      color: var(--color-text-muted);
      font-weight: 600;
      font-size: 0.875rem;
      cursor: pointer;

      &--active {
        background: var(--color-primary);
        border-color: var(--color-primary);
        color: #fff;
      }
    }

    .viewer-pane {
      min-height: 24rem;
    }

    .viewer-fallback {
      margin-bottom: 0.75rem;
      padding: 0.75rem 1rem;
      border-radius: var(--radius-md);
      background: #fef3c7;
      border: 1px solid #f59e0b;
      color: #92400e;
      font-size: 0.875rem;
    }

    .xml-pane {
      display: grid;
      gap: 0.5rem;
    }

    .xml-pane__toolbar {
      display: flex;
      justify-content: space-between;
      align-items: center;
      font-size: 0.8125rem;
      color: var(--color-text-muted);
    }

    .xml-pre {
      margin: 0;
      padding: 1rem;
      max-height: 28rem;
      overflow: auto;
      border-radius: var(--radius-md);
      border: 1px solid var(--color-border);
      background: #0f172a;
      color: #e2e8f0;
      font-size: 0.8125rem;
      line-height: 1.45;
      white-space: pre-wrap;
      word-break: break-word;
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class KieVersionSnapshotDrawerComponent {
  readonly snapshot = input.required<KieDmnSnapshotResponse | null>();
  readonly closed = output<void>();

  readonly drawerPanel = viewChild<ElementRef<HTMLElement>>('drawerPanel');

  protected readonly activeTab = signal<DrawerViewTab>('diagram');
  protected readonly copiedTarget = signal<'sha' | 'xml' | null>(null);
  protected readonly diagramLoadError = signal<string | null>(null);

  protected readonly decisionListLabel = computed(() => {
    const names = this.snapshot()?.modelSummary.decisionNames ?? [];
    return names.length > 0 ? names.join(', ') : 'Nenhuma decisão declarada';
  });

  protected readonly inputListLabel = computed(() => {
    const names = this.snapshot()?.modelSummary.inputDataNames ?? [];
    return names.length > 0 ? names.join(', ') : 'Nenhuma entrada declarada';
  });

  constructor() {
    effect(() => {
      if (this.snapshot()) {
        this.activeTab.set('diagram');
        this.copiedTarget.set(null);
        this.diagramLoadError.set(null);
        queueMicrotask(() => {
          this.drawerPanel()?.nativeElement.focus();
        });
      }
    });
  }

  protected selectTab(tab: DrawerViewTab): void {
    this.activeTab.set(tab);
  }

  protected onDiagramError(message: string): void {
    this.diagramLoadError.set(message);
  }

  protected async copyText(value: string, target: 'sha' | 'xml'): Promise<void> {
    try {
      await globalThis.navigator?.clipboard?.writeText(value);
      this.copiedTarget.set(target);
    } catch {
      this.copiedTarget.set(null);
    }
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

  protected onBackdropClick(event: MouseEvent): void {
    if (event.target === event.currentTarget) {
      this.closed.emit();
    }
  }

  protected onKeydown(event: KeyboardEvent): void {
    if (event.key === 'Escape') {
      event.preventDefault();
      this.closed.emit();
    }
  }
}
