# Como cadastrar um cliente do ERP

Um cliente que já usa o ERP entra no Financeiro com o login que tem lá ([ADR 0029](adr/0029-pessoas-mantidas-no-erp.md)). Quem o cadastra é o `scripts/onboard_tenant.py`, no servidor, na conta que roda os serviços. O script só serve para esse caso: não há cadastro pronto para o cliente com pessoas próprias.

## Antes

- O Keycloak do ERP e o banco do Financeiro, com as migrações aplicadas, estão no ar.
- Os nomes e o e-mail não têm barra invertida.
- Quem vai administrar a empresa já tem um login ativo no ERP.
- O token do realm dura até 300 segundos: é o tempo que alguém desligado no ERP ainda fica no Financeiro.
- O arquivo de configuração da instalação tem estas variáveis:

| Variável | O que é |
|---|---|
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | O banco, com a conta da API, que só lê e grava dados |
| `FINANCE_DIRECTORY_BASE` | O endereço do Keycloak visto do servidor, com `/auth` se ele usar |
| `FINANCE_DIRECTORY_SECRETS` | A pasta dos segredos, um arquivo por realm |
| `LOGIN_ORIGIN` | A origem do login, a mesma que a política da página libera ([ADR 0028](adr/0028-o-login-volta-sempre-para-a-raiz.md)) |

## A sessão do kcadm

O script usa uma sessão já aberta de quem administra o Keycloak. O `--server` do login tem de ser idêntico a `FINANCE_DIRECTORY_BASE`, sem barra no fim: a sessão é guardada por endereço, e `localhost` não é o mesmo que `127.0.0.1`. Não escreva a senha nem o segredo no comando: o `kcadm` os pede.

- **Com um administrador do realm `master`**, use `--user CONTA`.
- **Sem administrador permanente**, crie um cliente temporário. O Keycloak precisa estar parado enquanto o comando roda, e o login do ERP para junto: combine a hora.

```bash
read -rs SEGREDO && export SEGREDO
kc.sh bootstrap-admin service --client-id cadastro-temporario --client-secret:env=SEGREDO
# suba o Keycloak de novo e abra a sessão; ele pede o mesmo segredo
kcadm.sh config credentials --config ~/kcadm-cadastro.config --server http://127.0.0.1:PORTA/auth --realm master --client cadastro-temporario
```

No fim, apague o cliente temporário e a sessão:

```bash
kcadm.sh get clients --config ~/kcadm-cadastro.config -r master -q clientId=cadastro-temporario --fields id
kcadm.sh delete clients/ID --config ~/kcadm-cadastro.config -r master
rm ~/kcadm-cadastro.config
unset SEGREDO
```

## O cadastro

Rode na conta que roda os serviços, nunca como root, com o Python 3.6 ou mais novo. Sem `--apply`, o script só confere e mostra o que faria. Leia o plano e repita o comando com `--apply`.

```bash
python3 scripts/onboard_tenant.py --kcadm CAMINHO/kcadm.sh --config ~/kcadm-cadastro.config --env CAMINHO/api.env \
    --issuer https://erp.exemplo.com.br/auth/realms/REALM --web-origin https://financeiro.exemplo.com.br \
    --group exemplo --name "Grupo Exemplo" --company exemplo-matriz --company-name "Matriz" --admin-login LOGIN
```

O script confere tudo, ensaia a gravação no banco e a desfaz, e diz o que vai fazer. Com `--apply`, então:

1. Grava o segredo novo em `<realm>.secret`, que só o dono lê.
2. Cria no realm o `financeiro-web`, que devolve a pessoa só à raiz do endereço e não leva no token os papéis que ela tem no ERP, e o `financeiro-directory`, que recebe só `view-users` e `query-users`. Se o Keycloak tiver o escopo `kc-admin-api`, o segundo também o recebe.
3. Entra como a API entraria, confere que o token só tem papéis de leitura e procura o login de quem administra.
4. Grava no banco o grupo, o cliente com `people_source` igual a `shared`, a empresa e quem a administra.

Ele nunca cria realm, pessoa ou senha, não altera um cliente que já existe com outra configuração e não toca nos do ERP.

O que ele não confere num cliente que já existe: os escopos a mais, nos dois, e os mapeadores a mais no `financeiro-directory`. Se alguém mexeu neles à mão, revise no Keycloak.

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

Preencha `suspended_at` na linha do cliente em `tenant`. O pedido seguinte já é recusado, e o login do ERP continua como está. Rodar o script não reativa o cliente: ele avisa que o cadastro está completo e suspenso.
