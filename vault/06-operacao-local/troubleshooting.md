---
tipo: operacao-local
camada: 06-operacao-local
status: ativo
atualizado_em: 2026-11-20
tags: [troubleshooting, diagnostico, docker, kafka, mongodb, java25, angular]
---

# Guia de Troubleshooting — Ambiente Local

Soluções rápidas para incidentes frequentes durante a execução local e os testes automatizados.

---

## 1. Porta já em uso (`8080`, `4200`, `27017`, `9092`, `8085`, `8086`)
**Sintoma:** Container ou servidor falha com `Bind for 0.0.0.0:<porta> failed` ou `Port already in use`.
**Solução (PowerShell):**
```powershell
Get-NetTCPConnection -LocalPort 8080 -ErrorAction SilentlyContinue | Select-Object LocalPort, OwningProcess
```
Encerre o processo conflitante ou ajuste a porta da UI em `infra/local/.env` (ex.: `KAFKA_UI_PORT=8095`).

---

## 2. Kafka falha ao iniciar após edição de configuração (`InconsistentClusterIdException`)
**Sintoma:** Container `kafka` reinicia em loop reclamando de `cluster.id` incompatível com os dados no volume.
**Solução:** O volume antigo foi formatado com outro ID. Para ambiente local descartável, limpe os volumes e suba novamente:
```powershell
docker compose -f infra/local/docker-compose.yml down -v
docker compose -f infra/local/docker-compose.yml up -d
```

---

## 3. Aplicação no host não conecta ao Kafka (ou Kafka UI não lista tópicos)
**Sintoma:** Erro de conexão em `kafka:29092` no host ou timeout em `localhost:9092` dentro de outro container.
**Causa:** Uso incorreto do listener.
**Solução:**
- Backend rodando **no host** (IDE / `./mvnw spring-boot:run`) deve usar `localhost:9092`.
- Containers rodando **na rede Docker** (`kafka-ui`) devem usar `kafka:29092`.

---

## 4. `UnsupportedClassVersionError` ou falha no `mvn` com Java 25
**Sintoma:** `class file version 69.0` ou compilação usando JDK antigo.
**Solução:** Verifique qual JDK está ativo no `JAVA_HOME` e no `PATH`:
```powershell
java -version
$env:JAVA_HOME
```
Garanta que `JAVA_HOME` aponta para uma instalação do **JDK 25** e abra um novo terminal após ajustar variáveis de ambiente.

---

## 5. Falha de autenticação no MongoDB local
**Sintoma:** `Command failed with error 18 (AuthenticationFailed)`.
**Solução:**
- A URI padrão de dev inclui `authSource=admin`:
  `mongodb://dev:dev123@localhost:27017/appdb?authSource=admin`
- Se você alterou usuário/senha após o primeiro boot, o `mongo-init` só roda em volume vazio; execute `docker compose -f infra/local/docker-compose.yml down -v` e suba novamente.

---

## 6. Testcontainers falha ao iniciar no Windows
**Sintoma:** `Could not find a valid Docker environment`.
**Solução:** Certifique-se de que o **Docker Desktop** está em execução (`docker info` deve responder sem erro) antes de rodar `./mvnw verify`.

---

## 7. CORS bloqueando chamadas do Angular (`:4200`) para o Spring Boot (`:8080`)
**Solução preferida:** configure `proxy.conf.json` no Angular encaminhando `/api` para `http://localhost:8080`, e libere `http://localhost:4200` no perfil `local` do Spring Boot como redundância segura.
