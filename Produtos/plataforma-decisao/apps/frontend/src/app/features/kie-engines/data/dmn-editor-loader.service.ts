import { DOCUMENT } from '@angular/common';
import { Injectable, inject } from '@angular/core';

export interface StandaloneDmnEditorHandle {
  getContent(): Promise<string>;
  setContent(normalizedPosixPathRelativeToTheWorkspaceRoot: string, content: string): Promise<void>;
  subscribeToContentChanges(callback: (isDirty: boolean) => void): (isDirty: boolean) => void;
  unsubscribeToContentChanges(callback: (isDirty: boolean) => void): void;
  markAsSaved(): void;
  close(): void;
}

export interface StandaloneDmnEditorGlobal {
  open(args: {
    container: Element;
    initialContent: Promise<string>;
    initialFileNormalizedPosixPathRelativeToTheWorkspaceRoot?: string;
    readOnly?: boolean;
    onError?: () => unknown;
    locale?: string;
  }): StandaloneDmnEditorHandle;
}

interface DmnEditorWindow extends Window {
  DmnEditor?: StandaloneDmnEditorGlobal;
}

@Injectable({ providedIn: 'root' })
export class DmnEditorLoaderService {
  static readonly SCRIPT_SRC = '/assets/dmn-editor/index.js';

  private readonly document = inject(DOCUMENT);
  private pendingLoad: Promise<StandaloneDmnEditorGlobal> | null = null;

  async openEditor(options: {
    container: Element;
    initialXml: string;
    readOnly?: boolean;
    onError?: () => unknown;
  }): Promise<StandaloneDmnEditorHandle> {
    const dmnEditor = await this.loadScriptOnce();
    return dmnEditor.open({
      container: options.container,
      initialContent: Promise.resolve(options.initialXml),
      initialFileNormalizedPosixPathRelativeToTheWorkspaceRoot: 'model.dmn',
      readOnly: options.readOnly ?? false,
      onError: options.onError,
      locale: 'en',
    });
  }

  private loadScriptOnce(): Promise<StandaloneDmnEditorGlobal> {
    const win = this.document.defaultView as DmnEditorWindow | null;
    if (win?.DmnEditor) {
      return Promise.resolve(win.DmnEditor);
    }
    if (this.pendingLoad) {
      return this.pendingLoad;
    }

    this.pendingLoad = new Promise<StandaloneDmnEditorGlobal>((resolve, reject) => {
      const existing = this.document.querySelector('script[data-kie-dmn-editor="true"]') as HTMLScriptElement | null;
      if (existing) {
        existing.addEventListener('load', () => this.resolveFromWindow(resolve, reject), { once: true });
        existing.addEventListener('error', () => this.failLoad(reject), { once: true });
        return;
      }

      const script = this.document.createElement('script');
      script.src = DmnEditorLoaderService.SCRIPT_SRC;
      script.async = true;
      script.dataset['kieDmnEditor'] = 'true';
      script.addEventListener('load', () => this.resolveFromWindow(resolve, reject), { once: true });
      script.addEventListener('error', () => this.failLoad(reject), { once: true });
      this.document.head.appendChild(script);
    });

    return this.pendingLoad;
  }

  private resolveFromWindow(
    resolve: (value: StandaloneDmnEditorGlobal) => void,
    reject: (reason: Error) => void
  ): void {
    const win = this.document.defaultView as DmnEditorWindow | null;
    if (win?.DmnEditor) {
      resolve(win.DmnEditor);
    } else {
      this.pendingLoad = null;
      reject(new Error('Objeto global DmnEditor não foi exposto após carregamento sob demanda.'));
    }
  }

  private failLoad(reject: (reason: Error) => void): void {
    this.pendingLoad = null;
    reject(new Error('Falha ao carregar o bundle lazy do editor visual DMN (@kie-tools/dmn-editor-standalone).'));
  }
}
