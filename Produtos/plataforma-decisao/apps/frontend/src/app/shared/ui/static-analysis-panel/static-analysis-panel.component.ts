import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { CommonModule } from '@angular/common';

export type AnalysisSeverity = 'ERROR' | 'WARNING';

export interface RuleAnalysisFindingDto {
  readonly findingType: string;
  readonly severity: AnalysisSeverity;
  readonly targetId: string | null;
  readonly fieldName: string | null;
  readonly message: string;
  readonly suggestion: string | null;
}

export interface StaticAnalysisReportResponse {
  readonly engineType: string;
  readonly draftVersion: number | null;
  readonly analyzedAt: string;
  readonly errorCount: number;
  readonly warningCount: number;
  readonly findings: readonly RuleAnalysisFindingDto[];
  readonly limitedFields: readonly string[];
}

@Component({
  selector: 'app-static-analysis-panel',
  standalone: true,
  imports: [CommonModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (report(); as rep) {
      <section class="analysis-panel" data-testid="static-analysis-panel">
        <header class="analysis-panel__header">
          <strong>Análise estática</strong>
          <div class="analysis-panel__counts">
            <span class="chip chip--error">{{ rep.errorCount }} erro(s)</span>
            <span class="chip chip--warn">{{ rep.warningCount }} aviso(s)</span>
          </div>
        </header>

        @if (rep.findings.length === 0) {
          <p class="analysis-panel__ok">Nenhum gap, overlap ou regra inalcançável encontrado.</p>
        } @else {
          <ul class="analysis-panel__list">
            @for (f of rep.findings; track $index) {
              <li class="finding" [class.finding--error]="f.severity === 'ERROR'" [class.finding--warn]="f.severity === 'WARNING'">
                <div class="finding__head">
                  <span class="chip" [class.chip--error]="f.severity === 'ERROR'" [class.chip--warn]="f.severity === 'WARNING'">
                    {{ f.severity }}
                  </span>
                  <strong>{{ f.findingType }}</strong>
                  @if (f.targetId) {
                    <code>{{ f.targetId }}</code>
                  }
                  @if (f.fieldName) {
                    <span>({{ f.fieldName }})</span>
                  }
                </div>
                <p class="finding__msg">{{ f.message }}</p>
                @if (f.suggestion) {
                  <small class="finding__hint">Sugestão: {{ f.suggestion }}</small>
                }
              </li>
            }
          </ul>
        }

        @if (rep.limitedFields.length > 0) {
          <p class="analysis-panel__limited">
            Campos com cobertura parcial (domínio aberto): {{ rep.limitedFields.join(', ') }}
          </p>
        }
      </section>
    }
  `,
  styles: [`
    .analysis-panel { border: 1px solid var(--border-color, #d0d7de); border-radius: 8px; padding: 1rem; margin: 1rem 0; background: #fff; }
    .analysis-panel__header { display: flex; justify-content: space-between; align-items: center; margin-bottom: 0.75rem; }
    .analysis-panel__counts { display: flex; gap: 0.5rem; }
    .analysis-panel__ok { color: #065f46; font-weight: 500; margin: 0; }
    .analysis-panel__list { list-style: none; padding: 0; margin: 0; display: grid; gap: 0.5rem; }
    .finding { padding: 0.6rem 0.75rem; border-radius: 6px; border-left: 4px solid #cbd5e1; background: #f8fafc; }
    .finding--error { border-left-color: #dc2626; background: #fef2f2; }
    .finding--warn { border-left-color: #d97706; background: #fffbeb; }
    .finding__head { display: flex; align-items: center; gap: 0.45rem; flex-wrap: wrap; }
    .finding__msg { margin: 0.3rem 0 0.15rem; font-size: 0.9rem; }
    .finding__hint { color: #475569; }
    .analysis-panel__limited { margin: 0.75rem 0 0; font-size: 0.8rem; color: #64748b; }
    .chip { font-size: 0.72rem; font-weight: 700; padding: 0.15rem 0.5rem; border-radius: 999px; }
    .chip--error { background: #fee2e2; color: #991b1b; }
    .chip--warn { background: #fef3c7; color: #92400e; }
  `],
})
export class StaticAnalysisPanelComponent {
  readonly report = input<StaticAnalysisReportResponse | null>(null);
}
