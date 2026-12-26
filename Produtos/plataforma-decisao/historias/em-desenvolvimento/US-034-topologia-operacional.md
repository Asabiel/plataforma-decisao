---
id: US-034
epico: EP-010
titulo: "Investigar incidentes na Topologia"
status: em-desenvolvimento
prioridade: alta
regras_negocio: [RN-016, RN-017]
adrs: [ADR-0004, ADR-0008]
atualizado_em: 2026-12-25
---
# US-034 — Investigar incidentes na Topologia

## Camada 1 — Visão de negócio

Como engenheiro de plataforma (PER-02), quero localizar instâncias com problema e comparar motores.

- CA-01 — ela conta uma vez e o detalhe indica ambos os estados.
- CA-02 — o estado fica associado ao tipo e à chave e os filtros podem ser limpos.

## Camada 2 — Refinamento técnico

Reaproveitar GET /api/v1/topology. Resumo com quatro indicadores, tabela expansível por tipo e chave, detalhes, filtros e atualização automática. Usar semântica de botão e teclado. Usar contratos atuais. Preservar a operação fora da demo e a privacidade dos dados.

## Camada 3 — BDD e rastreabilidade

```gherkin
Funcionalidade: Investigar incidentes na Topologia
  Cenário: CT-01 — CA-01
    Dado uma instância offline e defasada
    Quando seleciono problemas
    Então ela conta uma vez e o detalhe indica ambos os estados
  Cenário: CT-02 — CA-02
    Dado motores homônimos
    Quando expando e atualizo a lista
    Então o estado fica associado ao tipo e à chave e os filtros podem ser limpos
```

| Regras | Critério | Cenário | Verificação |
| --- | --- | --- | --- |
| RN-016, RN-017 | CA-01 | CT-01 | Vitest e Playwright |
| RN-016, RN-017 | CA-02 | CT-02 | Vitest e Playwright |

## Camada 4 — Evidências

O build do Angular gerou 318,30 kB iniciais. Os 204 testes unitários e os 19 testes Playwright passaram. A suíte Playwright executou com mocks, com avisos de conexão em chamadas auxiliares de autenticação e aprovações. Na demo local foram conferidos os resultados reais no Chromium nas larguras 390 e 1440 px.

O relatório local do Stryker para Topologia e layout registrou 70,39% (162 mutantes eliminados, 2 timeouts, 54 sobreviventes, 15 sem cobertura e 69 erros de compilação excluídos). A meta de 75% segue pendente. Priorizar os testes da página de Topologia e da store, que concentram 49 dos 69 casos sobreviventes ou sem cobertura.
