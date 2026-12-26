---
id: US-033
epico: EP-010
titulo: "Medir continuidade e propagação"
status: em-desenvolvimento
prioridade: alta
regras_negocio: [RN-018, RN-008]
adrs: [ADR-0004, ADR-0008]
atualizado_em: 2026-12-25
---
# US-033 — Medir continuidade e propagação

## Camada 1 — Visão de negócio

Como engenheiro de plataforma (PER-02), quero verificar isolamento e propagação durante a operação.

- CA-01 — cada réplica deve ativá-la em menos de 5 s.
- CA-02 — o ensaio falha e registra a fase.

## Camada 2 — Refinamento técnico

Em namespace descartável do Kind, publicar pela API de controle, observar a versão em cada réplica, avaliar via Service durante rolling update e indisponibilidade da gestão. Guardar relatório local. Usar contratos atuais. Preservar a operação fora da demo e a privacidade dos dados.

## Camada 3 — BDD e rastreabilidade

```gherkin
Funcionalidade: Medir continuidade e propagação
  Cenário: CT-01 — CA-01
    Dado réplicas em nós distintos
    Quando uma nova versão é publicada
    Então cada réplica deve ativá-la em menos de 5 s
  Cenário: CT-02 — CA-02
    Dado tráfego durante troca e interrupção do controle
    Quando ocorre falha ou faltam amostras
    Então o ensaio falha e registra a fase
```

| Regras | Critério | Cenário | Verificação |
| --- | --- | --- | --- |
| RN-018, RN-008 | CA-01 | CT-01 | Kind |
| RN-018, RN-008 | CA-02 | CT-02 | Kind |

## Camada 4 — Evidências

O [ensaio em Kind](../../docs/continuidade-kind.md) `pd-ha-1fc2caa7` registrou ativações em 481, 491, 523 e 497 ms. Foram 301 avaliações durante rolling updates e 78 durante a indisponibilidade do controle. Nenhum erro nas 379 amostras. Os validadores de configuração dos dois satélites passaram com os avisos de endereços de exemplo.
