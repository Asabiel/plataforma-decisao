import { ChangeDetectionStrategy, Component, OnInit, inject, input, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { VersionDiffViewerComponent } from '../../../../shared/ui/version-diff-viewer/version-diff-viewer.component';
import { KieVersionsApiService } from '../../../kie-engines/data/kie-versions-api.service';
import { KieDmnDiffResponse } from '../../../kie-engines/models/kie-dmn-version.model';
import { VersionsApiService } from '../../data/versions-api.service';
import { NativeVersionDiffResponse } from '../../models/version.model';

@Component({
  selector: 'app-version-diff-page',
  standalone: true,
  imports: [CommonModule, RouterLink, VersionDiffViewerComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="page-head">
      <a [routerLink]="isKie() ? ['/kie-engines', engineKey(), 'versions'] : ['/engines', engineKey(), 'versions']">
        &larr; Voltar para histórico de {{ engineKey() }}
      </a>
      <h1>Comparação de Versões</h1>
    </section>

    @if (loading()) {
      <p>Calculando diff estrutural...</p>
    } @else if (error(); as err) {
      <div class="alert alert--error" role="alert">{{ err }}</div>
    } @else {
      <app-version-diff-viewer [nativeDiff]="nativeDiff()" [kieDiff]="kieDiff()" />
    }
  `,
  styles: [`
    .page-head { margin-bottom: 1rem; }
    .alert--error { padding: 0.75rem; background: #fef2f2; color: #991b1b; border: 1px solid #fecaca; border-radius: 6px; }
  `],
})
export class VersionDiffPageComponent implements OnInit {
  readonly engineKey = input.required<string>();
  private readonly route = inject(ActivatedRoute);
  private readonly versionsApi = inject(VersionsApiService);
  private readonly kieVersionsApi = inject(KieVersionsApiService);

  readonly isKie = signal(false);
  readonly loading = signal(true);
  readonly error = signal<string | null>(null);
  readonly nativeDiff = signal<NativeVersionDiffResponse | null>(null);
  readonly kieDiff = signal<KieDmnDiffResponse | null>(null);

  async ngOnInit(): Promise<void> {
    const kie = this.route.snapshot.data['engineType'] === 'APACHE_KIE_DMN';
    this.isKie.set(kie);
    const from = this.route.snapshot.queryParamMap.get('from') ?? '1';
    const to = this.route.snapshot.queryParamMap.get('to') ?? 'DRAFT';
    try {
      if (kie) {
        this.kieDiff.set(await firstValueFrom(this.kieVersionsApi.getDiff(this.engineKey(), from, to)));
      } else {
        this.nativeDiff.set(await firstValueFrom(this.versionsApi.getDiff(this.engineKey(), from, to)));
      }
    } catch (err) {
      const msg = (err as { error?: { detail?: string }; message?: string })?.error?.detail
        ?? (err as { message?: string })?.message
        ?? 'Falha ao calcular diff entre versões.';
      this.error.set(msg);
    } finally {
      this.loading.set(false);
    }
  }
}
