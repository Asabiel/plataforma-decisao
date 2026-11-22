---
id: US-010
epico: EP-003
titulo: "Implementar editor visual DMN sob demanda no Portal e gerenciar rascunhos seguros (.dmn)"
status: backlog
prioridade: alta
regras_negocio: [RN-006, RN-013, RN-014]
adrs: [ADR-0001, ADR-0002]
atualizado_em: 2026-11-21
tags: [historia, apache-kie, dmn, editor-visual, seguranca, xxe, ep-003]
---

# US-010 — Implementar editor visual DMN sob demanda no Portal e gerenciar rascunhos seguros (.dmn)

> **História Evolutiva em 4 Camadas:** Consulte [quality-gates.md](../../../../vault/04-qualidade/quality-gates.md) para validar DoR e DoD.

---

## Camada 1 — Visão de Negócio (`criar-historia-negocio`)

### 1.1 Contexto e Valor de Negócio
Após cadastrar um motor `APACHE_KIE_DMN` (`US-009`), o Analista de Regras (`PER-01`) precisa modelar visualmente o diagrama de decisões (**DRD**), **Decision Tables**, **Boxed Expressions** e expressões **FEEL** na área exclusiva DMN, além de poder importar e exportar arquivos `.dmn` padrão OMG.

Ao mesmo tempo, receber XML externo e embutir um editor DMN completo exige **duas proteções críticas desde a origem**: segurança no processamento XML no servidor (bloqueio a ataques **XXE** e limite máximo de tamanho `512 KB`) e carregamento estritamente **sob demanda (*lazy-loading*)** no navegador para não tornar o restante do Portal lento.

### 1.2 Narrativa da História
- **Como** Analista de Regras de Negócio (`PER-01`)
- **Quero** modelar, importar, validar e salvar o rascunho (`DRAFT`) de um modelo `.dmn` diretamente em um editor visual dedicado dentro da área DMN do Portal
- **Para que** eu possa construir regras padrão DMN com autonomia e segurança, sem depender de ferramentas externas nem comprometer a performance das demais telas do Portal.

### 1.3 Regras de Negócio Vinculadas
*(Todas registradas em [regras-negocio.md](../../contexto/regras-negocio.md))*
- `RN-006`: Separação entre rascunho editável (`DRAFT`) e snapshots publicados.
- `RN-013` *(proposta)*: Edição restrita à área exclusiva de motores `APACHE_KIE_DMN`.
- `RN-014` *(proposta)*: Limite máximo de **`512 KB`** por modelo `.dmn`, parser XML protegido contra **XXE** (DTDs e entidades externas bloqueadas) e validação semântica/estrutural DMN obrigatória ao salvar rascunho.

### 1.4 Critérios de Aceite de Negócio
- `CA-01` **Gestão de rascunho DMN:** É possível consultar e salvar o XML `.dmn` em rascunho (`DRAFT`) do motor com controle otimista de versão e diagnóstico explícito caso ainda não exista rascunho inicial (permitindo iniciar um diagrama base padrão DMN com um clique).
- `CA-02` **Editor visual DMN isolado e *lazy-loaded*:** A rota de edição carrega o editor visual DMN completo em um container isolado apenas quando acessada pelo usuário, sem aumentar o bundle inicial das páginas nativas (`/engines`, `/topology`) e sem conflitos visuais com o tema do Portal.
- `CA-03` **Importação e exportação `.dmn`:** O analista pode importar um arquivo `.dmn` válido da máquina local para o editor e baixar/exportar o `.dmn` atual para intercâmbio com outras ferramentas compatíveis.
- `CA-04` **Proteção XXE e limite `512 KB` (`RN-014`):** Modelos acima de `512 KB`, XMLs contendo `<!DOCTYPE` ou declarações de entidades externas (`XXE`) e XMLs com erro de sintaxe ou modelo DMN inválido são rejeitados com erro claro (`400`/`422`), preservando o conteúdo em edição na tela sem perda do trabalho do analista.
- `CA-05` **Consistência de modelo:** O salvamento valida que o XML possui ao menos 1 decisão definida e extrai metadados resumidos (namespace, nome do modelo e lista de decisões/entradas) visíveis nos detalhes do motor DMN.

### 1.5 Escopo, Fora de Escopo e Dependências
- **Inclui:**
  - Persistência e consulta do rascunho `.dmn` por motor DMN com controle de concorrência otimista.
  - Sanitização/proteção anti-XXE, verificação de tamanho `<= 512 KB` e validação via compilador DMN antes de gravar.
  - Componente visual editor DMN carregado sob demanda com ações de iniciar modelo, importar `.dmn`, exportar `.dmn` e salvar rascunho.
- **Não inclui (fora de escopo desta fatia):**
  - Simulação de execução do modelo DMN (`US-011`).
  - Publicação imutável de versões `.dmn` e envio ao Kafka (`US-012`).
- **Diretriz de Mitigação:** encapsular o editor standalone DMN em componente/rota *lazy-loaded* dedicada e aplicar configuração segura de parser XML anti-XXE antes da compilação no backend.
- **Dependências:** `US-009` (`Cadastro e Área Exclusiva DMN`).

---

## Camada 2 — Refinamento Técnico / Engenharia de Software (`refinar-historia-tecnica`)
> *(A preencher na etapa de refinamento técnico via skill `refinar-historia-tecnica`)*

### 2.1 Análise de Impacto Arquitetural
*(Pendente)*

### 2.2 Contratos REST (OpenAPI)
*(Pendente)*

### 2.3 Mensageria Kafka (KRaft)
*(Pendente)*

### 2.4 Modelagem MongoDB
*(Pendente)*

### 2.5 Impacto Frontend Angular 22+
*(Pendente)*

### 2.6 Requisitos Não Funcionais (Segurança, Performance, Observabilidade)
*(Pendente)*

### 2.7 Decomposição em Tarefas Técnicas
*(Pendente)*

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)
> *(A preencher na etapa BDD / DoR via skill `garantir-qualidade`)*

### 3.1 Cenários BDD (Gherkin)
*(Pendente)*

### 3.2 Matriz de Rastreabilidade
*(Pendente)*

### 3.3 Alvos de Qualidade e Mutação
*(Pendente)*

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)

### 4.1 Checklist Definition of Done (DoD)
- [ ] Backend e editor DMN *lazy-loaded* implementados com proteção anti-XXE e limite `512 KB`
- [ ] Testes unitários verdes, mutação (PITest/Stryker) nos alvos e testes de integração/E2E verdes
- [ ] Documentação do projeto e contratos REST sincronizados

### 4.2 Evidências e Documentos Atualizados
- **Comandos executados / Scores:** `<registrar resultados reais após execução>`
- **Arquivos atualizados no Projeto / Cofre:** `<links>`
