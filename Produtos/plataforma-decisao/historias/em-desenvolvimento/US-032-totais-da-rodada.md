---
id: US-032
epico: EP-010
titulo: "Acompanhar totais por rodada"
status: em-desenvolvimento
prioridade: alta
regras_negocio: [RN-017, RN-026]
adrs: [ADR-0004, ADR-0008]
atualizado_em: 2026-12-25
---
# US-032 — Acompanhar totais por rodada

## Camada 1 — Visão de negócio

Como engenheiro de plataforma (PER-02), quero conferir envios, decisões e falhas por motor durante e após a demo.

- CA-01 — seus totais começam do zero.
- CA-02 — há contagens por motor, erros e pendências independentes da janela móvel.

## Camada 2 — Refinamento técnico

Gravar JSON agregado e resumo Markdown por execução. Servir apenas o agregado local ao Portal da demo, sem payloads ou alterações no MongoDB. Manter os últimos 60 s no heartbeat. Usar contratos atuais. Preservar a operação fora da demo e a privacidade dos dados.

## Camada 3 — BDD e rastreabilidade

```gherkin
Funcionalidade: Acompanhar totais por rodada
  Cenário: CT-01 — CA-01
    Dado duas execuções distintas
    Quando abre a segunda
    Então seus totais começam do zero
  Cenário: CT-02 — CA-02
    Dado uma rodada com falhas
    Quando o relatório termina
    Então há contagens por motor, erros e pendências independentes da janela móvel
```

| Regras | Critério | Cenário | Verificação |
| --- | --- | --- | --- |
| RN-017, RN-026 | CA-01 | CT-01 | Demo local |
| RN-017, RN-026 | CA-02 | CT-02 | Demo local |

## Camada 4 — Evidências

A integração `20261225-234021` conciliou 5.924 envios nos quatro motores. A consulta à rodada continuou exibindo 5.924 decisões depois que a janela dos últimos 60 segundos chegou a zero. O encerramento aguardou a resposta do usuário, que escolheu parar. O script terminou com `ALL_PORTS_FREE`.
