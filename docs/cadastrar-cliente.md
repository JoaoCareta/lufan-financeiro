# Como cadastrar um cliente do ERP

Um cliente que já usa o ERP entra no Financeiro com o login que tem lá ([ADR 0029](adr/0029-pessoas-mantidas-no-erp.md)). Quem o cadastra é o `scripts/onboard_tenant.py`, no servidor, na conta que roda os serviços. O script só serve para esse caso: não há cadastro pronto para o cliente com pessoas próprias.

## Antes

- O Keycloak do ERP e o banco do Financeiro, com as migrações aplicadas, estão no ar.
- Quem vai administrar a empresa já tem um login ativo no ERP.
- O token do realm dura até 300 segundos: é o tempo que alguém desligado no ERP ainda fica no Financeiro.
- O arquivo de configuração da instalação, o `api.env` de [como publicar](deploy.md#no-servidor), tem estas variáveis:

| Variável | O que é |
|---|---|
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | O banco, com a conta da API, que só lê e grava dados |
| `FINANCE_DIRECTORY_BASE` | O endereço do Keycloak visto do servidor, com `/auth` se ele usar |
| `FINANCE_DIRECTORY_SECRETS` | A pasta dos segredos, um arquivo por realm |
| `LOGIN_ORIGIN` | A origem do login, a mesma que a política da página libera no `connect-src` do `.htaccess` ([ADR 0028](adr/0028-o-login-volta-sempre-para-a-raiz.md)) |

## O cadastro

Abra a sessão do `kcadm` sem escrever a senha no comando: ele a pede. Depois rode o script com Python 3.10 ou mais novo.

```bash
kcadm.sh config credentials --config ~/kcadm-cadastro.config --server http://127.0.0.1:PORTA/auth --realm master --user CONTA
python3 scripts/onboard_tenant.py --kcadm CAMINHO/kcadm.sh --config ~/kcadm-cadastro.config --env CAMINHO/api.env \
    --issuer https://erp.exemplo.com.br/auth/realms/REALM --web-origin https://financeiro.exemplo.com.br \
    --group exemplo --name "Grupo Exemplo" --company exemplo-matriz --company-name "Matriz" --admin-login LOGIN
rm ~/kcadm-cadastro.config
```

O script confere tudo, ensaia a gravação no banco e a desfaz, diz o que vai fazer e só então faz:

1. Grava o segredo novo em `<realm>.secret`, que só o dono lê.
2. Cria no realm o `financeiro-web`, que devolve a pessoa só à raiz do endereço, e o `financeiro-directory`, que recebe só `view-users` e `query-users`. Se o Keycloak tiver o escopo `kc-admin-api`, o segundo também o recebe.
3. Entra como a API entraria, confere que o token só tem papéis de leitura e procura o login de quem administra.
4. Grava no banco o grupo, o cliente com `people_source` igual a `shared`, a empresa e quem a administra.

Ele nunca cria realm, pessoa ou senha, não altera um cliente que já existe com outra configuração e não toca nos do ERP.

## Quando ele recusa

Uma recusa da conferência vem antes de qualquer mudança. As que pedem uma decisão:

- **"O login fica em …, e LOGIN_ORIGIN diz …"**: a página não alcançaria o login. Corrija o que estiver errado, o `--issuer` ou a configuração.
- **"O token dura … segundos"**: diminua a duração no realm, com o responsável pelo ERP.
- **"já existe no realm com outra configuração"** ou **"papéis além da leitura"**: alguém criou ou mudou o cliente à mão. Confira de quem ele é antes de mexer.
- **"dados diferentes dos já gravados em: …"**: o banco já tem outro cadastro com esse id, endereço ou login, um cliente com pessoas próprias (`own`) ou uma empresa que outra pessoa administra. O script não troca nada disso.

Se ele parar depois de dizer o que vai fazer, o realm pode ter ficado pela metade, e o banco, sem o cliente: ninguém entra ainda. Corrija a causa e rode de novo o mesmo comando.

## Rodar de novo

Repetir o comando só cria o que falta. Rode de novo:

- **Depois de atualizar o Keycloak para a 26.8.2 ou mais nova.** A atualização cria o escopo `kc-admin-api` no realm, mas não o dá ao `financeiro-directory`, e a inclusão de pessoas responde "Diretório de identidades indisponível." até ele o receber.
- **Para incluir outra empresa do mesmo grupo**, com outro `--company` e outro `--company-name`.
- **Se o arquivo do segredo se perder**: ele volta com o segredo que está no Keycloak.

Em `--admin-login`, use alguém que administre a empresa hoje.

## Suspender

Preencha `suspended_at` na linha do cliente em `tenant`. O pedido seguinte já é recusado, e o login do ERP continua como está.
