# 0009: O comando trava o que decide antes de ler e grava tudo ou nada

Data: 15/12/2026. Situação: aceita.

## Contexto

Um comando lê, decide e grava. Se dois decidem ao mesmo tempo sobre os mesmos dados, cada um decide com um dado que o outro está mudando: dois administradores saem juntos e a empresa fica sem nenhum, o duplo clique cria dois cadastros.

## Decisão

- O comando trava o que decide **antes da primeira leitura que decide**, e grava tudo na mesma transação. As gravações usam `READ COMMITTED`: depois da trava, cada leitura enxerga o último estado gravado.
- A trava é sempre a mesma para quem decide sobre o mesmo dado. Na administração de acessos é a linha do grupo (`AdministrationGate.lockedGroup`); um contexto sem linha natural para travar usa a da empresa (`CompanyLock`).
- A edição manda a revisão que a pessoa leu. Se outra gravação veio antes, a resposta é 409, "Este cadastro mudou; recarregue antes de salvar."
- Repetir um comando cuja resposta se perdeu devolve o que já foi gravado, sem novo histórico nem novo aviso:
  - na **criação**, pela chave sorteada na tela (`replayedCreation`);
  - na **edição**, quando a revisão gravada é a seguinte à que a pessoa leu e o cadastro já é tudo o que ela pede (`replayedEdit`). O agregado diz o que compara, e compara tudo o que o pedido manda. Se o gravado é outro, ou já teve outra edição, vale o 409. A senha não se compara: a edição que traz uma nunca é repetição, porque confirmar diria que vale uma senha que outro administrador pode ter trocado. Dar a senha de novo, depois de recarregar, não faz mal;
  - na **exclusão**, quando o histórico diz que foi esta pessoa quem excluiu. Para as outras, e para o id que nunca existiu ou é de outra empresa, a resposta é 404.
- O sistema externo muda por último. O login, que fica no Keycloak ([0008](0008-login-por-cliente.md)), só é alterado depois das gravações, e a recusa dele desfaz a transação. A exceção é a criação de uma pessoa: o login vem antes, porque a conta nasce ligada ao identificador que o Keycloak devolve. Se a gravação falha depois, sobra um login sem conta, que não entra em empresa nenhuma, e repetir o pedido retoma o mesmo login.
- No impasse entre duas gravações (erro 1213), o banco desfaz uma delas inteira. A resposta é 503 e pede para tentar de novo: nada foi gravado nele, e repetir é seguro. A exceção vai ao log como aviso, para uma ordem de travas invertida aparecer. A espera esgotada por uma trava (erro 1205) e o limite de 30 segundos por consulta não entram aqui: continuam em 500.
- Baixa de saldo, quando existir, confere o teto no próprio `update` (`where saldo >= ?`).

## Consequências

- Os comandos sobre o mesmo grupo correm um de cada vez. A espera é curta porque as transações são curtas, mas inclui a resposta do Keycloak.
- A repetição da edição não procura a primeira: se outra pessoa já tinha gravado exatamente o mesmo, a resposta também é o cadastro, e nada se perde com isso.
- Nenhuma regra reconhece no código a "trava antes da leitura": quem prova é o teste de concorrência de cada rota, e a revisão confere a ordem.

Quem mantém: `WebErrorsTest` (`aLockFailureAsksToTryAgain`), `RevisionTest`, `PartiesTest` e `UserAdministrationTest` (a repetição não dobra histórico nem fato), `CommandRacesTest`, `scripts/inventory.py` (rota de comando sem teste marcado com `@Races` reprova), `RaceRoutes`, `FactDiscipline` e `BoundariesTest` (`transactionsBelongToUseCases`, `administrationCommandsCloseThroughTheGate`, `debitsHaveACeiling`).
