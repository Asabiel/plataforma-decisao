---
tipo: runbook
camada: 05-documentacao
status: ativo
atualizado_em: 2026-11-20
tags: [runbook, execucao-local, docker, backend, frontend]
---

# Runbook — Execução do Ambiente Local

Passo a passo operacional para subir a infraestrutura e executar o projeto localmente no Windows (PowerShell). Consulte [ambiente-local.md](../../06-operacao-local/ambiente-local.md) para detalhes de portas e variáveis.

---

## 1. Verificar Pré-Requisitos

Execute o script de diagnóstico da skill `rodar-projeto-local`:

```powershell
pwsh -NoProfile -File .agents/skills/rodar-projeto-local/scripts/check-prereqs.ps1
```

*(Ou usando `powershell` caso esteja no Windows PowerShell 5.1.)*

---

## 2. Subir Infraestrutura Base (MongoDB 8 + Kafka 4 KRaft + UIs)

1. Copie o arquivo de variáveis de exemplo caso ainda não exista `.env` local (opcional, pois o compose possui defaults seguros para dev):
   ```powershell
   Copy-Item infra/local/.env.example infra/local/.env -ErrorAction SilentlyContinue
   ```
2. Suba os containers em segundo plano:
   ```powershell
   docker compose -f infra/local/docker-compose.yml up -d
   ```
3. Acompanhe o status até todos ficarem `healthy` / `running`:
   ```powershell
   docker compose -f infra/local/docker-compose.yml ps
   ```

---

## 3. Executar Backend Spring Boot (`Produtos/<projeto>/apps/backend/`)

*(Aplicável após criar ou gerar o projeto backend com `desenvolver-backend-java`)*

```powershell
cd Produtos/<projeto>/apps/backend
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

Verifique em outro terminal:
- Health check: `http://localhost:8080/actuator/health`
- Swagger UI (se habilitado no perfil `local`): `http://localhost:8080/swagger-ui.html`

---

## 4. Executar Frontend Angular (`Produtos/<projeto>/apps/frontend/`)

*(Aplicável após criar ou gerar o projeto frontend com `desenvolver-frontend-angular`)*

```powershell
cd Produtos/<projeto>/apps/frontend
npm install
npm start
```

Acesse no navegador: `http://localhost:4200`

---

## 5. Validar Saúde Ponta a Ponta

Execute o script de healthcheck consolidado (passando `-Projeto <slug>` quando houver múltiplos projetos em `Produtos/`):

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .agents/skills/rodar-projeto-local/scripts/healthcheck-local.ps1 -Projeto <projeto>
```

---

## 6. Inspeção e Encerramento

- **Kafka UI (Kafbat):** `http://localhost:8085`
- **Mongo Express:** `http://localhost:8086`
- **Parar containers preservando dados:**
  ```powershell
  docker compose -f infra/local/docker-compose.yml down
  ```
- **Reset completo (apagar volumes locais do Mongo e Kafka):**
  ```powershell
  docker compose -f infra/local/docker-compose.yml down -v
  ```

Em caso de falhas, consulte [troubleshooting.md](../../06-operacao-local/troubleshooting.md).
