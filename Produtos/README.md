---
tipo: catalogo-produtos
status: ativo
atualizado_em: 2026-11-20
tags: [produtos, projetos, multiprojeto, organizacao]
---

# Catálogo de Produtos e Projetos (`Produtos/`)

Este diretório centraliza todos os **produtos/projetos desenvolvidos neste repositório**, garantindo que cada iniciativa possua seu próprio contexto de negócio, histórias, decisões locais e código-fonte isolados dentro de uma pasta dedicada em `Produtos/<slug-do-projeto>/`.

Os padrões de engenharia, arquitetura, qualidade, templates canônicos e habilidades de IA permanecem centralizados e reutilizáveis no Cofre Global ([vault/](../vault/00-indice/MOC.md) e `.agents/skills/`), conforme registrado na [ADR-0002](../vault/02-arquitetura/adrs/ADR-0002-organizacao-multiprojetos-em-produtos.md).

---

## 1. Estrutura Padrão de Cada Projeto

Utilize nomes em **`kebab-case` sem acentos** (ex.: `Produtos/gestao-pedidos/`):

```text
Produtos/<slug-do-projeto>/
├── README.md                    # Visão geral, portas/db/tópicos e comandos do projeto
├── CHANGELOG.md                 # Histórico específico de entregas do projeto
├── contexto/
│   ├── visao-produto.md         # Propósito, objetivos e escopo do produto
│   ├── personas.md              # Personas e perfis de usuário (PER-XX)
│   ├── regras-negocio.md        # Catálogo de regras do produto (RN-XXX)
│   ├── glossario-dominio.md     # Linguagem ubíqua específica do domínio
│   ├── epicos/                  # Épicos do produto (EP-XXX)
│   └── adrs/                    # ADRs específicas deste produto (quando necessário)
├── historias/
│   ├── backlog/                 # Camada 1 (Negócio) e Camada 2 (Técnica)
│   ├── refinadas/               # Prontas para desenvolvimento (DoR aprovado com BDD)
│   ├── em-desenvolvimento/      # Em implementação
│   └── concluidas/              # Entregues e validadas (DoD completo)
├── docs/                        # Contratos OpenAPI/AsyncAPI, C4 e runbooks do produto
└── apps/
    ├── backend/                 # Serviço Java 25 + Spring Boot 4.1.x
    └── frontend/                # Aplicação Angular 22+
```

---

## 2. Como Criar um Novo Projeto

Copie o blueprint oficial [\_template-projeto/](./_template-projeto/README.md) e registre o novo projeto na tabela de catálogo abaixo:

```powershell
Copy-Item -Recurse Produtos/_template-projeto Produtos/<slug-do-projeto>
```

Ou peça diretamente ao agente ao iniciar uma nova ideia (por exemplo: *"Vamos criar o produto `gestao-pedidos` em `Produtos/gestao-pedidos/` usando `criar-historia-negocio`"*).

---

## 3. Isolamento na Infraestrutura Local Compartilhada

Todos os projetos utilizam por padrão a infraestrutura em [infra/local/docker-compose.yml](../infra/local/docker-compose.yml) (MongoDB 8, Apache Kafka 4.2 KRaft, Kafbat UI `:8085`, Mongo Express `:8086`), mantendo **isolamento lógico obrigatório**:

- **MongoDB 8:** use um banco dedicado por projeto, substituindo `<slug>` por `snake_case` (ex.: `gestao_pedidos_db`).
- **Kafka 4 KRaft:** prefixe todos os tópicos com o slug do projeto (ex.: `gestao-pedidos.order.created.v1`).
- *(Opcional)* Caso um projeto precise de dependências extras exclusivas, adicione um compose complementar em `Produtos/<slug-do-projeto>/infra/local/`.

---

## 4. Projetos Cadastrados

| Projeto (`slug`) | Pasta | Banco MongoDB | Prefixo Kafka | Status |
| :--- | :--- | :--- | :--- | :--- |
| `_template-projeto` *(blueprint)* | [\_template-projeto/](./_template-projeto/README.md) | `<slug>_db` | `<slug>.*` | `template` |
| `plataforma-decisao` | [plataforma-decisao/](./plataforma-decisao/README.md) | `plataforma_decisao_db` | `plataforma-decisao.*` | `ativo` |

> Consulte também as regras globais em [AGENTS.md](../AGENTS.md).
