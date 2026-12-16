# 0018: a negativa de acesso é gravada na borda da rota, e um pedido usa uma conexão por vez

Data: 16/12/2026. Situação: aceita.

## Contexto

Todo acesso negado entra no histórico. A negativa, porém, desfaz o comando, e o registro dela precisa sobreviver. Gravá-lo numa segunda transação, aberta de dentro da primeira, ocupa duas conexões do banco no mesmo pedido. Com dez conexões no pool, dez negativas simultâneas seguram as dez e esperam a segunda, que nunca vem: a API para.

## Decisão

- Quem nega só lança `AccessDenied`. A transação do comando termina, desfeita, e devolve a conexão.
- Na borda da rota, `DeniedRoutes` recebe a falha, grava a negativa numa transação nova (`DenialAudit`) e responde 403 sem corpo.
- Se o banco não conseguir gravar, a resposta continua 403, e a negativa vai para o log só com a ação e o tipo da falha.
- A mesma negativa, repetida dentro de um minuto, soma num contador em vez de virar outra linha.
- Nenhum código de produção abre transação dentro de transação: `REQUIRES_NEW`, `NESTED` e `NOT_SUPPORTED` são proibidos.

## Consequências

- O número de pedidos simultâneos não trava o pool, qualquer que seja o tamanho dele.
- Uma negativa que nasça fora de uma rota, como numa tarefa agendada, precisará de quem a grave.
- Com o banco fora do ar, a negativa fica só no log.

Quem mantém: `BoundariesTest.aRequestHoldsOneConnection`, `DenialConnectionsTest`, `DenialPoolTest` (trinta e seis negativas com um pool de duas conexões) e `AuditTrailTest.repeatedDenialsWithinAMinuteBecomeOneLineWithACounter`.
