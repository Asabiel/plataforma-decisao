import { ChangeDetectionStrategy, Component, signal } from '@angular/core';
import { RouterLink } from '@angular/router';

interface Report {
  context: string;
  run: string;
  passed: boolean;
  targets: {
    module: string;
    key: string;
    replicas: { pod: string; node: string; ms: number }[];
    phases: { name: string; samples: number; errors: number }[];
  }[];
}
function text(value: unknown) {
  return typeof value === 'string' && value.trim().length > 0;
}
function count(value: number) {
  return Number.isSafeInteger(value) && value >= 0;
}

export function parseReport(raw: string): Report {
  const data: Report = JSON.parse(raw);
  if (
    !text(data?.run) ||
    !text(data.context) ||
    typeof data.passed !== 'boolean' ||
    !Array.isArray(data.targets) ||
    !data.targets.length ||
    !data.targets.every(
      (t) =>
        text(t?.module) &&
        text(t.key) &&
        Array.isArray(t.replicas) &&
        t.replicas.length &&
        t.replicas.every((r) => text(r?.pod) && text(r.node) && Number.isFinite(r.ms) && r.ms >= 0) &&
        Array.isArray(t.phases) &&
        t.phases.length &&
        t.phases.every(
          (p) => text(p?.name) && count(p.samples) && count(p.errors) && p.errors <= p.samples,
        ),
    )
  )
    throw new Error('Formato incompatível');
  return data;
}

@Component({
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <header class="page-header">
      <div>
        <h1>Evidências</h1>
        <p>Resultados de ensaios de continuidade no Kubernetes</p>
      </div>
      <a class="btn btn--secondary" routerLink="/continuity" queryParamsHandling="preserve"
        >Ver réplicas atuais</a
      >
    </header>
    <section class="card">
      <h2>Consultar ensaio</h2>
      <p>
        Abra o arquivo <code>continuidade.json</code> gerado pelo ensaio Kind. A leitura é local e o
        relatório é descartado ao sair da página.
      </p>
      <label
        >Relatório JSON (até 2 MB)
        <input type="file" accept=".json,application/json" (change)="read($event)"
      /></label>
      @if (error()) {
        <p role="alert">Arquivo inválido. Confira o formato e o tamanho do relatório.</p>
      }
    </section>
    @if (report(); as data) {
      <h2 class="result">{{ data.run }} · {{ data.context }}</h2>
      <p>Resultado informado pelo arquivo · {{ data.passed ? 'Aprovado' : 'Reprovado' }}</p>
      @for (target of data.targets; track $index) {
        <article class="card">
          <h2>{{ target.key }}</h2>
          <p>{{ target.module }}</p>
          <div class="data-table-wrap">
            <table class="data-table">
              <thead>
                <tr>
                  <th>Réplica</th>
                  <th>Nó</th>
                  <th>Propagação</th>
                </tr>
              </thead>
              <tbody>
                @for (r of target.replicas; track $index) {
                  <tr>
                    <td>{{ r.pod }}</td>
                    <td>{{ r.node }}</td>
                    <td>{{ r.ms }} ms</td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
          @for (p of target.phases; track $index) {
            <p>
              <strong>{{ p.name }}</strong> · {{ p.samples }} avaliações · {{ p.errors }} erros
            </p>
          }
        </article>
      }
    }
  `,
  styles: `
    .result,
    article {
      margin-top: 22px;
    }
    label {
      display: grid;
      gap: 8px;
      font-weight: 600;
    }
    input {
      width: fit-content;
    }
    p {
      color: var(--color-text-muted);
    }
    [role='alert'] {
      color: var(--color-danger);
    }
  `,
})
export class EvidencePage {
  readonly report = signal<Report | null>(null);
  readonly error = signal(false);
  private request = 0;
  async read(event: Event) {
    const id = ++this.request;
    this.report.set(null);
    this.error.set(false);
    const file = (event.target as HTMLInputElement).files?.[0];
    if (!file) return;
    try {
      if (file.size > 2_000_000) throw new Error();
      const result = parseReport(await file.text());
      if (id === this.request) this.report.set(result);
    } catch {
      if (id === this.request) this.error.set(true);
    }
  }
}
