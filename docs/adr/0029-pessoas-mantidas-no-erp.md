# 0029: O cliente que divide o login com o ERP mantém as pessoas lá, e o Financeiro só decide o acesso

Data: 29/12/2026. Situação: aceita.

## Contexto

O Financeiro é separado do ERP ([0015](0015-sistema-separado-do-erp.md)), mas um cliente pode usar os dois com o mesmo login, no mesmo realm. O login é um só; o cadastro da pessoa, se mudasse nos dois lados, teria dois donos: excluir alguém daqui desligaria o acesso dela ao ERP, e a senha dada aqui trocaria a de lá.

## Decisão

- **Cada cliente diz onde cadastra as pessoas**, na coluna `people_source` do `tenant`: `own`, aqui, como sempre foi e é o padrão; ou `shared`, no ERP.
- **Em `shared`, o login é só lido.** Incluir procura no diretório o login exato e ativo e liga a conta nova ao assunto dele, com o nome e o e-mail de lá. Nome, login, e-mail e senha não mudam por aqui. Excluir tira a pessoa do Financeiro e deixa o login como está.
- **O acesso é sempre daqui.** O papel, o perfil e as regras pessoais seguem iguais nas duas origens.
- **A regra fica num lugar só.** O domínio decide (`PeopleSource`), e o `PersonIdentity` é o único que fala com o diretório: toda gravação passa por `writable`, que recusa em `shared`. A segunda barreira é o cliente do diretório, que em `shared` só recebe `view-users` e `query-users`: mesmo com defeito aqui, o Keycloak recusa a gravação. Quem o cria assim é o `scripts/onboard_tenant.py`, que recusa o que já existir com outro papel ([como cadastrar um cliente](../cadastrar-cliente.md)).
- **Quem volta ganha uma conta nova.** O assunto do login é de uma conta só, e aqui ele sobrevive à exclusão. Ao incluir de novo, a conta removida entrega o assunto à nova e continua no histórico com o nome que tinha.

## Consequências

- Quem muda de nome, login ou e-mail no ERP continua entrando, porque a conta se liga ao assunto e não ao login, mas o cadastro daqui mostra o dado antigo.
- Quem é desligado no ERP perde o Financeiro em até 5 minutos, a validade do token já emitido.
- O que a pessoa fez antes de ser excluída passa a ser lido pela conta nova, que é da mesma pessoa: o autor de um registro é o assunto do login, e não o id da conta.
- Se alguém troca de login no ERP e outra pessoa recebe o antigo, a inclusão da segunda é recusada até a primeira ser excluída daqui: a conta guarda o login com que entrou, ele não se repete, e a exclusão o libera. Se a primeira continua na equipe, é incluída de novo com o login atual.
- De `own` para `shared`, as contas continuam ligadas ao mesmo login. O caminho de volta não vale: um cliente `shared` não volta para `own` enquanto tiver contas ligadas a logins do ERP, porque a partir daí a edição e a exclusão gravariam naqueles logins. O sistema não confere isso: quem troca a coluna confere antes.

Quem mantém: `SharedPeopleTest`, com um diretório que reprova o teste a qualquer gravação; `DirectoryIdentityTest`, para a busca; `EnumColumnsTest` e `AccessSchemaTest`, para a coluna; `frontend/tests/user-administration.test.tsx`, para a tela; `scripts/test_onboard_tenant.py`, para o cadastro do cliente e os papéis do diretório; e `scripts/check_onboarding.py`, no estágio `Operations`, que prova os dois num Keycloak de verdade.

## Documentação

- [Keycloak: API de administração](https://www.keycloak.org/docs-api/latest/rest-api/index.html): em `GET /admin/realms/{realm}/users`, `exact=true` compara o usuário inteiro, e a resposta breve ainda traz `enabled`, o nome e o e-mail.
- [Keycloak: permissões de administração](https://www.keycloak.org/docs/latest/server_admin/index.html): `query-users` e `view-users` dão a busca e a leitura; só `manage-users` grava. O `view-users` já inclui `query-users` e `query-groups`.
- [MariaDB: ENUM](https://mariadb.com/docs/server/reference/data-types/string-data-types/enum): a coluna só guarda um dos valores da lista; no modo estrito, outro valor é erro.
