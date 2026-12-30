# 0028: O login volta sempre para a raiz, e a página só fala com o login declarado

Data: 29/12/2026. Situação: aceita.

## Contexto

O login pode ficar em outro endereço que não o da página ([0008](0008-login-por-cliente.md)), num realm que outros sistemas também usam. Duas coisas dependem disso: o endereço para onde o login devolve a pessoa, que o cliente `financeiro-web` do realm precisa aceitar, e a política de segurança da página, que precisa deixar o navegador renovar a sessão lá.

## Decisão

- **Um endereço de volta só:** a origem com a barra (`https://endereço/`), na entrada e no "Sair" (`redirectUri` em `frontend/packages/app/src/main.tsx`). O realm aceita só esse, sem curinga.
- **A tela pedida fica na aba.** `rememberRoute` (`loginReturn.ts`) guarda a query string no `sessionStorage` antes de ir ao login, e `resumeRoute` a devolve ao endereço depois de entrar, uma vez só.
- **O texto guardado não vira endereço.** A tela retomada é lida e remontada pelas rotas da aplicação (`fromSearch` e `toSearch`): a origem nunca muda, e o que não é rota se perde.
- **A origem do login é declarada na instalação**, em `LOGIN_ORIGIN`, e entra no `connect-src` ao lado de `'self'`. Vazia, a página só fala com o próprio endereço. O que não for uma origem, como um curinga ou um endereço com caminho, e o `http://` fora de `localhost` e `127.0.0.1` impedem a página de subir (`infra/login-origin.sh`).
- **O diretório leva o escopo `kc-admin-api`.** O Keycloak passou à 26.8.4, e desde a 26.8.2 a API administrativa dele recusa o cliente sem esse escopo.

## Consequências

- `LOGIN_ORIGIN` e o emissor do cliente, na tabela `tenant`, precisam dizer o mesmo endereço: com um login que a política não libera, a pessoa volta dele e a página avisa "Login indisponível".
- A verificação roda sempre com o login em outra origem, `127.0.0.1` em vez de `localhost`. O ambiente do `up.ps1` fica com o login no endereço da página.
- O login local criado antes desta versão não tem o escopo novo: `./scripts/down.ps1 -Volumes` o refaz.
- Sem o armazenamento do navegador, o login funciona e abre a primeira tela liberada. O link que o e-mail de recuperação de senha abre em outra aba também termina nela.
- Quem abre um link, para na tela de login e digita outro endereço sem tela na mesma aba entra na tela do link.

Quem mantém: `frontend/tests/login-return.test.tsx`, `frontend/tests/tenant.test.ts`, a jornada do login em outro endereço, em `frontend/e2e/access.spec.ts`, e `ProxyTest` e `RealmTest`, em `scripts/test_infrastructure.py`.

## Documentação

- [Keycloak: adaptador JavaScript](https://www.keycloak.org/securing-apps/javascript-adapter): o `redirectUri` do `init` vale para o login e o logout, e os endereços aceitos devem ser os mais específicos possíveis.
- [Keycloak: guia de atualização](https://www.keycloak.org/docs/latest/upgrading/index.html): o cliente próprio que usa a API administrativa precisa do escopo `kc-admin-api`, ou recebe 401.
- [RFC 9700](https://www.rfc-editor.org/rfc/rfc9700.html), seção 2.1: o servidor compara o endereço de volta por igualdade.
- [MDN: connect-src](https://developer.mozilla.org/en-US/docs/Web/HTTP/Reference/Headers/Content-Security-Policy/connect-src): a diretiva limita os endereços que o `fetch` da página alcança.
- [Imagem do nginx](https://hub.docker.com/_/nginx): os arquivos de `/etc/nginx/templates` recebem as variáveis de ambiente ao subir.
