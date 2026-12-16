# 0019: toda empresa mantém um administrador, e só ele mesmo larga o papel

Data: 16/12/2026. Situação: aceita.

## Contexto

Só o administrador muda os acessos de uma empresa. Se o último sair, ninguém de dentro consegue devolver o papel a alguém. E há um atalho perigoso: um administrador que rebaixasse outro poderia, em seguida, trocar a senha dele e entrar no lugar dele.

## Decisão

- O papel de administrador só sai, numa edição, pela mão do próprio titular: "Um administrador não tira o papel de outro administrador".
- Nem o titular o larga, e nem a conta é excluída, quando alguma empresa ficaria sem nenhum: "A empresa precisa de ao menos um administrador". Conta removida não conta.
- A senha, o login e o e-mail de um administrador, só ele mesmo altera. O login e o e-mail entram na regra porque levam à recuperação de senha.
- A contagem é feita com o grupo travado ([0009](0009-toda-acao-e-atomica.md)): dois administradores que saem ao mesmo tempo não contam um com o outro.
- As regras moram no domínio, em `AdministratorRole.kt` e `IdentityChange.kt`. A tela não oferece o que elas recusam.

## Consequências

- A empresa nunca fica sem quem administre os acessos.
- Tirar o papel de um administrador que não colabora só é possível excluindo a conta dele, o que exige administrar todas as empresas de que ele participa.
- O Financeiro não troca a senha que um administrador perdeu: isso fica com a recuperação de senha do login, ou com quem opera o Keycloak.

Quem mantém: `AdministratorRoleTest`, `IdentityChangeTest`, `PersonAdministrationTest`, `UserAdministrationTest` (`theLastAdministratorNeitherLeavesNorDropsTheRole`, `anAdministratorCannotTakeOverTheAccountOfAnother`) e `CommandRacesTest.twoAdministratorsLeavingTogetherKeepOne`.
