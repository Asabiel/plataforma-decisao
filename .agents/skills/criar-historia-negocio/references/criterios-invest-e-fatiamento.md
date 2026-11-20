# Critérios INVEST e Técnicas de Fatiamento (SPIDR)

Guia de referência para garantir que toda história de negócio criada seja pequena, valiosa e independente de implementação detalhada.

---

## 1. Critérios INVEST

| Letra | Significado | Pergunta de Validação |
| :--- | :--- | :--- |
| **I — Independent** | Independente | Pode ser refinada, testada e entregue sem depender de outra história em aberto? |
| **N — Negotiable** | Negociável | Descreve o *o quê* e o *porquê*, deixando a solução técnica livre para o refinamento? |
| **V — Valuable** | Valiosa | Entrega valor perceptível para o usuário final ou para o negócio? *(Evite histórias puramente técnicas travestidas de negócio.)* |
| **E — Estimable** | Estimável | O escopo está claro o suficiente para que engenharia e QA consigam estimar e fatiar tarefas? |
| **S — Small** | Pequena | Cabe em um ciclo curto de desenvolvimento e verificação (ideia de 1 a 3 dias de trabalho)? |
| **T — Testable** | Testável | Todos os critérios de aceite (`CA-XX`) são verificáveis objetivamente (sim/não)? |

---

## 2. Fatiamento Vertical vs. Fatiamento Horizontal

- **Proibido (Horizontal):** "US-001: Criar model e repositório MongoDB", "US-002: Criar API REST", "US-003: Criar tela Angular". Isso não entrega valor ao usuário até que todas terminem.
- **Obrigatório (Vertical Slice):** cada história atravessa as camadas necessárias (UI + API + Persistência + Evento se houver) entregando **uma capacidade funcional completa**, mesmo que simplificada na primeira versão.

---

## 3. Padrões SPIDR para Quebrar Histórias Grandes

Quando uma história parecer grande demais, fatie por uma das dimensões abaixo:

1. **S — Spikes (Incerteza):** se houver dúvida técnica ou de negócio alta, crie uma investigação curta com pergunta clara antes da entrega principal.
2. **P — Paths (Caminhos / Fluxos):** entregue primeiro o fluxo principal feliz; fatie fluxos alternativos (ex.: cancelamento, estorno, edição em lote) em histórias subsequentes.
3. **I — Interfaces (Canais / UI):** comece por uma visualização/ação simples antes de adicionar filtros avançados, exportações ou dashboards ricos.
4. **D — Data (Dados / Tipos):** comece suportando o caso principal de dados antes de contemplar múltiplos formatos ou categorias secundárias.
5. **R — Rules (Regras de Negócio):** entregue o fluxo base com as regras essenciais e adicione regras condicionais sofisticadas (ex.: descontos progressivos, alçadas especiais) em histórias seguintes.
