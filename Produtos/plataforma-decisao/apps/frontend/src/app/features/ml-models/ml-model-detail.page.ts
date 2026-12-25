import { ChangeDetectionStrategy, Component, OnInit, inject, input } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ProblemDetailAlertComponent } from '../../shared/ui/problem-detail-alert/problem-detail-alert.component';
import { MlModelsStore } from './ml-models.store';

@Component({
  selector: 'app-ml-model-detail-page',
  standalone: true,
  imports: [FormsModule, RouterLink, ProblemDetailAlertComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <p><a routerLink="/ml-models">← Voltar para Modelos ML</a></p>
    <h1>{{ store.selectedModel()?.name || modelKey() }}</h1>

    @if (store.error(); as err) {
      <app-problem-detail-alert [problem]="err" />
    }

    <form class="card" (ngSubmit)="onUpload()" style="margin-bottom: 1.5rem; padding: 1rem;">
      <h2>Nova Versão (máx. 50 MB)</h2>
      <div style="display:flex; gap:0.75rem; flex-wrap:wrap; align-items:center;">
        <input type="file" (change)="onFileSelected($event)" />
        <input name="releaseNotes" [(ngModel)]="releaseNotes" placeholder="Notas da versão" />
        <button type="submit" class="btn btn--primary" [disabled]="!selectedFile || store.loading()">Enviar Versão</button>
      </div>
    </form>

    <table class="data-table">
      <thead>
        <tr>
          <th>Versão</th>
          <th>Algoritmo</th>
          <th>Checksum SHA-256</th>
          <th>Tamanho (bytes)</th>
          <th>Inputs</th>
          <th>Outputs</th>
        </tr>
      </thead>
      <tbody>
        @for (v of store.versions(); track v.versionNumber) {
          <tr>
            <td>v{{ v.versionNumber }}</td>
            <td>{{ v.algorithmName }}</td>
            <td><code>{{ v.checksumSha256.slice(0, 16) }}…</code></td>
            <td>{{ v.sizeBytes }}</td>
            <td>{{ v.inputSchema.length }}</td>
            <td>{{ v.outputSchema.length }}</td>
          </tr>
        }
      </tbody>
    </table>
  `,
})
export class MlModelDetailPage implements OnInit {
  readonly modelKey = input.required<string>();
  protected readonly store = inject(MlModelsStore);
  protected releaseNotes = '';
  protected selectedFile: File | null = null;

  ngOnInit(): void {
    void this.store.loadDetail(this.modelKey());
  }

  protected onFileSelected(event: Event): void {
    const inputEl = event.target as HTMLInputElement;
    this.selectedFile = inputEl.files?.[0] ?? null;
  }

  protected async onUpload(): Promise<void> {
    if (!this.selectedFile) {
      return;
    }
    const uploaded = await this.store.uploadVersion(this.modelKey(), this.selectedFile, this.releaseNotes);
    if (uploaded) {
      this.releaseNotes = '';
      this.selectedFile = null;
    }
  }
}
