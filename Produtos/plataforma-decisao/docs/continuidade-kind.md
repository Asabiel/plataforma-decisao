# Continuidade e ativação de versões em Kind

O [ensaio](../e2e-suite/continuidade-kind.mjs) atende à US-033. Ele executa no contexto local `kind-pd-cluster`, com pelo menos dois workers prontos, acesso Docker à rede `kind` e `curl` nos nós. Use Node.js 22+, kubectl, Docker Desktop e as imagens locais `mongo:8`, `apache/kafka:4.2.2` e `pd-kie-engine-runtime:k8s-test`. A última fornece o JRE 25 e o ponto de entrada `java -jar /app/app.jar`. Empacote previamente os JARs do checkout em `apps/backend` com o Maven Wrapper.

Execute na pasta do produto.

```powershell
node e2e-suite/continuidade-kind.mjs
```

O processo cria um namespace com identificador aleatório, um Kafka separado, um MongoDB restrito ao loopback do grupo de contêineres e uma instância local do Control Plane. Ele carrega as imagens com os JARs do checkout nos workers, usando os manifestos de Deployment, Service, ConfigMap e PDB do produto. Os motores são avaliados em sequência, com duas réplicas por tipo em nós distintos.

1. Publicar a versão inicial de cada exemplo e aguardar a prontidão.
2. Publicar a versão 2. Iniciar a contagem imediatamente antes do POST e observar a versão ativa em cada IP de pod, via nó do Kind. O valor inclui o tempo da API de publicação, a consulta e o intervalo de sondagem. É um limite superior observado para a propagação.
3. Enviar avaliações ao ClusterIP durante o rolling update e durante uma pausa de dez segundos do Control Plane. Validar a versão e o resultado das respostas. A pausa simula indisponibilidade da API usada pelo Portal.
4. Retomar o controle e remover os recursos exclusivos do ensaio. O fluxo normal e o tratamento de exceções passam pela limpeza.

O arquivo `evidencias-revalidacao/<id>/continuidade.json` informa a réplica, o nó, os milissegundos até a primeira confirmação e os totais por fase. O processo sinaliza falha quando uma réplica leva 5 s ou mais, quando falta confirmação ou quando uma fase tem erro ou zero amostras. A carga é sequencial e verifica continuidade funcional. Dimensionamento, saturação do HPA e perda de um nó inteiro precisam de cenários próprios.
