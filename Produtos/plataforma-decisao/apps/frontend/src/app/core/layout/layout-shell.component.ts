import { ChangeDetectionStrategy, Component, OnInit, inject } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from '../auth/auth.service';
import { TenantContextService } from '../tenant/tenant-context.service';
import { ChangeRequestsStore } from '../../features/approvals/data/change-requests.store';

@Component({
  selector: 'app-layout-shell',
  standalone: true,
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  templateUrl: './layout-shell.component.html',
  styleUrl: './layout-shell.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class LayoutShellComponent implements OnInit {
  protected readonly auth = inject(AuthService);
  protected readonly tenant = inject(TenantContextService);
  protected readonly changeRequests = inject(ChangeRequestsStore);

  ngOnInit(): void {
    void this.auth.initialize().then(() => this.changeRequests.refreshPendingCount());
  }

  protected onTenantChange(event: Event): void {
    const value = (event.target as HTMLSelectElement).value;
    this.tenant.setTenant(value);
  }
}
