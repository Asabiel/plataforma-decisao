import { httpResource } from '@angular/common/http';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { toSignal } from '@angular/core/rxjs-interop';
import { TenantContextService } from '../../core/tenant/tenant-context.service';
import { DatePipe, DecimalPipe } from '@angular/common';

import { ChangeDetectionStrategy, Component, inject, computed, LOCALE_ID } from '@angular/core';
import { TopologyEngineType } from '../topology/models/topology.model';
interface DemoMotor {
  async: boolean;
  engineKey: string;
  engineType: TopologyEngineType;
  sent: number;
  received: number;
  errors: number;
  invalid: number;
  duplicates: number;
  pending: number;
  missing: number;
  p95Ms: number | null;
  p99Ms: number | null;
}

interface DemoRun {
  runId: string;
  closed: boolean;
  updatedAt?: string;
  motors: DemoMotor[];
}

@Component({
  selector: 'app-run',
  imports: [DatePipe, DecimalPipe, RouterLink],
  providers: [{ provide: LOCALE_ID, useValue: 'pt-BR' }],
  templateUrl: './run.html',
  styleUrl: './run.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class RunComponent {
  private readonly tenant = inject(TenantContextService);
  private readonly params = toSignal(inject(ActivatedRoute).queryParamMap);
  protected readonly runId = computed(() => {
    const id = this.params()?.get('rodada');
    return id && /^\d{8}-\d{6}$/.test(id) && this.tenant.activeTenantId() === 'default' ? id : null;
  });
  protected readonly demo = httpResource<DemoRun>(() =>
    this.runId() ? '/demo/' + this.runId() : undefined,
  );
  protected readonly run = computed(() => {
    if (!this.demo.hasValue()) return null;
    const value = this.demo.value();
    return value.runId === this.runId() ? value : null;
  });
  private readonly router = inject(Router);
  protected readonly channel = computed(() => {
    const value = this.params()?.get('canal');
    return value === 'HTTP' || value === 'Kafka' ? value : 'Todos';
  });
  protected choose(channel: string) {
    void this.router.navigate([], {
      queryParamsHandling: 'merge',
      replaceUrl: true,
      queryParams: { canal: channel === 'Todos' ? null : channel },
    });
  }
  protected readonly motors = computed(() =>
    (this.run()?.motors ?? [])
      .filter((m) => this.channel() === 'Todos' || (m.async ? 'Kafka' : 'HTTP') === this.channel())
      .sort((a, b) => (b.p95Ms ?? -1) - (a.p95Ms ?? -1)),
  );
  protected readonly metrics = computed(() => new Map(this.motors().map((m) => [this.key(m), m])));
  protected readonly totals = computed(() => {
    let sent = 0,
      received = 0,
      failures = 0,
      pending = 0,
      duplicates = 0;
    for (const motor of this.metrics().values()) {
      sent += motor.sent;
      received += motor.received;
      failures += motor.errors + motor.invalid + motor.missing;
      pending += motor.pending;
      duplicates += motor.duplicates;
    }
    return { sent, received, failures, pending, duplicates };
  });

  protected key(m: DemoMotor) {
    return m.engineType + ':' + m.engineKey;
  }
  refresh() {
    if (this.runId() && !this.run()?.closed) this.demo.reload();
  }
}
