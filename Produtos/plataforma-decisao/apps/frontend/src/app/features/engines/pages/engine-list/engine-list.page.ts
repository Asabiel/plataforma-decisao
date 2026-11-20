import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { ProblemDetailAlertComponent } from '../../../../shared/ui/problem-detail-alert/problem-detail-alert.component';
import { EnginesStore } from '../../data/engines.store';
import { EngineTableComponent } from '../../ui/engine-table/engine-table.component';

@Component({
  selector: 'app-engine-list-page',
  standalone: true,
  imports: [FormsModule, RouterLink, ProblemDetailAlertComponent, EngineTableComponent],
  templateUrl: './engine-list.page.html',
  styleUrl: './engine-list.page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class EngineListPageComponent implements OnInit {
  protected readonly store = inject(EnginesStore);
  private readonly router = inject(Router);

  protected readonly searchInput = signal('');
  protected readonly sortInput = signal('createdAt,desc');

  ngOnInit(): void {
    this.searchInput.set(this.store.search());
    this.sortInput.set(this.store.sort());
    void this.store.loadEngines();
  }

  protected onSearchSubmit(): void {
    void this.store.loadEngines({
      page: 0,
      search: this.searchInput(),
      sort: this.sortInput(),
    });
  }

  protected onSortChange(nextSort: string): void {
    this.sortInput.set(nextSort);
    void this.store.loadEngines({ page: 0, sort: nextSort });
  }

  protected onPageChange(nextPage: number): void {
    void this.store.loadEngines({ page: nextPage });
  }

  protected onViewEngine(engineKey: string): void {
    void this.router.navigate(['/engines', engineKey]);
  }

  protected onEditEngine(engineKey: string): void {
    void this.router.navigate(['/engines', engineKey, 'edit']);
  }
}
