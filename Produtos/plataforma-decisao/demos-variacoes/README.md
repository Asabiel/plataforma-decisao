# Demos de Conferência por Categoria de Funcionalidades

Esta pasta reúne demos executáveis ao vivo para **conferir, inspecionar no Portal Angular e validar automaticamente** os cenários do [Catálogo e Backlog de Cenários de Variação](../docs/catalogo-cenarios-variacao-funcionalidades.md).

## Demos Disponíveis

| Categoria | Cenários Cobertos | Motores / Portas | Orquestrador | Guia e Roteiro |
| :--- | :--- | :--- | :--- | :--- |
| **1 — Motores Nativos (`NATIVE`)** | `VAR-01.1`..`VAR-01.6` (`6/6`) | `demo-cat1-credito-nativo` (`:8081`), `demo-cat1-sem-fallback`, CP (`:8080`), Portal (`:4200`) | [executar-demo-categoria-1.ps1](./categoria-1-nativo/executar-demo-categoria-1.ps1) | [categoria-1-nativo/README.md](./categoria-1-nativo/README.md) |
| **2 — Motores Apache KIE DMN (`APACHE_KIE_DMN`)** | `VAR-02.1`..`VAR-02.5` (`5/5`) | `demo-cat2-coexistencia` (`:8081` + `:8091`), `demo-cat2-scorecard-dmn` (`:8092`), CP (`:8080`), Portal (`:4200`) | [executar-demo-categoria-2.ps1](./categoria-2-dmn/executar-demo-categoria-2.ps1) | [categoria-2-dmn/README.md](./categoria-2-dmn/README.md) |

## Modos de Execução (Padrão em Todas as Demos)

- **Interativo (padrão):** sobe a infraestrutura local (`MongoDB 8` + `Kafka 4.2.2 KRaft`), executa e verifica todos os cenários com geração de relatório/screenshots/vídeo, abre o Portal no navegador padrão e aguarda a escolha explícita entre **`parar`** e **`manter`**.
- **`-ManterNoAr`:** executa a demo e mantém todos os serviços ativos para conferência imediata sem aguardar prompt.
- **`-Regressao`:** executa sem abrir janela interativa do navegador, encerra os processos e o Docker Compose (sem `-v`) ao final e confirma `ALL_PORTS_FREE`.
- **`-RecompilarBackend`:** força `.\mvnw.cmd package -DskipTests` antes de subir os serviços.

## Evidências Geradas

Cada rodada grava uma pasta com timestamp em `Produtos/plataforma-decisao/evidencias-demo/` (ignorada no Git), contendo:
- `relatorio-demo-categoria-<N>.md` — tabela consolidada com status, HTTP/`ProblemDetail.code`, duração e link de conferência.
- `variacoes-categoria-<N>.json` — saída estruturada da execução.
- `*.png` — capturas das telas principais no Portal Angular.
- `navegacao-demo-categoria-<N>.webm` — vídeo da navegação Playwright em Chromium.
