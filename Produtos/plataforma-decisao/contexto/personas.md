---
tipo: produto
camada: contexto-projeto
status: ativo
atualizado_em: 2026-12-24
tags: [produto, personas, usuarios, plataforma-decisao]
---

# Personas e Perfis de Usuário — Plataforma Interna de Decisão

---

## Detalhamento das Personas

### `PER-01` — Analista de Regras de Negócio
- **Perfil / Contexto:** Profissional de Produto, Crédito, Risco ou Comercial que precisa criar e ajustar regras de decisão com autonomia, sem depender de ciclo completo de deploy de código.
- **Objetivos principais:** Editar tabelas de decisão de forma visual, simular cenários com dados reais antes de publicar e acompanhar qual versão está ativa.
- **Dores atuais:** Esperar sprints de engenharia para mudar um limite de crédito ou alçada; medo de publicar uma regra quebrada sem testar antes.
- **Permissões e restrições de acesso:** Pode criar/editar rascunhos, simular no Sandbox e publicar novas versões (ou submeter para publicação).
- **Jornadas principais:** Configurar regras do motor, simular casos de teste, publicar nova versão.

### `PER-02` — Engenheiro de Plataforma / SRE
- **Perfil / Contexto:** Responsável por provisionar containers de motor para cada domínio, garantir isolamento de recursos e monitorar saúde das instâncias.
- **Objetivos principais:** Subir novos containers configurando apenas `ENGINE_KEY` e parâmetros de conexão, visualizar rapidamente no portal se todas as réplicas atualizaram para a versão publicada e detectar instâncias defasadas ou offline.
- **Dores atuais:** Falta de visibilidade sobre qual versão de regra cada container está executando em determinado momento.
- **Permissões e restrições de acesso:** Gerencia cadastro de motores/contratos e monitora painel de topologia e heartbeats.
- **Jornadas principais:** Cadastrar motor, subir container isolado, acompanhar topologia e saúde.

### `PER-03` — Sistema Consumidor (Aplicação Cliente)
- **Perfil / Contexto:** Microsserviço interno (ex.: Checkout, Onboarding, Gateway de Pagamento) que precisa de uma decisão rápida e confiável.
- **Objetivos principais:** Enviar um payload JSON para `POST /api/v1/evaluate` do container do motor desejado (ou via gateway central na evolução `US-025`) e receber a decisão, o motivo/regra aplicada e a versão executada em milissegundos.
- **Dores atuais:** Acoplamento a bibliotecas pesadas ou indisponibilidade causada por outros times compartilhando o mesmo motor.
- **Permissões e restrições de acesso:** Acesso apenas ao endpoint de avaliação síncrona do motor alvo (e ao gateway central / tópicos Kafka na evolução `US-025`).

### `PER-04` — Aprovador de Risco e Governança *(a partir da `US-021`)*
- **Perfil / Contexto:** Especialista de Risco, Crédito, Compliance ou Tech Lead responsável por revisar alterações críticas antes de chegarem a produção e auditar decisões passadas.
- **Objetivos principais:** Inspecionar diffs visuais, relatórios de análise estática (*gaps*/*overlaps*), resultados da suíte de regressão e *backtesting* antes de aprovar ou rejeitar publicações, rollbacks e experimentos *Shadow*/*Champion-Challenger*; consultar a trilha de auditoria e *Decision Trace* de decisões contestadas.
- **Dores atuais:** Falta de segregação de funções (*maker-checker*) e baixa rastreabilidade de quem alterou uma regra e por qual razão uma decisão foi tomada.
- **Permissões e restrições de acesso:** Papel `APPROVER` — pode aprovar/rejeitar solicitações de mudança criadas por outros usuários (vedada autoaprovação), consultar diffs, auditoria e analytics; não pode alterar código nem ignorar gates obrigatórios.
- **Jornadas principais:** Revisar fila de aprovações 4-olhos, inspecionar *Decision Trace* por `decisionId`, acompanhar alertas de *decision drift*.

---

## Matriz Resumo de Perfis

> **Nota de Escopo e Evolução:** o MVP (`US-001` a `US-017`) opera em rede interna confiável utilizando o cabeçalho opcional `X-Actor-Id` para registrar autoria. A autenticação OIDC/JWT, RBAC completo (`VIEWER`, `AUTHOR`, `APPROVER`, `OPERATOR`, `ADMIN`) e fluxo 4-olhos (*Maker-Checker*) estão especificados na evolução [`US-021`](../historias/backlog/US-021-autenticacao-oidc-rbac-aprovacao-quatro-olhos.md) (`RN-022`).

| ID | Papel | Canal Principal | Ações Críticas |
| :--- | :--- | :--- | :--- |
| `PER-01` | Analista de Regras de Negócio | Portal Web (Angular) | Criar/editar tabela de decisão ou DMN, simular, executar testes/backtesting, solicitar publicação |
| `PER-02` | Engenheiro de Plataforma / SRE | Portal Web / Kubernetes | Cadastrar motor, provisionar containers isolados, configurar conectores/gateway, monitorar topologia e saúde |
| `PER-03` | Sistema Consumidor | API REST Síncrona / Gateway / Kafka | Solicitar avaliação de decisão (`POST /api/v1/evaluate` ou assíncrona via `decisions.input.v1`) |
| `PER-04` | Aprovador de Risco e Governança | Portal Web (Angular) | Aprovar/rejeitar mudanças 4-olhos, auditar *Decision Trace*, monitorar *drift* e regras mortas |
