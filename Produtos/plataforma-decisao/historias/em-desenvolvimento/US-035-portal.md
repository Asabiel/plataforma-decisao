---
id: US-035
epico: EP-011
titulo: Portal por tarefa
status: em-desenvolvimento
prioridade: alta
regras_negocio: [RN-013, RN-016, RN-017, RN-018]
atualizado_em: 2026-12-26
---
# US-035 — Portal por tarefa

## Camada 1 — Negócio

Como operador, quero identificar o motor a investigar na entrada do Portal e acessar as áreas de autoria, governança e administração sem perder a orientação.

- CA-01 — Preservar URLs e separar nativos de DMN em navegação comum, com tenant visível e uso por teclado e celular.
- CA-02 — Exibir a janela real por motor, priorizar incidentes, manter última leitura identificada em falha e comparar resultados de rodada por canal.
- CA-03 — Consultar evidências de continuidade sem confundir ensaio com saúde atual.

## Camada 2 — Técnica

Angular standalone, Signals, OnPush, rotas sob demanda, estilos compartilhados e foco visível. GET /api/v1/topology e /demo/{rodada} existentes. Ler relatórios JSON localmente sem envio ou persistência. Nenhuma alteração REST, Kafka, MongoDB, autorização ou infraestrutura. Validar de 320 a 1440 px.

## Camada 3 — BDD e rastreabilidade

```gherkin
Funcionalidade: Portal por tarefa
  Cenário: CT-01
    Dado o Portal em 320 px
    Quando abro o menu e pressiono Escape
    Então o foco retorna ao acionador e os acessos aos catálogos permanecem distintos
  Cenário: CT-02
    Dada uma rodada com HTTP e Kafka
    Quando seleciono Kafka
    Então vejo somente os resultados desse canal e posso investigar o motor
  Cenário: CT-03
    Dada uma leitura de topologia
    Quando falha a atualização
    Então a leitura anterior é identificada como desatualizada
  Cenário: CT-04
    Dado um relatório de continuidade inválido
    Quando tento abri-lo
    Então vejo um erro sem resultado fictício
```

| Regras | Critério | Cenário | Verificação |
| --- | --- | --- | --- |
| RN-013 | CA-01 | CT-01 | Playwright |
| RN-016, RN-017 | CA-02 | CT-02, CT-03 | Vitest e Playwright |
| RN-018 | CA-03 | CT-04 | Vitest e Playwright |

## Camada 4 — Evidências

O Stryker focado em Operação, Topologia, layout e contexto de tenant atingiu **78,13%** em 14 arquivos, acima da meta global de 75% para o recorte. Foram 493 mutações eliminadas, 118 sobreviventes, 20 sem cobertura e 155 com erro. Operação atingiu 90,21%, Topologia 75,17%, layout 67,92% e tenant 65,52%. Priorizar os sobreviventes do layout, do contexto de tenant e da página de Topologia (65%).

Comando usado em `apps/frontend` para reproduzir o recorte de mutação da lógica TypeScript

```powershell
npm.cmd run test:mutation -- --mutate "src/app/features/operations/**/*.ts,src/app/features/topology/**/*.ts,src/app/core/layout/layout-shell.component.ts,src/app/core/tenant/tenant-context.service.ts,!src/**/*.spec.ts" --reporters clear-text,html
```

Em 26/12/2026 o build de produção gerou 335,47 kB iniciais. Os 215 testes do Vitest e os 24 cenários Playwright com Chromium e APIs simuladas passaram.

- [CT-01 a CT-04 e troca de tenant](../../apps/frontend/e2e/portal.spec.ts) — 13 destinos em 320, 390, 768 e 1440 px, foco ao fechar o menu, manutenção do recorte Kafka, sinalização de falha de atualização, relatório inválido e isolamento da rodada.
- [Operação](../../apps/frontend/src/app/features/operations/operations.spec.ts) — prioridade, contagem de incidentes, canais e validação do relatório local.
- [Navegação](../../apps/frontend/src/app/core/layout/layout-shell.component.spec.ts) — seleção do grupo, links e tratamento de erro de armazenamento.

Os testes com mocks do Portal não iniciaram a demo. Em cenários antigos, o proxy registrou recusas de conexão em chamadas auxiliares de autenticação e aprovações com o backend desligado. A execução integrada com backend e os critérios completos de encerramento do vault continuam separados desta validação de interface.
