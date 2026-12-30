# Como cadastrar um cliente do ERP

Um cliente que já usa o ERP entra no Financeiro com o login que tem lá ([ADR 0029](adr/0029-pessoas-mantidas-no-erp.md)). Quem o cadastra é o `scripts/onboard_tenant.py`, copiado para o servidor, na conta que roda os serviços. O script só serve para esse caso: não há cadastro pronto para o cliente com pessoas próprias.

## Antes

- O Keycloak do ERP e o banco do Financeiro, com as migrações aplicadas, estão no ar.
- **Na produção, os bancos do ERP e do login têm cópia de agora.** O cadastro mexe no realm do ERP. Rode `systemctl --user start erp-backup.service`, o serviço de backup do ERP, e confira em `~/erp-runtime/backup` os dois arquivos do dia, `erp-<data>.sql.gz` e `login-<data>.sql.gz`, e o `ultimo-erro.log` vazio. A cópia é o último recurso: para voltar atrás, use [Desfazer](#desfazer), que não perde o que os outros fizeram no login.
- Os nomes e o e-mail não têm barra invertida.
- Quem vai administrar a empresa já tem um login ativo no ERP.
- O token do realm dura até 300 segundos: é o tempo que alguém desligado no ERP ainda fica no Financeiro.
- O arquivo de configuração da instalação, o `api.env` de [como publicar](deploy.md#no-servidor), tem estas variáveis:

| Variável | O que é |
|---|---|
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | O banco, com a conta da API, que só lê e grava dados |
| `FINANCE_DIRECTORY_BASE` | O endereço do Keycloak visto do servidor, com `/auth` se ele usar |
| `FINANCE_DIRECTORY_SECRETS` | A pasta dos segredos, um arquivo por realm |
| `LOGIN_ORIGIN` | A origem do login, a mesma que a política da página libera no `connect-src` do `.htaccess` ([ADR 0028](adr/0028-o-login-volta-sempre-para-a-raiz.md)) |

## A sessão do kcadm

O script usa uma sessão já aberta de quem administra o Keycloak. O `--server` do login tem de ser idêntico a `FINANCE_DIRECTORY_BASE`, sem barra no fim: a sessão é guardada por endereço, e `localhost` não é o mesmo que `127.0.0.1`. Não escreva a senha nem o segredo no comando: o `kcadm` os pede.

### Sem parar nada: uma conta do realm do ERP

Serve a conta que tem, no realm do ERP, o papel `realm-admin` do cliente `realm-management`. Ela administra só esse realm, e é com uma conta assim que o `scripts/check_onboarding.py` prova o cadastro no CI, no Keycloak 26.8.4. Na 26.6.1, este caminho só foi conferido no guia e no código.

```bash
kcadm.sh config credentials --config ~/kcadm-cadastro.config --server http://127.0.0.1:PORTA/auth --realm REALM --user CONTA
```

Um administrador permanente do realm `master` também serve, com `--realm master`. No fim do cadastro, apague a sessão com `rm ~/kcadm-cadastro.config`.

### Sem conta que administre: um cliente temporário

O Keycloak precisa estar parado enquanto o comando roda, e o login do ERP para junto: combine a hora. O comando recebe a mesma configuração com que o serviço sobe, como a do banco. Sem ela, ele grava em outro banco, e o cliente não aparece. Nenhum comando desta seção foi exercitado ainda: ensaie no staging antes.

1. Pare o serviço do Keycloak.
2. Crie o cliente. Os parênteses deixam a configuração do serviço só nesse comando:

   ```bash
   read -rs SEGREDO && export SEGREDO
   (
     set -a
     . CAMINHO/kc.env   # e cada um dos outros arquivos do serviço
     set +a
     CAMINHO/kc.sh bootstrap-admin service --optimized --client-id cadastro-temporario --client-secret:env=SEGREDO
   )
   ```

   - Carregue todos os arquivos de `EnvironmentFile` do serviço, na mesma ordem, exporte as linhas `Environment=` e repita as opções de execução que estiverem na linha do `start`. O `systemctl --user cat SERVICO` mostra os dois.
   - O shell interpreta espaço e sinais como `$`, `&`, `;`, `|`, `<`, `>`, `(`, `\` e crase. O valor com qualquer caractere que não seja letra, número ou `-_./:=` precisa estar entre aspas simples no arquivo, que o systemd também aceita.
   - Use `--optimized` se o serviço sobe com `start --optimized`. Sem ela, o comando pode refazer a compilação do Keycloak e mudar a partida seguinte.
3. Suba o serviço e abra a sessão; o `kcadm` pede o mesmo segredo:

   ```bash
   kcadm.sh config credentials --config ~/kcadm-cadastro.config --server http://127.0.0.1:PORTA/auth --realm master --client cadastro-temporario
   ```
4. No fim do cadastro, apague o cliente temporário e a sessão:

   ```bash
   kcadm.sh get clients --config ~/kcadm-cadastro.config -r master -q clientId=cadastro-temporario --fields id
   kcadm.sh delete clients/ID --config ~/kcadm-cadastro.config -r master
   rm ~/kcadm-cadastro.config
   unset SEGREDO
   ```

## O cadastro

Rode na conta que roda os serviços, nunca como root, com o Python 3.6 ou mais novo. Sem `--apply`, o script só confere e mostra o que faria. Leia o plano e repita o comando com `--apply`. No staging, as pastas são as do [staging](deploy.md).

```bash
python3 ~/.local/lib/lufan-financeiro/onboard_tenant.py --kcadm CAMINHO/kcadm.sh --config ~/kcadm-cadastro.config \
    --env ~/.config/lufan-financeiro/api.env \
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

Preencha `suspended_at` na linha do cliente em `tenant`. O pedido seguinte já é recusado, e o login do ERP continua como está. Rodar o script não reativa o cliente: ele avisa, já no plano, que o cliente está suspenso.

## O item no menu do ERP

O ERP só mostra o item do Financeiro no cliente que tem o endereço gravado em `tenant.finance_url`, no banco **do ERP** do mesmo ambiente. Grave-o por último, com o Financeiro conferido:

```sql
update tenant set finance_url='https://financeiro.exemplo.com.br' where group_id='GRUPO_NO_ERP';
```

Com `finance_url=null`, o item some das telas abertas em até 10 segundos. O Financeiro continua no ar para quem tem o endereço.

## Desfazer

Tira o Financeiro de um cliente sem tocar no resto do ERP. Os comandos ainda não foram exercitados: ensaie no staging antes. Para cortar o acesso na hora, [suspenda](#suspender) primeiro.

1. **Menu.** No banco do ERP, `finance_url=null`, [como acima](#o-item-no-menu-do-erp).
2. **Realm.** Confira no banco do Financeiro se outro cliente entra pelo mesmo realm, com `select group_id from tenant where realm='REALM';`. Se houver, os dois clientes do login e o segredo também são dele: pule para o passo 4. Se não, apague no realm só o `financeiro-web` e o `financeiro-directory`, com a [sessão do kcadm](#a-sessão-do-kcadm) aberta. Os do ERP, como o `erp-web` e o `erp-directory`, ficam.

   ```bash
   kcadm.sh get clients --config ~/kcadm-cadastro.config -r REALM -q clientId=financeiro-web --fields id,clientId
   kcadm.sh get clients --config ~/kcadm-cadastro.config -r REALM -q clientId=financeiro-directory --fields id,clientId
   kcadm.sh delete clients/ID --config ~/kcadm-cadastro.config -r REALM
   ```

   Confira o `clientId` antes de cada `delete`. Para só desativar, use `kcadm.sh update clients/ID` com `-s enabled=false` e as mesmas opções. O cadastro recusa um cliente desativado, então reative-o antes de rodar de novo.
3. **Segredo.** Apague `~/.config/lufan-financeiro/directory/<realm>.secret`.
4. **Banco do Financeiro.** As linhas do cadastro só saem se ninguém usou o sistema. Se `select count(*) from access_audit where group_id='exemplo';` não der zero, [suspenda](#suspender) e pare aqui: o histórico fica, e ele precisa do cadastro. Se der zero, grave num arquivo:

   ```sql
   start transaction;
   delete from user_policy where group_id='exemplo';
   delete from account where group_id='exemplo';
   delete from company where group_id='exemplo';
   delete from tenant where group_id='exemplo';
   delete from business_group where id='exemplo';
   commit;
   ```

   Rode-o com `mariadb -h 127.0.0.1 -u CONTA -p BANCO < ARQUIVO`, com a conta da API. Pelo arquivo, o primeiro erro encerra tudo antes do `commit`, e nada muda. O banco recusa apagar a empresa que já tem perfil, pessoa, plano de contas, conta ou título: nesse caso, suspenda.
