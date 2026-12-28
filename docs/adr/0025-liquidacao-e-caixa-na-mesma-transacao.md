# 0025: A liquidação e o caixa mudam na mesma transação

Data: 28/12/2026. Situação: aceita.

## Contexto

Liquidar um título muda duas coisas que têm donos diferentes: o saldo do título, em Títulos, e o dinheiro da conta, na Tesouraria. Se uma for gravada sem a outra, o título aparece pago e o dinheiro não saiu, ou o contrário. Os fatos (`CompanyEvent`) saem depois da gravação, e quem os ouve grava noutra transação: entre as duas, os livros discordam, e a recusa da Tesouraria chegaria tarde.

## Decisão

- **Títulos chama a Tesouraria diretamente, pela porta `Cash`, e não por um fato.** A porta exige a transação de quem chama (`MANDATORY`). A recusa dela, como a da conta inativa, desfaz o comando inteiro, e Títulos nunca a captura.
- **O id da liquidação é o do movimento dela no caixa, e o do estorno, o do movimento de estorno.** A chave estrangeira de `title_settlement` e a de `title_settlement_reversal` apontam para `cash_movement`: o banco não aceita uma liquidação sem o dinheiro. Por isso o caixa é gravado antes.
- **Só o principal baixa do saldo do título.** Pelo caixa passam o principal, os juros e a multa, menos o desconto. O título guarda o quanto ainda se deve, e o caixa, o quanto se moveu.
- **A baixa e a devolução têm o teto no próprio comando.** O domínio confere o saldo sob a trava da empresa, e o `update` só vale se o saldo couber: um erro na regra vira falha, e não saldo negativo.
- **A liquidação e o estorno só aceitam inclusão** ([ADR 0017](0017-lancamento-so-de-inclusao.md)). O estorno é inteiro, um por liquidação, com o dia e o motivo. A liquidação estornada continua na ficha.
- **A liquidação não muda a revisão do título** ([ADR 0024](0024-um-titulo-so-com-natureza.md)). Liquidar não derruba a edição de quem estava com a ficha aberta: com liquidação de pé, o que ela não pode mudar é o valor.

## Consequências

- Em qualquer instante, a soma dos movimentos das liquidações e dos estornos é a que os títulos dizem, e o valor menos o saldo de cada título é o principal das liquidações de pé.
- Títulos depende de `treasury-api`. A Tesouraria não conhece Títulos: o movimento não diz de que título veio, e quem quer saber parte da liquidação, pelo id.
- Uma liquidação errada se corrige com o estorno e outra liquidação, e o extrato mostra as três.
- O estorno devolve dinheiro também à conta já inativa, como o de uma transferência ([ADR 0023](0023-caixa-por-lancamento.md)).

Quem mantém: `SettlementsTest.theBooksAgree`, `SettlementsTest.aRefusalOfTheTreasuryLeavesNothingBehind`, `SettlementsTest.aFailureAfterTheCashUndoesEverything`, `SettlementsTest.theLedgersRefuseUpdateAndDelete`, `SettlementRacesTest.twoSettlementsNeverPassTheBalance`, `BoundariesTest.debitsHaveACeiling` e `PortContractTest.theCashJoinsTheTransactionOfTheCaller`.
