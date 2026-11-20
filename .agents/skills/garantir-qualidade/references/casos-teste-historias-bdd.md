# Casos de Teste nas Histórias (BDD / Gherkin)

Diretrizes para escrever a **Camada 3** das histórias em PT-BR com alta cobertura funcional e rastreabilidade direta.

---

## 1. Estrutura Obrigatória em Gherkin

Utilize palavras-chave em português (`Funcionalidade`, `Contexto`, `Cenário`, `Esquema do Cenário`, `Exemplos`, `Dado`, `Quando`, `Então`, `E`, `Mas`).

- **Declarativo, não imperativo:** descreva **comportamento e intenção de negócio**, não cliques de CSS ou detalhes internos de tabela.
  - *Bom:* `Quando o cliente solicita o cancelamento do pedido`
  - *Ruim:* `Quando o usuário clica no botão "#btn-cancel" e envia POST para /api/v1/orders/123`
- **ID sequencial no título:** sempre prefixe com `CT-01`, `CT-02`, ... para permitir rastreabilidade na tabela e nos comentários/nomes de teste.

---

## 2. Matriz Mínima de Cobertura BDD por História

Toda história deve conter cenários nas seguintes categorias (quando aplicáveis):

1. **Fluxo Principal (Happy Path):** comportamento esperado quando todas as pré-condições e regras são satisfeitas.
2. **Regras de Negócio (`RN-XXX`):** ao menos um cenário validando aplicação positiva e um validando violação de cada regra.
3. **Valores Limite e Partição de Equivalência:** use `Esquema do Cenário` + `Exemplos` para testar fronteiras exatas (`0`, `-1`, máximo permitido, máximo + 1, lista vazia).
4. **Erros e Segurança:** dados obrigatórios ausentes, recurso inexistente (`404`), conflito/concorrência (`409`), acesso não autorizado.
5. **Resiliência e Assincronicidade (quando houver Kafka/Integração):** entrega duplicada do mesmo `eventId` (idempotência), falha transiente com reprocessamento, falha permanente direcionada para DLT.
6. **UX e Acessibilidade (quando houver UI Angular):** estado vazio, erro de API exibido de forma acessível, feedback de carregamento/sucesso.

---

## 3. Exemplo Completo

```gherkin
Funcionalidade: Cancelamento de Pedido pelo Cliente

  Cenário: CT-01 - Cancelamento bem-sucedido de pedido recém-criado
    Dado que existe um pedido "ORD-100" com status "CRIADO" pertencente ao cliente autenticado
    Quando o cliente solicita o cancelamento do pedido com o motivo "Desistência"
    Então o pedido passa para o status "CANCELADO"
    E um evento de pedido cancelado deve ser publicado para notificação

  Esquema do Cenário: CT-02 - Impedir cancelamento em status não elegível (RN-004)
    Dado que existe um pedido "ORD-101" com status "<statusAtual>"
    Quando o cliente solicita o cancelamento do pedido
    Então a solicitação deve ser recusada informando a regra "RN-004"
    E o status do pedido deve permanecer "<statusAtual>"

    Exemplos:
      | statusAtual |
      | EXPEDIDO    |
      | ENTREGUE    |
      | CANCELADO   |

  Cenário: CT-03 - Idempotência no consumo de evento duplicado de cancelamento
    Dado que o evento "evt-900" de cancelamento já foi processado anteriormente
    Quando o mesmo evento "evt-900" é recebido novamente pelo consumidor
    Então o evento deve ser ignorado sem alterar o estado atual nem gerar efeitos duplicados
```
