import {
  AfterViewInit,
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  ElementRef,
  inject,
  input,
  output,
  signal,
  viewChild,
} from '@angular/core';
import { DmnEditorLoaderService, StandaloneDmnEditorHandle } from '../../data/dmn-editor-loader.service';

@Component({
  selector: 'app-dmn-visual-editor-host',
  standalone: true,
  imports: [],
  templateUrl: './dmn-visual-editor-host.component.html',
  styleUrl: './dmn-visual-editor-host.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DmnVisualEditorHostComponent implements AfterViewInit {
  readonly initialXml = input.required<string>();
  readonly readOnly = input(false);
  readonly contentChanged = output<string>();
  readonly loadError = output<string>();

  private readonly loader = inject(DmnEditorLoaderService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly containerRef = viewChild<ElementRef<HTMLDivElement>>('editorContainer');

  protected readonly initializing = signal(true);
  protected readonly failedMessage = signal<string | null>(null);

  private handle: StandaloneDmnEditorHandle | null = null;
  private changeCallback: ((isDirty: boolean) => void) | null = null;
  private destroyed = false;

  constructor() {
    this.destroyRef.onDestroy(() => {
      this.destroyed = true;
      this.disposeHandle();
    });
  }

  ngAfterViewInit(): void {
    void this.mountEditor();
  }

  private static readonly READ_TIMEOUT_MS = 1500;

  async readLatestXml(): Promise<string | null> {
    if (!this.handle) {
      return null;
    }
    let timer: ReturnType<typeof setTimeout> | undefined;
    try {
      return await Promise.race([
        this.handle.getContent(),
        new Promise<null>((resolve) => {
          timer = setTimeout(() => resolve(null), DmnVisualEditorHostComponent.READ_TIMEOUT_MS);
        }),
      ]);
    } catch {
      return null;
    } finally {
      if (timer !== undefined) {
        clearTimeout(timer);
      }
    }
  }

  async syncExternalXml(xml: string): Promise<void> {
    if (!this.handle) {
      return;
    }
    try {
      await this.handle.setContent('model.dmn', xml);
    } catch {
      // Envelope standalone ainda pode estar concluindo boot inicial.
    }
  }

  markAsSaved(): void {
    this.handle?.markAsSaved();
  }

  private async mountEditor(): Promise<void> {
    const containerEl = this.containerRef()?.nativeElement;
    if (!containerEl || this.destroyed) {
      this.initializing.set(false);
      return;
    }

    this.initializing.set(true);
    this.failedMessage.set(null);

    try {
      const isReadOnly = this.readOnly();
      const api = await this.loader.openEditor({
        container: containerEl,
        initialXml: this.initialXml(),
        readOnly: isReadOnly,
        onError: () => {
          const msg = 'Não foi possível renderizar este XML no editor visual DMN. Utilize a aba Código XML (.dmn).';
          this.failedMessage.set(msg);
          this.loadError.emit(msg);
        },
      });

      if (this.destroyed) {
        api.close();
        return;
      }

      this.handle = api;
      if (!isReadOnly) {
        this.changeCallback = api.subscribeToContentChanges(async (isDirty: boolean) => {
          if (!isDirty) {
            return;
          }
          if (!this.destroyed && this.handle) {
            const latest = await this.handle.getContent();
            this.contentChanged.emit(latest);
          }
        });
      }
    } catch (error: unknown) {
      const msg =
        error instanceof Error
          ? error.message
          : 'Erro inesperado ao carregar editor visual DMN sob demanda.';
      this.failedMessage.set(msg);
      this.loadError.emit(msg);
    } finally {
      this.initializing.set(false);
    }
  }

  private disposeHandle(): void {
    if (this.handle) {
      if (this.changeCallback) {
        this.handle.unsubscribeToContentChanges(this.changeCallback);
        this.changeCallback = null;
      }
      this.handle.close();
      this.handle = null;
    }
  }
}
