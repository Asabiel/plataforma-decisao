import { DatePipe, DecimalPipe } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  effect,
  inject,
  input,
  signal,
  untracked,
  viewChild,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { ProblemDetailAlertComponent } from '../../../../shared/ui/problem-detail-alert/problem-detail-alert.component';
import {
  StaticAnalysisPanelComponent,
  StaticAnalysisReportResponse,
} from '../../../../shared/ui/static-analysis-panel/static-analysis-panel.component';
import { KieDmnDraftApiService } from '../../data/kie-dmn-draft-api.service';
import { KieDmnDraftStore } from '../../data/kie-dmn-draft.store';
import {
  KIE_DMN_MAX_BYTES,
  buildStarterDmnXml,
  getUtf8ByteLength,
} from '../../models/kie-dmn-draft.model';
import { DmnVisualEditorHostComponent } from '../../ui/dmn-visual-editor-host/dmn-visual-editor-host.component';
import { AiDraftSuggestion } from '../../../ai-assistant/ai-assistant-api.service';
import { AiDraftDrawerComponent } from '../../../ai-assistant/ai-draft-drawer.component';

type EditorTab = 'visual' | 'xml';

@Component({
  selector: 'app-kie-dmn-editor-page',
  standalone: true,
  imports: [
    DatePipe,
    DecimalPipe,
    FormsModule,
    RouterLink,
    ProblemDetailAlertComponent,
    StaticAnalysisPanelComponent,
    DmnVisualEditorHostComponent,
    AiDraftDrawerComponent,
  ],
  templateUrl: './kie-dmn-editor.page.html',
  styleUrl: './kie-dmn-editor.page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class KieDmnEditorPageComponent {
  readonly engineKey = input<string>();

  protected readonly store = inject(KieDmnDraftStore);
  private readonly draftApi = inject(KieDmnDraftApiService);
  private readonly visualHost = viewChild(DmnVisualEditorHostComponent);

  protected readonly analyzing = signal(false);
  protected readonly analysisReport = signal<StaticAnalysisReportResponse | null>(null);
  protected readonly showAiDrawer = signal(false);

  protected async onApplyAiDraft(suggestion: AiDraftSuggestion): Promise<void> {
    const xml = suggestion.suggestedDmnXml;
    if (!xml || xml.trim().length === 0) {
      return;
    }
    this.xmlContent.set(xml);
    this.editorInitialized.set(true);
    this.saveFeedback.set('Rascunho DMN sugerido pela IA aplicado localmente. Revise e clique em Salvar rascunho.');
    if (this.activeTab() === 'visual' && this.visualHost()) {
      await this.visualHost()?.syncExternalXml(xml);
    }
    this.showAiDrawer.set(false);
  }

  protected async onAnalyzeDraft(): Promise<void> {
    const key = this.engineKey();
    if (!key) {
      return;
    }
    this.analyzing.set(true);
    try {
      const xml = this.xmlContent().trim() || null;
      this.analysisReport.set(await firstValueFrom(this.draftApi.analyzeDraft(key, xml)));
    } finally {
      this.analyzing.set(false);
    }
  }

  protected readonly maxBytes = KIE_DMN_MAX_BYTES;
  protected readonly activeTab = signal<EditorTab>('visual');
  protected readonly xmlContent = signal('');
  protected readonly editorInitialized = signal(false);
  protected readonly saveFeedback = signal<string | null>(null);
  protected readonly currentBytes = computed(() => getUtf8ByteLength(this.xmlContent()));
  protected readonly currentKb = computed(() => this.currentBytes() / 1024);

  constructor() {
    effect(() => {
      const key = this.engineKey();
      untracked(() => {
        this.saveFeedback.set(null);
        this.editorInitialized.set(false);
        this.xmlContent.set('');
        this.activeTab.set('visual');
        this.store.clearError();

        if (key) {
          void this.loadInitialData(key);
        }
      });
    });
  }

  protected async onStartStarterModel(): Promise<void> {
    const engine = this.store.engine();
    if (!engine) {
      return;
    }
    this.store.clearError();
    this.saveFeedback.set(null);
    const starterXml = buildStarterDmnXml(engine.engineKey, engine.modelNamespace, engine.modelName);
    this.xmlContent.set(starterXml);
    this.editorInitialized.set(true);
    this.activeTab.set('visual');
  }

  protected async onSelectTab(tab: EditorTab): Promise<void> {
    if (this.activeTab() === tab) {
      return;
    }
    if (this.activeTab() === 'visual') {
      const latest = await this.visualHost()?.readLatestXml();
      if (latest && latest.trim().length > 0) {
        this.xmlContent.set(latest);
      }
    }
    this.activeTab.set(tab);
    if (tab === 'visual' && this.visualHost()) {
      await this.visualHost()?.syncExternalXml(this.xmlContent());
    }
  }

  protected onVisualContentChanged(nextXml: string): void {
    if (nextXml === this.xmlContent()) {
      return;
    }
    this.xmlContent.set(nextXml);
    this.saveFeedback.set(null);
  }

  protected onVisualEditorError(message: string): void {
    this.store.setClientError({
      type: 'https://api.plataforma-decisao.local/errors/dmn-visual-editor',
      title: 'Aviso no editor visual DMN',
      status: 400,
      detail: message,
    });
  }

  protected onXmlTextareaChange(nextXml: string): void {
    this.xmlContent.set(nextXml);
    this.saveFeedback.set(null);
  }

  protected async onFileSelected(event: Event): Promise<void> {
    const inputEl = event.target as HTMLInputElement;
    const file = inputEl.files?.[0];
    inputEl.value = '';
    if (!file) {
      return;
    }

    this.store.clearError();
    this.saveFeedback.set(null);

    if (file.size > KIE_DMN_MAX_BYTES) {
      this.store.setClientError({
        type: 'https://api.plataforma-decisao.local/errors/dmn-payload-too-large',
        title: 'Arquivo DMN acima do limite permitido',
        status: 400,
        detail: `O arquivo '${file.name}' (${file.size} bytes) excede o limite máximo de 512 KB (RN-014). O conteúdo atual foi preservado.`,
        code: 'DMN_PAYLOAD_TOO_LARGE',
        errors: [{ field: 'dmnXml', message: 'Tamanho máximo permitido: 524.288 bytes (512 KB).' }],
      });
      return;
    }

    const importedText = await file.text();
    const bytes = getUtf8ByteLength(importedText);
    if (bytes > KIE_DMN_MAX_BYTES) {
      this.store.setClientError({
        type: 'https://api.plataforma-decisao.local/errors/dmn-payload-too-large',
        title: 'Arquivo DMN acima do limite permitido',
        status: 400,
        detail: `O arquivo '${file.name}' excede 512 KB (RN-014).`,
        code: 'DMN_PAYLOAD_TOO_LARGE',
      });
      return;
    }

    this.xmlContent.set(importedText);
    this.editorInitialized.set(true);
    this.saveFeedback.set(`Arquivo '${file.name}' importado para edição. Clique em Salvar rascunho para validar e persistir.`);

    if (this.activeTab() === 'visual' && this.visualHost()) {
      await this.visualHost()?.syncExternalXml(importedText);
    }
  }

  protected async onExportDmn(): Promise<void> {
    const key = this.engineKey() ?? 'modelo-dmn';
    const xml = await this.resolveCurrentXml();
    const blob = new Blob([xml], { type: 'application/xml;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = `${key}.dmn`;
    link.click();
    URL.revokeObjectURL(url);
  }

  protected async onSaveDraft(): Promise<void> {
    const key = this.engineKey();
    if (!key) {
      return;
    }

    this.store.clearError();
    this.saveFeedback.set(null);

    const xml = await this.resolveCurrentXml();
    this.xmlContent.set(xml);

    const bytes = getUtf8ByteLength(xml);
    if (bytes > KIE_DMN_MAX_BYTES) {
      this.store.setClientError({
        type: 'https://api.plataforma-decisao.local/errors/dmn-payload-too-large',
        title: 'Payload DMN acima do limite permitido',
        status: 400,
        detail: `Modelo DMN (${bytes} bytes) excede o limite de 524.288 bytes (512 KB) (RN-014).`,
        code: 'DMN_PAYLOAD_TOO_LARGE',
        errors: [{ field: 'dmnXml', message: 'Reduza o modelo para até 512 KB.' }],
      });
      return;
    }

    const saved = await this.store.saveDraft(key, {
      dmnXml: xml,
      version: this.store.draft()?.version ?? null,
    });

    if (saved) {
      this.xmlContent.set(saved.dmnXml);
      this.visualHost()?.markAsSaved();
      this.saveFeedback.set(`Rascunho DMN salvo com sucesso na versão ${saved.version}.`);
    }
  }

  private async resolveCurrentXml(): Promise<string> {
    if (this.activeTab() === 'visual') {
      const fromVisual = await this.visualHost()?.readLatestXml();
      if (fromVisual && fromVisual.trim().length > 0) {
        return fromVisual;
      }
    }
    return this.xmlContent();
  }

  private async loadInitialData(engineKey: string): Promise<void> {
    await this.store.loadContext(engineKey);
    const existing = this.store.draft();
    if (existing) {
      this.xmlContent.set(existing.dmnXml);
      this.editorInitialized.set(true);
    }
  }
}
