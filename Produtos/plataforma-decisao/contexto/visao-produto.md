---
tipo: produto
camada: contexto-projeto
status: ativo
atualizado_em: 2026-11-20
tags: [produto, visao, escopo, plataforma-decisao, motor-regras]
---

# Visão do Produto — Plataforma Interna de Decisão

---

## 1. Nome e Propósito do Produto
- **Nome do Produto:** Plataforma Interna de Decisão
- **Slug:** `plataforma-decisao`
- **Elevator Pitch:** Para times de produto, risco e engenharia que precisam alterar regras de negócio com agilidade sem acoplamento nem risco de indisponibilidade cruzada, a **Plataforma Interna de Decisão** oferece um **Portal Único de Parametrização** acoplado a **Motores de Execução 100% Isolados em containers**, garantindo autonomia de processamento, versionamento auditável e publicação instantânea.

---

## 2. Problema a Resolver
- Regras críticas de negócio (ex.: elegibilidade de crédito, detecção de fraude, descontos comerciais) frequentemente ficam presas em código espalhado ou em um único monólito de regras onde um pico ou falha em um domínio derruba todos os outros.
- Por outro lado, manter dezenas de portais diferentes para configurar regras gera fragmentação operacional, falta de governança e dificuldade de auditoria.

---

## 3. Objetivos e Métricas de Sucesso (OKRs / KPIs)

| ID | Objetivo de Negócio | Métrica / Indicador | Meta Inicial |
| :--- | :--- | :--- | :--- |
| `OBJ-01` | Permitir alteração de regras sem novo deploy dos motores | Tempo entre publicação no portal e atualização nos containers | `< 5 segundos` via evento Kafka |
| `OBJ-02` | Garantir isolamento real de processamento entre domínios | Impacto em motor A durante sobrecarga ou queda do motor B ou do Portal | `0%` de indisponibilidade cruzada |
| `OBJ-03` | Reduzir erros em produção antes da publicação | Uso de simulação (Sandbox) pré-publicação com rastreabilidade | `100%` das versões testáveis em rascunho |

---

## 4. Escopo Inicial (MVP) vs. Fora de Escopo

### Dentro do Escopo Inicial (Fases 1 e 2 do Produto)
- **Control Plane (Portal Único Angular + API):**
  - Cadastro de motores (`engineKey`) e definição do contrato de entrada/saída.
  - Editor de **Tabela de Decisão + Condições JSON** (estilo DMN simplificado) em rascunho (`DRAFT`), preparado arquiteturalmente para suportar novos formatos (ex.: CEL, Python sandboxed) no futuro.
  - Simulador (Sandbox) para testar regras em rascunho antes de publicar.
  - Publicação de versões imutáveis (`v1`, `v2`...) com distribuição via Kafka.
  - Painel de Topologia exibindo instâncias/containers conectados por heartbeat e versão ativa.
- **Execution Plane (Template Configurável de Motor Isolado):**
  - Runtime configurável por variável (`ENGINE_KEY`), escalável para `1..N` containers por motor.
  - Execução **síncrona via REST** (`POST /api/v1/evaluate`) avaliando o snapshot em memória (autônomo mesmo se o Portal cair).
  - Atualização dinâmica (hot-reload) ao receber nova versão publicada no Kafka e emissão de heartbeat.
- **Domínios de Exemplo do Exercício:** `elegibilidade-credito` e `alerta-fraude`.

### Explicitamente Fora de Escopo Neste Momento (Evoluções Futuras)
- **Execução Assíncrona via Kafka (`input.v1` -> `evaluated.v1`):** prevista para etapa seguinte, aproveitando a mesma engine de avaliação.
- **Trilha persistida/assíncrona de auditoria de avaliações em produção (`evaluated.v1`):** o runtime retorna a decisão síncrona e emite logs estruturados/métricas sem publicar eventos individuais de cada avaliação neste MVP.
- **Autenticação e controle de acesso (RBAC) entre personas (`PER-01`, `PER-02`, `PER-03`):** o MVP opera em rede interna confiável com header opcional `X-Actor-Id` para rastreabilidade de autoria.
- **Arquivamento/desativação lógica (`ACTIVE`/`ARCHIVED`) e exclusão de motores:** neste MVP os motores cadastrados permanecem ativos continuamente.
- **Suporte a formatos CEL e scripts Python (sandboxed):** arquitetura preparada via interface polimórfica de avaliador, implementação em etapa futura.
- **Gateway / Reverse Proxy central de roteamento** para chamadores que não queiram endereçar o container do motor diretamente.
- **Rollback com 1 clique** e **Shadow Testing** em tráfego real.

---

## 5. Restrições e Premissas de Negócio
- **Isolamento físico e lógico:** cada motor processa apenas o conjunto de regras do seu `ENGINE_KEY`; um container nunca avalia regras de outro motor.
- **Imutabilidade de versões publicadas:** uma versão publicada (`PUBLISHED`) nunca é editada; qualquer ajuste gera um novo rascunho/versão.
- **Autonomia do Execution Plane:** após carregar a última versão publicada, o motor continua avaliando requisições REST mesmo com o Portal fora do ar.
