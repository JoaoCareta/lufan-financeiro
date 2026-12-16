# 0005: Uma visão do banco lê outro contexto só pelas visões que ele publica

Data: 15/12/2026. Situação: aceita.

## Contexto

As fronteiras do código não valem dentro do banco: uma visão (`create view`) pode juntar tabelas de qualquer contexto. Mudar uma coluna de um quebraria o outro sem que nenhum teste de código avisasse.

## Decisão

- Um contexto pode publicar visões de leitura, que são para o banco o que a `api` é para o código. Hoje há uma: `account_display`, do Acesso, com o nome de cada conta e o aviso de conta removida.
- Uma visão lê as tabelas do próprio dono e as visões publicadas dos outros, nunca as tabelas alheias.
- O repositório continua preso às tabelas e visões do próprio contexto. A visão publicada serve às visões dos outros, e não ao SQL deles.

## Consequências

- O dono muda as tabelas dele à vontade, desde que a visão publicada mantenha as colunas.
- Publicar uma visão é decisão explícita: ela entra na lista `published` do `TableOwnershipTest`.

Quem mantém: `TableOwnershipTest` (`viewsReadOtherContextsOnlyThroughPublishedViews`, `onlyTheOwnerQueriesItsTables`, `everyTableHasExactlyOneOwner`).
