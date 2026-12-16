# 0009: O comando trava o que decide antes de ler e grava tudo ou nada

Data: 15/12/2026. Situação: aceita.

## Contexto

Um comando lê, decide e grava. Se dois decidem ao mesmo tempo sobre os mesmos dados, cada um decide com um dado que o outro está mudando: dois administradores saem juntos e a empresa fica sem nenhum, o duplo clique cria dois cadastros.

## Decisão

- O comando trava o que decide **antes da primeira leitura que decide**, e grava tudo na mesma transação. As gravações usam `READ COMMITTED`: depois da trava, cada leitura enxerga o último estado gravado.
- A trava é sempre a mesma para quem decide sobre o mesmo dado. Na administração de acessos é a linha do grupo (`AdministrationGate.lockedGroup`); um contexto sem linha natural para travar usa a da empresa (`CompanyLock`).
- A edição manda a revisão que a pessoa leu. Se outra gravação veio antes, a resposta é 409, "Este cadastro mudou; recarregue antes de salvar."
- Todo comando de criar leva uma chave sorteada na tela. Repetir o pedido devolve o que já foi gravado, sem novo histórico nem novo aviso.
- O sistema externo muda por último. O login, que fica no Keycloak ([0008](0008-login-por-cliente.md)), só é alterado depois das gravações, e a recusa dele desfaz a transação.
- Baixa de saldo, quando existir, confere o teto no próprio `update` (`where saldo >= ?`).

## Consequências

- Os comandos sobre o mesmo grupo correm um de cada vez. A espera é curta porque as transações são curtas, mas inclui a resposta do Keycloak.
- Nenhuma regra reconhece no código a "trava antes da leitura": quem prova é o teste de concorrência de cada rota, e a revisão confere a ordem.

Quem mantém: `CommandRacesTest`, `scripts/inventory.py` (rota de comando sem teste marcado com `@Races` reprova), `RaceRoutes`, `FactDiscipline` e `BoundariesTest` (`transactionsBelongToUseCases`, `administrationCommandsCloseThroughTheGate`, `debitsHaveACeiling`).
