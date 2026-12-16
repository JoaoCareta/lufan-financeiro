# 0003: O acesso vale por empresa: administrador, regra pessoal e perfil, e a rota que não se declara é negada

Data: 15/12/2026. Situação: aceita.

## Contexto

Uma pessoa pode trabalhar em várias empresas do mesmo grupo, que é o conjunto de empresas de um cliente, com papéis diferentes em cada uma. O CPF, o CNPJ e os contatos de um parceiro não podem aparecer para todo mundo que consulta a lista. E uma rota nova, escrita às pressas, não pode nascer aberta.

## Decisão

O que a conta alcança numa empresa é uma `Authority`, decidida nesta ordem:

1. **Administrador** alcança tudo. Só ele alcança as permissões `admin.*`.
2. **Regra pessoal** permite ou nega uma permissão, e vence o perfil.
3. **Perfil de acesso** dá o resto.

Uma permissão só vale junto com as que ela exige no `PermissionCatalog`. Toda ação exige a consulta do módulo, e "Cadastrar e alterar" exige também o campo protegido "Documentos e contatos": quem não vê um campo o apagaria ao salvar.

A rota diz o que exige:

- `@RequiresAction(...)` confere a permissão antes de ler o corpo do pedido;
- `@CompanyRoutes(...)`, no controller, diz de que módulo são os registros; sem ela, o pedido é negado;
- `@ScopedProjection` marca a rota que esconde os campos protegidos um a um. Sem a marca, a rota devolve o registro completo e exige todos os campos do módulo.

Os outros contextos usam a interface `Authorizer`. O servidor confere a permissão em todo pedido; a tela usa a lista `actions` da empresa só para não mostrar o que seria recusado.

## Consequências

- Esquecer uma marca nega o acesso em vez de abrir.
- Uma permissão escrita errada não compila, nem no back-end nem na tela.
- Para saber por que alguém alcança algo, é preciso olhar três fontes. O cadastro da pessoa mostra o resultado em "Acesso efetivo".

Quem mantém: `AuthorityTest`, `AccessDecisionsTest`, `CompanyProjectionGuardTest`, `CompanyFieldProjectionTest`, `PermissionKeysTest` e `BoundariesTest` (`everyRouteDeclaresItsAuthorization`, `companyRoutesDeclareTheirModule`).
