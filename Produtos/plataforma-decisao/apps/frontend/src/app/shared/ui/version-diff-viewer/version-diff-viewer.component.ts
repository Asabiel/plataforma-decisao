import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { CommonModule } from '@angular/common';
import { KieDmnDiffResponse } from '../../../features/kie-engines/models/kie-dmn-version.model';
import { NativeVersionDiffResponse } from '../../../features/versions/models/version.model';

@Component({
  selector: 'app-version-diff-viewer',
  standalone: true,
  imports: [CommonModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (nativeDiff(); as nd) {
      <section class="diff-viewer" data-testid="native-diff-viewer">
        <header class="diff-viewer__header">
          <h3>Comparação: {{ nd.fromRef }} &rarr; {{ nd.toRef }}</h3>
          <span class="badge" [class.badge--warn]="nd.diff.hasDifferences" [class.badge--ok]="!nd.diff.hasDifferences">
            {{ nd.diff.hasDifferences ? 'Diferenças encontradas' : 'Sem diferenças' }}
          </span>
        </header>

        @if (nd.diff.hitPolicyChanged) {
          <div class="diff-block">
            <strong>Hit Policy alterada:</strong>
            <span class="diff-old">{{ nd.diff.beforeHitPolicy }}</span> &rarr;
            <span class="diff-new">{{ nd.diff.afterHitPolicy }}</span>
          </div>
        }

        @if (nd.diff.contractChanges.length > 0) {
          <div class="diff-block">
            <h4>Contrato ({{ nd.diff.contractChanges.length }})</h4>
            <ul class="diff-list">
              @for (c of nd.diff.contractChanges; track c.section + ':' + c.fieldName) {
                <li class="diff-row" [attr.data-change]="c.changeType">
                  <span class="tag">{{ c.changeType }}</span>
                  <strong>{{ c.section }}.{{ c.fieldName }}</strong>
                  @if (c.beforeType || c.afterType) {
                    <span>{{ c.beforeType ?? '—' }} &rarr; {{ c.afterType ?? '—' }}</span>
                  }
                </li>
              }
            </ul>
          </div>
        }

        @if (nd.diff.ruleChanges.length > 0) {
          <div class="diff-block">
            <h4>Regras ({{ nd.diff.ruleChanges.length }})</h4>
            <ul class="diff-list">
              @for (r of nd.diff.ruleChanges; track r.ruleId) {
                <li class="diff-row" [attr.data-change]="r.changeType">
                  <span class="tag">{{ r.changeType }}</span>
                  <strong>{{ r.ruleId }}</strong>
                  @if (r.changedFields.length > 0) {
                    <small>({{ r.changedFields.join(', ') }})</small>
                  }
                  @if (r.beforeSummary) {
                    <div class="diff-old">- {{ r.beforeSummary }}</div>
                  }
                  @if (r.afterSummary) {
                    <div class="diff-new">+ {{ r.afterSummary }}</div>
                  }
                </li>
              }
            </ul>
          </div>
        }
      </section>
    }

    @if (kieDiff(); as kd) {
      <section class="diff-viewer" data-testid="kie-diff-viewer">
        <header class="diff-viewer__header">
          <h3>Comparação DMN: {{ kd.fromRef }} &rarr; {{ kd.toRef }}</h3>
          <span class="badge" [class.badge--warn]="kd.hasDifferences" [class.badge--ok]="!kd.hasDifferences">
            {{ kd.hasDifferences ? 'Diferenças encontradas' : 'Sem diferenças' }}
          </span>
        </header>

        @if (kd.addedDecisions.length > 0 || kd.removedDecisions.length > 0) {
          <div class="diff-block">
            <h4>Decisões</h4>
            @for (d of kd.addedDecisions; track d) {
              <div class="diff-new">+ {{ d }}</div>
            }
            @for (d of kd.removedDecisions; track d) {
              <div class="diff-old">- {{ d }}</div>
            }
          </div>
        }

        @if (kd.addedInputs.length > 0 || kd.removedInputs.length > 0) {
          <div class="diff-block">
            <h4>Entradas</h4>
            @for (i of kd.addedInputs; track i) {
              <div class="diff-new">+ {{ i }}</div>
            }
            @for (i of kd.removedInputs; track i) {
              <div class="diff-old">- {{ i }}</div>
            }
          </div>
        }

        @if (kd.unifiedDiff) {
          <pre class="diff-pre">{{ kd.unifiedDiff }}</pre>
        }
      </section>
    }
  `,
  styles: [`
    .diff-viewer { border: 1px solid var(--border-color, #d0d7de); border-radius: 8px; padding: 1rem; background: #fff; }
    .diff-viewer__header { display: flex; justify-content: space-between; align-items: center; margin-bottom: 0.75rem; }
    .diff-block { margin-top: 0.75rem; }
    .diff-list { list-style: none; padding: 0; margin: 0.25rem 0 0; display: grid; gap: 0.4rem; }
    .diff-row { padding: 0.5rem; border-radius: 6px; border: 1px solid #e5e7eb; }
    .diff-row[data-change='ADDED'] { background: #ecfdf5; }
    .diff-row[data-change='REMOVED'] { background: #fef2f2; }
    .diff-row[data-change='MODIFIED'] { background: #fffbeb; }
    .diff-old { color: #b91c1c; font-family: monospace; font-size: 0.85rem; }
    .diff-new { color: #047857; font-family: monospace; font-size: 0.85rem; }
    .diff-pre { background: #0f172a; color: #e2e8f0; padding: 0.75rem; border-radius: 6px; overflow: auto; max-height: 420px; font-size: 0.8rem; }
    .tag { font-size: 0.7rem; font-weight: 700; padding: 0.1rem 0.4rem; border-radius: 4px; background: #e2e8f0; margin-right: 0.4rem; }
    .badge { font-size: 0.75rem; font-weight: 600; padding: 0.2rem 0.6rem; border-radius: 999px; }
    .badge--ok { background: #d1fae5; color: #065f46; }
    .badge--warn { background: #fef3c7; color: #92400e; }
  `],
})
export class VersionDiffViewerComponent {
  readonly nativeDiff = input<NativeVersionDiffResponse | null>(null);
  readonly kieDiff = input<KieDmnDiffResponse | null>(null);
}
