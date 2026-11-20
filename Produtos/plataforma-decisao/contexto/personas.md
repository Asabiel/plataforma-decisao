---
tipo: produto
camada: contexto-projeto
status: ativo
atualizado_em: 2026-11-20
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
- **Objetivos principais:** Enviar um payload JSON para `POST /api/v1/evaluate` do container do motor desejado e receber a decisão, o motivo/regra aplicada e a versão executada em milissegundos.
- **Dores atuais:** Acoplamento a bibliotecas pesadas ou indisponibilidade causada por outros times compartilhando o mesmo motor.
- **Permissões e restrições de acesso:** Acesso apenas ao endpoint de avaliação síncrona do motor alvo (e no futuro aos tópicos Kafka do motor).

---

## Matriz Resumo de Perfis

> **Nota de Escopo do MVP:** conforme registrado em [visao-produto.md](./visao-produto.md), autenticação e controle de acesso (RBAC) entre perfis estão fora do escopo inicial; o MVP opera em rede interna confiável utilizando o cabeçalho opcional `X-Actor-Id` para registrar autoria em edições e publicações.

| ID | Papel | Canal Principal | Ações Críticas |
| :--- | :--- | :--- | :--- |
| `PER-01` | Analista de Regras de Negócio | Portal Web (Angular) | Criar/editar tabela de decisão, simular, publicar versão |
| `PER-02` | Engenheiro de Plataforma / SRE | Portal Web / Docker | Cadastrar motor, provisionar containers isolados, monitorar topologia |
| `PER-03` | Sistema Consumidor | API REST Síncrona | Solicitar avaliação de decisão (`POST /api/v1/evaluate`) |
