# 0008: Cada cliente entra pelo próprio emissor, e a tela pergunta à API onde fica o login

Data: 15/12/2026. Situação: aceita.

## Contexto

A mesma instalação atende clientes diferentes, que não podem se enxergar. Suspender um deles precisa valer na hora, sem reiniciar a API. E o login pode ficar em outro endereço que não o do Financeiro.

## Decisão

- Cliente é um grupo de empresas com uma linha na tabela `tenant`: o emissor, que é quem assina os tokens dele, o endereço das chaves, o realm e o endereço web. O login é do Keycloak, um servidor à parte, e o **realm** é a área de um cliente nele, com as próprias contas, senhas e chaves. Nenhum cliente fica em arquivo de configuração.
- A API aceita só tokens de emissores de clientes ativos, para a audiência `financeiro-api`, e consulta o emissor a cada pedido. Uma conta só vale com o emissor do grupo dela.
- Antes do login, a tela pergunta `GET /api/tenant`: a resposta traz o nome do cliente, o realm, o `authUrl`, que é o emissor sem o realm, e o `clientId`, o nome com que a tela se apresenta ao login (`financeiro-web`). A tela usa esse endereço, e nunca supõe que o login está no dela.
- Um endereço desconhecido responde "Empresa não encontrada", sem dizer quais existem. Na instalação com um cliente só, qualquer endereço leva a ele.
- O segredo com que a API administra os logins é um arquivo por realm (`<realm>.secret`).

## Consequências

- Suspender um cliente é atualizar uma linha, e o pedido seguinte já é recusado.
- Um segredo vazado alcança um realm só.
- Um segundo cliente exige endereço próprio: sem `web_host`, ele não é encontrado.
- A política de segurança da página (`infra/nginx.conf`) precisa liberar a conexão com o endereço do login quando ele for outro.

Quem mantém: `TenantLoginsTest`, `TenantAuthenticationTest`, `TenantIsolationTest` e `frontend/tests/tenant.test.ts`.
