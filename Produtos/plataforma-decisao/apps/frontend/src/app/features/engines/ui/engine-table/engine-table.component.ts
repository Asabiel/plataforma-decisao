import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
import { EngineSummaryResponse } from '../../models/engine.model';
import { EngineStatusBadgeComponent } from '../engine-status-badge/engine-status-badge.component';

@Component({
  selector: 'app-engine-table',
  standalone: true,
  imports: [EngineStatusBadgeComponent],
  templateUrl: './engine-table.component.html',
  styleUrl: './engine-table.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class EngineTableComponent {
  readonly engines = input.required<readonly EngineSummaryResponse[]>();
  readonly page = input.required<number>();
  readonly totalPages = input.required<number>();
  readonly totalElements = input.required<number>();

  readonly pageChange = output<number>();
  readonly viewEngine = output<string>();
  readonly editEngine = output<string>();

  protected onView(engineKey: string): void {
    this.viewEngine.emit(engineKey);
  }

  protected onEdit(engineKey: string): void {
    this.editEngine.emit(engineKey);
  }

  protected onPreviousPage(): void {
    if (this.page() > 0) {
      this.pageChange.emit(this.page() - 1);
    }
  }

  protected onNextPage(): void {
    if (this.page() + 1 < this.totalPages()) {
      this.pageChange.emit(this.page() + 1);
    }
  }
}
