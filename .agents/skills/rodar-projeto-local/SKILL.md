---
name: rodar-projeto-local
description: >-
  Verifica pré-requisitos, sobe a infraestrutura Docker local (MongoDB 8, Apache Kafka 4.2 KRaft,
  Kafbat Kafka UI e Mongo Express), executa backend Spring Boot 4 e frontend Angular 22+ localmente
  e valida healthchecks. Use quando o usuário pedir para rodar o projeto local, testar se o ambiente
  está funcionando, subir containers ou diagnosticar portas/serviços locais.
---

# Rodar o Projeto Localmente (DevEx & Operação Local)

Esta habilidade automatiza a preparação, subida e validação do ambiente local em Windows (PowerShell + Docker).

---

## Contexto Obrigatório a Carregar (Progressive Disclosure)

1. [ambiente-local.md](../../../vault/06-operacao-local/ambiente-local.md) — pré-requisitos, mapa de portas (`27017`, `9092`, `8085`, `8086`, `8080`, `4200`) e variáveis.
2. [execucao-local.md](../../../vault/05-documentacao/runbooks/execucao-local.md) — runbook operacional.
3. Em caso de erro, consulte [mapa-portas-e-troubleshooting.md](./references/mapa-portas-e-troubleshooting.md) e [troubleshooting.md](../../../vault/06-operacao-local/troubleshooting.md).

---

## Passo a Passo Operacional

1. **Verificar Pré-Requisitos e Portas:**
   - Execute o script somente-leitura na raiz do repositório:
     ```powershell
     powershell -NoProfile -ExecutionPolicy Bypass -File .agents/skills/rodar-projeto-local/scripts/check-prereqs.ps1
     ```
     *(Se usar PowerShell 7+, pode substituir `powershell` por `pwsh`.)*
   - Se o Docker não estiver ativo ou alguma porta essencial estiver ocupada, informe exatamente ao usuário o que precisa ser ajustado antes de prosseguir.

2. **Subir Infraestrutura Base via Docker Compose:**
   - Caso `infra/local/.env` não exista e o usuário queira sobrescrever defaults, copie `infra/local/.env.example` para `infra/local/.env`.
   - Suba os containers:
     ```powershell
     docker compose -f infra/local/docker-compose.yml up -d
     ```
   - Aguarde e confirme `healthy` para `mongodb` e `kafka`:
     ```powershell
     docker compose -f infra/local/docker-compose.yml ps
     ```

3. **Iniciar Aplicações do Projeto Alvo (`Produtos/<slug>/apps/`):**
   - Identifique qual projeto em `Produtos/` será executado (ex.: `Produtos/<slug>/`).
   - **Backend (`Produtos/<slug>/apps/backend/pom.xml` presente):**
     Inicie em processo separado com perfil `local`:
     `./mvnw spring-boot:run -Dspring-boot.run.profiles=local`
   - **Frontend (`Produtos/<slug>/apps/frontend/package.json` presente):**
     Inicie em processo separado:
     `npm start`
   - *(Se `apps/backend` ou `apps/frontend` do projeto ainda forem apenas placeholders com `README.md`, informe claramente que a infraestrutura base está de pé e pronta para o desenvolvimento das primeiras histórias.)*

4. **Executar Healthcheck Consolidado:**
   - Execute na raiz do repositório (informando `-Projeto <slug>` quando houver múltiplos projetos em `Produtos/`):
     ```powershell
     powershell -NoProfile -ExecutionPolicy Bypass -File .agents/skills/rodar-projeto-local/scripts/healthcheck-local.ps1 -Projeto <slug>
     ```
   - Reporte ao usuário o status real de cada serviço, suas URLs locais e eventuais falhas encontradas.

---

## Referências e Scripts

- [Mapa de Portas, Comandos Úteis e Troubleshooting Rápido](./references/mapa-portas-e-troubleshooting.md)
- [check-prereqs.ps1](./scripts/check-prereqs.ps1) — Verifica ferramentas instaladas e disponibilidade de portas.
- [healthcheck-local.ps1](./scripts/healthcheck-local.ps1) — Verifica containers, TCP de Mongo/Kafka e endpoints HTTP.

---

## Critérios de Validação

- `check-prereqs.ps1` executado sem bloqueios críticos.
- `docker compose -f infra/local/docker-compose.yml ps` mostra `mongodb` e `kafka` saudáveis.
- `healthcheck-local.ps1` confirma conectividade em MongoDB (`:27017`), Kafka (`:9092`), Kafbat Kafka UI (`:8085`), Mongo Express (`:8086`) e nos apps que estiverem presentes.
