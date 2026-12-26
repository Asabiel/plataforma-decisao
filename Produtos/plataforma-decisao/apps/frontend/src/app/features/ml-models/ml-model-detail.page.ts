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
      <div class="field-grid">
        <label>Arquivo do modelo <input type="file" (change)="onFileSelected($event)" /></label>
        <label>Notas da versão <input name="releaseNotes" [(ngModel)]="releaseNotes" placeholder="Notas da versão" /></label>
        <button type="submit" class="btn btn--primary" [disabled]="!selectedFile || store.loading()">Enviar Versão</button>
      </div>
    </form>

    @if (store.versions().length) {
    <div class="data-table-wrap panel-table"><table class="data-table responsive-table">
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
            <td data-label="Versão">v{{ v.versionNumber }}</td>
            <td data-label="Algoritmo">{{ v.algorithmName }}</td>
            <td data-label="Checksum SHA-256"><code>{{ v.checksumSha256.slice(0, 16) }}…</code></td>
            <td data-label="Tamanho (bytes)">{{ v.sizeBytes }}</td>
            <td data-label="Inputs">{{ v.inputSchema.length }}</td>
            <td data-label="Outputs">{{ v.outputSchema.length }}</td>
          </tr>
        }
      </tbody>
    </table></div>
    } @else if(store.loading()){
      <p role="status" class="state-box">Carregando…</p>
    } @else if(!store.error()){
      <p class="state-box">Nenhuma versão disponível para este modelo.</p>
    }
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
