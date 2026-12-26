# Demo Reutilizável — 4 Motores em Carga Moderada (50 TPS cada / 200 TPS total)

Cenário pronto para demonstração ao vivo ou revalidação de desempenho, colocando **4 motores isolados no ar simultaneamente** e disparando carga **JMeter 5.6.3** (`50 TPS` por motor durante **5 minutos**, por padrão).

## Arquitetura do Cenário

| # | Categoria | Modo | `engineKey` (de `exemplos/`) | Porta Local | Canal de Carga JMeter |
| :-: | :--- | :--- | :--- | :-: | :--- |
| 1 | **Decision Table (`NATIVE`)** | **Síncrono** | `elegibilidade-credito-pf` | `:8081` | HTTP via `decision-gateway` (`POST :8088/api/v1/gateway/evaluate/NATIVE/elegibilidade-credito-pf`) |
| 2 | **Decision Table (`NATIVE`)** | **Assíncrono** | `analise-fraude-transacao` | `:8082` | Kafka, 5 partições de entrada e 5 de resposta |
| 3 | **Apache KIE DMN** | **Síncrono** | `credito-scorecard-dmn` | `:8091` | HTTP via `decision-gateway` (`POST :8088/api/v1/gateway/evaluate/APACHE_KIE_DMN/credito-scorecard-dmn`) |
| 4 | **Apache KIE DMN** | **Assíncrono** | `elegibilidade-seguro-dmn` | `:8092` | Kafka, 5 partições de entrada e 5 de resposta |

> **Zero plugin externo no JMeter:** o plano [demo-4-motores-50tps.jmx](./jmeter/demo-4-motores-50tps.jmx) usa o `kafka-clients-*.jar` já presente no `~/.m2/repository` para publicar nos motores assíncronos via `KafkaProducer` compartilhado (criado no `setUpThreadGroup` e encerrado com `flush()` no `tearDownThreadGroup`).

## Particionamento do teste

Cada motor Kafka tem o grupo `plataforma-decisao.demo.<engineKey>` e usa somente seus tópicos `plataforma-decisao.demo.<engineKey>.input.v1` e `plataforma-decisao.demo.<engineKey>.evaluated.v1`. O JMeter publica com chave de correlação e o coletor observa as dez partições de resposta. Os dois motores HTTP mantêm o canal síncrono.

O [provisionador local](./jmeter/DemoTopics.java) cria os quatro tópicos com fator de replicação 1 no broker local. Reutiliza os existentes se tiverem cinco partições e interrompe a execução em caso de divergência, preservando os dados. Antes da carga, confere a atribuição de uma partição por consumidor em cada grupo. Recompile os dois JARs de runtime para habilitar `app.async-evaluation.concurrency=5` no listener de avaliação. A configuração se restringe à demo. Os outros listeners e os tópicos comuns seguem com seus padrões.

## Como Executar

### 1. Demo completa

O script prepara os quatro motores, aguarda o Portal responder e abre a tela [Topologia](http://127.0.0.1:4200/topology) no navegador padrão antes de iniciar a carga. Nessa tela, acompanhe as instâncias e as execuções no último minuto.

Depois dos cinco minutos de disparos e da geração do relatório, o script pergunta **“Deseja parar o ambiente ou mantê-lo rodando?”**. O Portal, os motores e a infraestrutura continuam ativos até uma resposta válida, sem limite de tempo.

- Digite **parar** para encerrar os serviços e liberar as portas.
- Digite **manter** para finalizar o script e deixar o ambiente em execução.

Com entrada redirecionada, o script aguarda a resposta no arquivo `decisao-ambiente.txt` da pasta de evidências desta rodada. Ao executar pelo Codex, o agente deve perguntar no chat, aguardar a escolha explícita do usuário e gravar apenas `parar` ou `manter` nesse arquivo. Uma resposta vazia ou inválida mantém a espera.

```powershell
powershell -ExecutionPolicy Bypass -File "Produtos\plataforma-decisao\demo-4-motores\executar-demo-4-motores.ps1"
```

### 2. Customizar TPS, duração ou threads
```powershell
powershell -ExecutionPolicy Bypass -File "Produtos\plataforma-decisao\demo-4-motores\executar-demo-4-motores.ps1" `
  -TpsPorMotor 50 -DuracaoSegundos 30 -ThreadsPorMotor 10
```

### 3. Escolher antecipadamente manter o ambiente no ar

Com `-ManterNoAr`, o script considera a escolha já feita e dispensa a pergunta.

```powershell
powershell -ExecutionPolicy Bypass -File "Produtos\plataforma-decisao\demo-4-motores\executar-demo-4-motores.ps1" -ManterNoAr
```

### 4. Apenas subir e preparar os 4 motores (sem disparar JMeter ainda)
```powershell
powershell -ExecutionPolicy Bypass -File "Produtos\plataforma-decisao\demo-4-motores\executar-demo-4-motores.ps1" -PularJMeter -ManterNoAr
```

### 5. Regressão Kafka sem interação

Na pasta da Plataforma, depois da revalidação completa, execute o teste complementar em ambiente local livre.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\demo-4-motores\executar-demo-4-motores.ps1 -Regressao -DuracaoSegundos 30
```

Esse modo explícito valida os quatro fluxos, exige tráfego em todas as partições de cada tópico, não abre uma janela do navegador e encerra os serviços automaticamente. A execução interativa normal continua aguardando a decisão do usuário. O relatório mostra os volumes por partição em cada sentido. A conferência de totais é por motor, pois as chaves dos dois sentidos podem diferir.

## Evidências Geradas

Na Topologia, **Execuções (últ. 1 min)** reflete a janela móvel dos heartbeats. **Rodada de carga** mantém os acumulados dos quatro motores da demo mesmo após o fim dos disparos. Os filtros da topologia afetam as instâncias, enquanto o bloco da rodada exibe os quatro motores. Expanda os resultados para consultar o p95 e o p99 em milissegundos.

O script compila [DemoTracker.java](./jmeter/DemoTracker.java) no diretório de evidências, com o cliente Kafka local e o Jackson fornecido pelo JMeter. No início ele observa os offsets finais de todas as partições de resposta, sem disputar o grupo dos motores. O coletor valida o tipo, a chave, o `correlationId` e o `requestId`. O primeiro resultado correlacionado encerra a medição com relógio monotônico. Respostas adicionais contam como duplicatas. Após a última amostra há 10 s de tolerância. Pendências restantes viram ausências.

O JTL mede HTTP e confirmação de publicação Kafka. A segunda tabela do resumo mede o retorno da decisão. Recebidas incluem respostas Kafka inválidas para os exemplos da demo. Falhas incluem erro de envio ou HTTP, decisão inválida e ausência. Duplicatas aparecem à parte. Percentis usam a posição inteira imediatamente superior e ficam vazios sem observações. O script sinaliza erro ao detectar divergência com o JTL, falha, ausência, duplicata ou coleta incompleta.

O processo Node [rodada.mjs](./rodada.mjs) serve somente o agregado desta execução em loopback, por meio do proxy temporário do Angular em `GET /demo/<yyyyMMdd-HHmmss>`. A URL de Topologia recebe `?rodada=<id>`. O Portal consulta esse endereço no tenant `default` com o intervalo de atualização selecionado. Depois do fechamento, o painel preserva os resultados enquanto o ambiente estiver ativo.

A cada execução, é criada uma pasta timestamped em `Produtos/plataforma-decisao/evidencias-demo/<yyyyMMdd-HHmmss>/` contendo:
- `resumo-demo.md` — tabela com **Requests, Erros, Erro %, TPS Real, Média, P95, Max** e `executionsLastMinute` de cada runtime.
- `resultado.jtl` — amostra bruta JMeter.
- `rodada.json` — agregado por motor com contagens e latências, sem dados das decisões.
- `dashboard-html/index.html` — dashboard HTML completo do JMeter.
- Logs individuais de cada serviço (`control-plane`, `native-sync`, `native-async`, `dmn-sync`, `dmn-async`, `decision-gateway`, `portal` e `jmeter.log`).

## Pré-requisitos
- Docker Desktop (para MongoDB 8 e Kafka 4.2.2).
- JDK 25 (`C:\Program Files\Java\jdk-25`) e JARs empacotados em `apps/backend/*/target/`. Execute `.\mvnw.cmd verify` em `apps/backend` para gerar os JARs e obter os clientes Kafka e SLF4J 2 no cache local do Maven.
- Node.js e npm com as dependências do Portal instaladas (`npm ci` em `apps/frontend/`) e a porta `4200` livre.
- Apache JMeter 5.6.3 (auto-detectado em `PATH` ou `~/Downloads/apache-jmeter-5.6.3`; pode ser informado via `-JMeterHome`).
