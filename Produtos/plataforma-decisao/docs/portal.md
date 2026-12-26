# Portal por tarefa

A rota inicial `/` abre `/overview`. O endereço do servidor e o tenant aparecem no cabeçalho em telas grandes. O seletor de tenant permanece disponível no celular. A troca salva a escolha na sessão do navegador e recarrega os dados para evitar o reaproveitamento de informações do contexto anterior. A lista de tenants ativos é carregada ao consultar Tenants.

| Área | Destinos |
| --- | --- |
| Operação | Visão geral, Topologia, Continuidade |
| Autoria | Motores, Motores DMN (KIE), Conectores, Modelos ML |
| Governança | Aprovações, Promoções, Auditoria, Evidências |
| Administração | Tenants, GitOps |

## Investigar um incidente

1. Consulte o horário da última leitura. A visão geral prioriza motores com instâncias offline ou defasadas. A contagem considera uma única vez a instância em ambas as situações.
2. Abra o motor para inspecionar as instâncias ou escolha **Ver instâncias** para filtrar problemas. A Topologia permite pausar a atualização. Em caso de falha, confira o aviso e a hora da última leitura.
3. Na [demo](../demo-4-motores/README.md), selecione HTTP ou Kafka para ajustar os totais e a ordenação pelo p95. A barra representa a latência até a decisão em relação ao maior p95 do recorte. A confirmação da publicação Kafka é uma medição distinta do JMeter. A janela de execuções dos últimos 60 s vem dos runtimes e permanece independente da rodada.
4. As URLs aceitam os parâmetros de consulta `motor`, `tipo`, `estado`, `sync`, `problemas`, `rodada` e `canal`. As métricas da rodada dependem do proxy local ativo no tenant padrão.

## Consultar continuidade

A rota `/continuity` apresenta réplicas e nós distintos informados pelas instâncias online. Para consultar um ensaio, abra `/evidence` e selecione o arquivo `continuidade.json` gerado pelo [ensaio Kind](./continuidade-kind.md). O navegador verifica a estrutura do arquivo de até 2 MB e exibe o resultado declarado pelo relatório. A leitura local não autentica sua origem. Sair da tela descarta a consulta.

## Validação

Em `apps/frontend`, executar `npm.cmd run build`, `npm.cmd test` e `npm.cmd run test:e2e`. Se a porta padrão estiver ocupada, definir `$env:PD_PLAYWRIGHT_PORT='4276'` na sessão de teste. A variável opcional `PD_PREVIEW` indica uma pasta para gravar capturas com os dados simulados do Playwright.

A [US-035](../historias/em-desenvolvimento/US-035-portal.md) contém os cenários e resultados. Os testes de navegador usam Chromium e APIs simuladas. As metas de desempenho em campo e a acessibilidade com leitores de tela exigem validações próprias.
