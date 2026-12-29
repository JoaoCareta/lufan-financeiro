# 0024: Um título só, com natureza

Data: 28/12/2026. Situação: aceita.

## Contexto

Uma conta a pagar e uma a receber têm os mesmos dados, as mesmas parcelas e as mesmas regras de vencimento, saldo e cancelamento. Muda quem pode ser o parceiro e em que conta do plano cada uma entra. Mas quem paga as contas nem sempre pode ver o que a empresa recebe. E quem perde a resposta de um lançamento em parcelas o reenvia, sem poder lançar tudo de novo.

## Decisão

- **O título (`Title`) é um só, numa tabela só, com a natureza (`TitleKind`) fixa desde o lançamento.** O que difere entre as duas fica em `Classification`.
- **São dois módulos de permissão e dois controladores.** `payables` e `receivables` têm rotas iguais, cada uma com a natureza e a permissão dela. O id de um título da outra natureza não existe ali: responde 404.
- **Cada parcela é um título, e o parcelamento não tem tabela.** `plan_id` é a chave do pedido que lançou, a mesma em todas as parcelas. O pedido repetido se reconhece refazendo o parcelamento e comparando com o gravado.
- **A revisão conta as edições e o cancelamento, e a liquidação não.** Assim o reenvio do lançamento continua reconhecível depois que uma parcela foi liquidada.
- **A situação não é gravada.** Ela sai do saldo e do motivo do cancelamento. O vencido também não: depende do dia da empresa, e vai na resposta como `overdue`.
- **O cancelamento leva a revisão lida.** Quem cancela não derruba uma edição que não viu.
- **Lançar, editar e cancelar entram no histórico, uma linha por pedido.** A do parcelamento fica na primeira parcela e diz quantas são: a tabela não guarda autor, e quem lançou não se recupera depois.

## Consequências

- Uma regra nova de título se escreve uma vez, e vale para as duas naturezas.
- Toda consulta filtra pela natureza. A que a esquecesse mostraria a quem paga o que a empresa recebe.
- O reenvio do lançamento depois que uma parcela foi editada ou cancelada é recusado com 409, porque já não descreve o que está gravado.
- As parcelas não se editam nem se cancelam juntas: cada uma é um título.

Quem mantém: `TitlesTest.aTitleOfTheOtherKindDoesNotExist`, `TitlesTest.whoOnlySeesReceivablesIsRefusedAtPayables`, `TitlesTest.aLostAnswerIsRepeatedAfterASettlement`, `TitlesTest.issuingAndEditingEnterTheHistoryOnce`, `InstallmentPlanTest.aReplayRebuildsTheSamePlan` e `TitleRacesTest.aCancellationAndAnEditNeverBothHold`.
