# Protocolo de Sincronização Anti-Drift do Projeto e do Cofre

Execute esta auditoria sempre que uma história terminar ou quando uma mudança alterar estrutura, contratos, portas ou regras.

---

## Matriz de Impacto -> Documentos a Sincronizar

| O que mudou no repositório? | Arquivos a Auditar / Atualizar |
| :--- | :--- |
| **Novo projeto criado** | `Produtos/<slug>/README.md`, registro na tabela de `Produtos/README.md` |
| **Nova regra de negócio ou ajuste de comportamento** | `Produtos/<slug>/contexto/regras-negocio.md`, história `US-XXX` |
| **Novo termo ou renomeação no domínio** | `Produtos/<slug>/contexto/glossario-dominio.md` (e `vault/00-indice/glossario.md` se for termo global) |
| **Nova história ou mudança de status** | Mover arquivo em `Produtos/<slug>/historias/<pasta>/` e atualizar `status:` no frontmatter |
| **Novo endpoint REST ou alteração de payload/status** | Camada 2 da `US-XXX` e documentos em `Produtos/<slug>/docs/` |
| **Novo tópico Kafka, evento ou mudança de DLT** | Camada 2 da `US-XXX`, `Produtos/<slug>/docs/` e `guia-asyncapi-kafka.md` (se o padrão global mudar) |
| **Nova decisão arquitetural** | `Produtos/<slug>/contexto/adrs/ADR-XXXX-*.md` (local) ou `vault/02-arquitetura/adrs/ADR-XXXX-*.md` (global) |
| **Mudança em comandos, portas ou variáveis locais** | `infra/local/.env.example`, `vault/06-operacao-local/ambiente-local.md`, `execucao-local.md`, `Produtos/<slug>/apps/*/README.md` |
| **Nova habilidade em `.agents/skills/`** | `AGENTS.md`, `README.md`, `vault/00-indice/MOC.md`, `vault/00-indice/catalogo-habilidades.md` |
| **Entrega concluída de funcionalidade ou bugfix** | `Produtos/<slug>/CHANGELOG.md` (`[Unreleased]`), Camada 4 da `US-XXX` e `CHANGELOG.md` raiz (se houve mudança global) |
| **Alteração em `engine-runtime`, `kie-engine-runtime`, `decision-gateway`, tópicos Kafka, env vars, probes ou `infra/k8s/`** | Revisar e sincronizar os satélites `Asabiel/motor-exemplo` e `Asabiel/motor-exemplo-dm` conforme `Produtos/plataforma-decisao/docs/repositorios-exemplo-producao.md` |
