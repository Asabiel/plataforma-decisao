import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
import { ProblemDetail } from '../../../core/models/problem-detail.model';

@Component({
  selector: 'app-problem-detail-alert',
  standalone: true,
  templateUrl: './problem-detail-alert.component.html',
  styleUrl: './problem-detail-alert.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ProblemDetailAlertComponent {
  readonly problem = input<ProblemDetail | null>(null);
  readonly dismissible = input(false);
  readonly dismissed = output<void>();

  protected onDismiss(): void {
    this.dismissed.emit();
  }
}
