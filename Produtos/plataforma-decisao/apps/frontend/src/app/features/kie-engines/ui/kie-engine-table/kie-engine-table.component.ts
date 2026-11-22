import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
import { KieEngineSummaryResponse } from '../../models/kie-engine.model';

@Component({
  selector: 'app-kie-engine-table',
  standalone: true,
  imports: [],
  templateUrl: './kie-engine-table.component.html',
  styleUrl: './kie-engine-table.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class KieEngineTableComponent {
  readonly engines = input.required<readonly KieEngineSummaryResponse[]>();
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
