# Demo Reutilizável — 4 Motores em Carga Moderada (50 TPS cada / 200 TPS total)

Cenário pronto para demonstração ao vivo ou revalidação de desempenho, colocando **4 motores isolados no ar simultaneamente** e disparando carga **JMeter 5.6.3** (`50 TPS` por motor por padrão).

## Arquitetura do Cenário

| # | Categoria | Modo | `engineKey` (de `exemplos/`) | Porta Local | Canal de Carga JMeter |
| :-: | :--- | :--- | :--- | :-: | :--- |
| 1 | **Decision Table (`NATIVE`)** | **Síncrono** | `elegibilidade-credito-pf` | `:8081` | HTTP via `decision-gateway` (`POST :8088/api/v1/gateway/evaluate/NATIVE/elegibilidade-credito-pf`) |
| 2 | **Decision Table (`NATIVE`)** | **Assíncrono** | `analise-fraude-transacao` | `:8082` | Kafka (`plataforma-decisao.decisions.input.v1` → `evaluated.v1`) |
| 3 | **Apache KIE DMN** | **Síncrono** | `credito-scorecard-dmn` | `:8091` | HTTP via `decision-gateway` (`POST :8088/api/v1/gateway/evaluate/APACHE_KIE_DMN/credito-scorecard-dmn`) |
| 4 | **Apache KIE DMN** | **Assíncrono** | `elegibilidade-seguro-dmn` | `:8092` | Kafka (`plataforma-decisao.decisions.input.v1` → `evaluated.v1`) |

> **Zero plugin externo no JMeter:** o plano [demo-4-motores-50tps.jmx](./jmeter/demo-4-motores-50tps.jmx) usa o `kafka-clients-*.jar` já presente no `~/.m2/repository` para publicar nos motores assíncronos via `KafkaProducer` compartilhado (criado no `setUpThreadGroup` e encerrado com `flush()` no `tearDownThreadGroup`).

## Como Executar

### 1. Demo completa (sobe tudo, publica `v1`, roda 60s a 50 TPS por motor, gera relatório e derruba)
```powershell
powershell -ExecutionPolicy Bypass -File "Produtos\plataforma-decisao\demo-4-motores\executar-demo-4-motores.ps1"
```

### 2. Customizar TPS, duração ou threads
```powershell
powershell -ExecutionPolicy Bypass -File "Produtos\plataforma-decisao\demo-4-motores\executar-demo-4-motores.ps1" `
  -TpsPorMotor 50 -DuracaoSegundos 30 -ThreadsPorMotor 10
```

### 3. Manter tudo no ar após a carga (para apresentar Portal, Topologia e Kafbat UI)
```powershell
powershell -ExecutionPolicy Bypass -File "Produtos\plataforma-decisao\demo-4-motores\executar-demo-4-motores.ps1" -ManterNoAr
```

### 4. Apenas subir e preparar os 4 motores (sem disparar JMeter ainda)
```powershell
powershell -ExecutionPolicy Bypass -File "Produtos\plataforma-decisao\demo-4-motores\executar-demo-4-motores.ps1" -PularJMeter -ManterNoAr
```

## Evidências Geradas

A cada execução, é criada uma pasta timestamped em `Produtos/plataforma-decisao/evidencias-demo/<yyyyMMdd-HHmmss>/` contendo:
- `resumo-demo.md` — tabela com **Requests, Erros, Erro %, TPS Real, Média, P95, Max** e `executionsLastMinute` de cada runtime.
- `resultado.jtl` — amostra bruta JMeter.
- `dashboard-html/index.html` — dashboard HTML completo do JMeter.
- Logs individuais de cada serviço (`control-plane`, `native-sync`, `native-async`, `dmn-sync`, `dmn-async`, `decision-gateway` e `jmeter.log`).

## Pré-requisitos
- Docker Desktop (para MongoDB 8 e Kafka 4.2.2).
- JDK 25 (`C:\Program Files\Java\jdk-25`) e JARs empacotados em `apps/backend/*/target/`.
- Apache JMeter 5.6.3 (auto-detectado em `PATH` ou `~/Downloads/apache-jmeter-5.6.3`; pode ser informado via `-JMeterHome`).
