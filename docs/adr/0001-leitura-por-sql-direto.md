# 0001: A consulta sai por SQL direto para o tipo da resposta; o comando passa pelo domínio

Data: 15/12/2026. Situação: aceita.

## Contexto

As telas são listas e relatórios. Montar os objetos completos do domínio para mostrar uma linha de cada um custa muitas consultas e não protege regra nenhuma, porque a leitura não muda nada.

## Decisão

- **Consulta:** o repositório lê o banco e devolve o tipo da resposta, pronto. `JdbcAccounts.page` devolve a página de pessoas, e `JdbcAuditLog.history`, as linhas do histórico já com o nome de quem agiu.
- **Comando:** o serviço carrega o registro, aplica a regra do `domain` e grava. É ele que abre a transação e segura a trava ([0009](0009-toda-acao-e-atomica.md)).
- As interfaces de leitura e de gravação ficam em `application`; o SQL, só em `adapters/persistence`.
- Não há banco de leitura nem barramento de consultas: as duas coisas usam o mesmo banco.

## Consequências

- Uma lista custa uma ou duas consultas, e não uma por linha.
- O tipo da resposta pode diferir do registro do domínio. Quando um valor mostrado depende de regra de negócio, a conta continua no domínio, e não no SQL.
- Uma consulta só cita tabelas do próprio contexto.

Quem mantém: `BoundariesTest` (`sqlStaysInPersistenceAdapters`, `mappersOnlyReadColumns`, `noQueryInALoop`), `TableOwnershipTest.onlyTheOwnerQueriesItsTables` e, nos testes de banco, `QueryChecks`, que reprova a leitura repetida por linha e a que varre uma tabela que cresce.
