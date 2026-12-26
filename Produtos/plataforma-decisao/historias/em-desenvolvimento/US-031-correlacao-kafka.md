---
id: US-031
epico: EP-010
titulo: "Medir a decisão assíncrona"
status: em-desenvolvimento
prioridade: alta
regras_negocio: [RN-026]
adrs: [ADR-0004, ADR-0008]
atualizado_em: 2026-12-25
---
# US-031 — Medir a decisão assíncrona

## Camada 1 — Visão de negócio

Como engenheiro de plataforma (PER-02), quero comparar envio e retorno Kafka sem bloquear a carga.

- CA-01 — a primeira resposta determina a latência.
- CA-02 — duplicatas e ausentes aparecem separados e eventos externos são ignorados.
- CA-03 — cada motor assíncrono da demo recebe cinco partições próprias por sentido, com cinco consumidores de entrada. Os motores HTTP e os tópicos comuns permanecem inalterados.

## Camada 2 — Refinamento técnico

Provisionar e validar os tópicos exclusivos antes de iniciar os runtimes. A concorrência é configurável apenas no listener de avaliação e mantém o padrão da fábrica fora do teste. Medir partições usadas na entrada e na resposta. Divergência de contagem deve impedir a carga sem apagar dados.

Observar o tópico de saída desde o offset final inicial. Correlacionar por motor, requestId e correlationId. Contabilizar p95 e p99 com relógio monotônico e preservar o tempo de publicação do JMeter. Usar contratos atuais. Preservar a operação fora da demo e a privacidade dos dados.

## Camada 3 — BDD e rastreabilidade

```gherkin
Funcionalidade: Medir a decisão assíncrona
  Cenário: CT-01 — CA-01
    Dado uma resposta válida da rodada
    Quando ela chega
    Então a primeira resposta determina a latência
  Cenário: CT-02 — CA-02
    Dado duplicata, chave externa ou ausência
    Quando termina a tolerância final
    Então duplicatas e ausentes aparecem separados e eventos externos são ignorados
  Cenário: CT-03 — CA-03
    Dado o ambiente Kafka local
    Quando executo a carga com cinco partições por motor assíncrono
    Então cada motor usa as cinco partições de entrada e de resposta e os totais conciliam
  Cenário: CT-04 — CA-03
    Dado um tópico da demo com contagem incompatível
    Quando valido o provisionamento
    Então a execução falha antes da carga e o tópico é preservado
```

| Regras | Critério | Cenário | Verificação |
| --- | --- | --- | --- |
| RN-026 | CA-01 | CT-01 | Integração Kafka |
| RN-026 | CA-02 | CT-02 | Integração Kafka |
| RN-026 | CA-03 | CT-03, CT-04 | JMeter e Kafka local |

## Camada 4 — Evidências

O teste executável `demo-4-motores/jmeter/DemoTrackerTest.java` passou com asserções Java habilitadas. Cobriu correlação, identificadores divergentes, duplicata, falha de envio, ausência, isolamento e percentis. A integração local de 30 s `20261225-234021` conciliou 1.506 resultados nativos e 1.525 DMN via Kafka. Foram observados 0 ausentes e 0 duplicados na janela de coleta.
