# Como publicar

O Financeiro roda na mesma hospedagem do ERP, com tudo separado dele, em dois ambientes ([ADR 0030](adr/0030-o-servidor-busca-a-versao-aprovada-no-staging.md)). Do ERP ele usa só o login.

| | Produção | Staging |
|---|---|---|
| Endereço | `financeiro.mundoeduk.lufan.com.br` | `staging-financeiro.mundoeduk.lufan.com.br` |
| Login, do ERP | `mundoeduk.lufan.com.br` | `staging.mundoeduk.lufan.com.br` |
| Pasta pública | `~/public_html/financeiro` | `~/public_html/staging-financeiro` |
| API | `financeiro-api`, porta 38082 | `financeiro-api-staging`, porta 38182 |
| Memória máxima | 512 MB | 384 MB |
| Configuração, em `~/.config/` | `lufan-financeiro` | `lufan-financeiro-staging` |
| Versões e log, em `~/.local/share/` | `lufan-financeiro` | `lufan-financeiro-staging` |
| Scripts e Java, em `~/.local/lib/` | `lufan-financeiro` | `lufan-financeiro-staging` |
| Pacote no Actions | `financeiro-production-<tentativa>` | `financeiro-staging-<tentativa>` |

Esses valores estão em `SITES`, no `scripts/deploy_release.py`, e nos arquivos de [`infra/production`](../infra/production) e [`infra/staging`](../infra/staging). O `test_server_files.py` reprova se um lado mudar sem o outro.

## Do merge à produção

1. O merge do PR termina a **Verificação final**, e o job **Deploy staging** oferece o pacote. O servidor o busca, ativa e publica o recibo; o job então confere a API, o emissor do login, os arquivos e os cabeçalhos de segurança pelo endereço público.
2. Valide no endereço do staging. O repositório é público: prints e respostas com dados de cliente ficam fora do GitHub.
3. Aprove o **Deploy Financeiro**, na mesma execução. O job confirma que o staging ainda tem aquela versão e entrega o mesmo pacote à produção.

Com mais de uma execução à espera, aprove só a mais recente e cancele as outras: a anterior falha, porque o staging já tem a versão seguinte. Se o **Deploy staging** falhar, a produção não é oferecida. A espera pela aprovação vale 30 dias.

Um push direto na `master`, sem PR, não é publicado.

## Quando falha

Para repetir, use sempre **Re-run failed jobs**, que reaproveita o que já foi verificado. **Re-run all jobs** não serve: ele compila outro pacote com o mesmo número de execução, e o servidor, que já guardou o dessa execução, não o instala, mas o recibo sairia em nome dele. Para outro pacote, faça outro merge.

- **A versão não ficou pronta em 120 segundos.** O servidor devolve a anterior sozinho, e o job termina em erro depois de dez minutos sem o recibo. Enquanto o job espera, o servidor tenta de novo a cada 30 segundos: cancele a execução se a causa já for conhecida. O motivo está em `api.log`, na pasta das versões; a API escreve por cima do começo do arquivo a cada partida. Se nem a anterior ficar pronta, o servidor continua reiniciando-a: pare o `financeiro-pull-release.timer` do ambiente enquanto investiga e ligue-o de novo no fim.
- **"O servidor não confirmou esta versão em dez minutos".** Veja `systemctl --user status` do `financeiro-pull-release` do ambiente. Corrija e repita.
- **"estes cabeçalhos não são os do .htaccess do repositório".** A versão está no ar, e o `.htaccess` do servidor é outro. Copie o do repositório. Se já for o mesmo, alguém no caminho mudou ou somou um valor: compare com `curl -sD - -o /dev/null https://ENDERECO/`. O nginx da hospedagem soma um `Strict-Transport-Security` e um `X-Content-Type-Options`, iguais aos daqui de propósito. Se o HSTS for ligado também no Cloudflare, use lá os mesmos 12 meses, sem subdomínios.
- **"O endereço também abre sem HTTPS".** A versão está no ar, mas `http://` responde sem mandar para `https://`. Ligue o redirecionamento do endereço no painel da hospedagem e repita. O `.htaccess` também redireciona, mas depende de o nginx dizer, no `X-Forwarded-Proto`, como a pessoa chegou, e não vê os arquivos que ele entrega direto: o painel cobre os dois casos.
- **Uma migração falhou.** O MariaDB confirma cada comando de esquema na hora, e nenhum rollback o desfaz. A versão anterior volta e funciona com a falha registrada, desde que a mudança seja compatível com ela. Cancele a execução, faça uma cópia do banco, desfaça à mão o que a migração deixou, rode o [`repair`](https://documentation.red-gate.com/flyway/reference/commands/repair) do Flyway só no histórico daquele módulo (`flyway_history_platform` ou `flyway_history_finance`), corrija e entregue de novo.

**Voltar uma versão que ficou pronta mas está errada:** reverta o PR. O revert passa pela verificação e pelo staging como qualquer outro, e as migrações já aplicadas ficam.

**Com o GitHub fora do ar:** ponha o `release.tar.gz` ao lado do `deploy_release.py` do servidor e rode `python3 deploy_release.py production SHA EXECUÇÃO`, com o commit e o número da execução que gerou o pacote. Um número inventado, maior, faria o servidor recusar os próximos merges até a contagem do GitHub passar dele; um igual ou menor que o de `active.json` não é instalado.

As versões antigas ficam em `releases/`, na pasta das versões, e nada as apaga. Ao apagar à mão, poupe a do link `api` e a anterior.

## Primeira instalação

Faça o staging inteiro, valide, e só então a produção. Os comandos são os da produção; no staging, troque os nomes pelos da tabela.

### No GitHub

A ordem importa: um workflow que cita um environment inexistente o cria sem nenhuma proteção.

1. Crie os environments **staging** e **production**, os dois só para a branch `master`. Em **production**, ponha o revisor obrigatório.
2. Grave em cada um o segredo `RELEASE_PROOF_KEY`, da [chave do recibo](#chave-do-recibo).
3. Por último, com o staging preparado no servidor, crie a **variável do repositório** `DEPLOY_ENABLED` com o valor `true`. Sem ela, nenhum merge publica nada. Para desligar a publicação, apague-a.

O **Deploy Financeiro** passa a pedir aprovação assim que o staging dá certo. Não aprove antes de a produção estar preparada.

### No servidor

1. **Endereço.** Crie o subdomínio no painel da hospedagem, com HTTPS, apontado para a pasta pública da tabela, e ligue nele o redirecionamento de HTTP para HTTPS. Se o endereço passar pelo proxy do Cloudflare, o modo de SSL precisa ser **Full (strict)**, que também confere o certificado da hospedagem, porque no **Flexible** ele chega à hospedagem sem HTTPS e o redirecionamento não termina; e o certificado gratuito dele não cobre um endereço com dois níveis, como estes. Copie `infra/production/htaccess` para `.htaccess` nessa pasta, com modo 644. Ela precisa estar vazia, fora ele.
2. **Banco.** Crie um banco só do Financeiro e duas contas: a da API, com `SELECT`, `INSERT`, `UPDATE` e `DELETE` nele, e a das migrações, dona do esquema, com `TRIGGER`. Nenhuma das duas alcança os bancos do ERP, nem os do outro ambiente.
3. **Pastas**, com modo 700: as três da tabela e `~/.config/lufan-financeiro/directory`.
4. **Configuração**, em `~/.config/lufan-financeiro/api.env`, com modo 600. As senhas nunca passam por chat, commit ou linha de comando.

   | Variável | Valor |
   |---|---|
   | `DB_URL` | `jdbc:mariadb://127.0.0.1:3306/BANCO` |
   | `DB_USER`, `DB_PASSWORD` | A conta da API |
   | `DB_MIGRATE_USER`, `DB_MIGRATE_PASSWORD` | A conta das migrações, que o backup também usa |
   | `FINANCE_DIRECTORY_BASE` | O endereço local do Keycloak do ERP do mesmo ambiente, com `/auth` |
   | `FINANCE_DIRECTORY_SECRETS` | O caminho absoluto da pasta `directory` acima |
   | `LOGIN_ORIGIN` | `https://` e o login da tabela, sem barra no fim: a mesma origem que o `connect-src` do `.htaccess` libera |

5. **Java.** Extraia em `~/.local/lib/lufan-financeiro/java` um JRE da versão do [catálogo](versoes.md), depois de conferir o SHA-256 publicado com ele.
6. **Threads.** Antes de ligar mais um serviço, confira a folga: o `nproc` da conta soma o ERP e o Financeiro, nos dois ambientes, e quem passa dele derruba os dois. O uso é `ps -L -u "$USER" --no-headers | wc -l`, e o limite, `Max processes` em `/proc/<PID>/limits` da API do ERP. A folga precisa caber mais uma API: a do ERP usa `ps -L -p <PID> --no-headers | wc -l`. Sem folga, pare aqui.
7. **Scripts.** Copie `scripts/deploy_release.py` e `scripts/pull_release.py` para `~/.local/lib/lufan-financeiro/`. O deploy não troca essas cópias: quando um deles, uma unidade ou o `.htaccess` mudar, copie de novo, primeiro no staging.
8. **Unidades.** Copie as de `infra/production/` para `~/.config/systemd/user/` e rode `systemctl --user daemon-reload` e `systemctl --user enable financeiro-api.service`, sem iniciar: quem a inicia é o primeiro deploy.
9. **Token.** Grave em `~/.config/lufan-financeiro/actions-token`, com modo 600, um token fine-grained só deste repositório e só com **Actions: read**. Anote o vencimento: sem ele, os deploys param. No staging, pode ser um link para o da produção.
10. **Primeira versão.** Com o job do ambiente à espera do recibo, dentro dos dez minutos dele:

   ```bash
   python3 ~/.local/lib/lufan-financeiro/pull_release.py production --bootstrap
   ```

   O `--bootstrap` só aceita a pasta pública vazia e, se falhar, a deixa vazia. Se o job já terminou, use **Re-run failed jobs**.
11. **Timer.** `systemctl --user enable --now financeiro-pull-release.timer`. Daqui em diante os deploys são automáticos.
12. **Cliente.** Siga [como cadastrar um cliente do ERP](cadastrar-cliente.md), com `--env ~/.config/lufan-financeiro/api.env` e `--web-origin` igual ao endereço da tabela.
13. **Backup**, só na produção: [abaixo](#backup-diário).

### Conferir

- O endereço responde, e o login vai e volta.
- No endereço do ERP, `/financeiro/` e `/financeiro/api/ready` respondem 404. O nginx da hospedagem entrega direto os arquivos estáticos que existem, então um asset pode abrir por lá; a página, que se chama `index.page`, não pode.
- **O limite de memória vale.** `MemoryMax` só funciona no cgroup v2, com o controle de memória entregue à conta: `systemctl --user show financeiro-api -p MemoryMax -p MemoryCurrent` precisa mostrar o limite e um consumo maior que zero. Sem isso, só o heap (`-Xmx`) está limitado. Meça no staging, em uso, antes da produção.
- **As threads em uso**, de novo, com o serviço no ar e gente usando.
- O serviço continua no ar depois de sair da sessão: a conta precisa do `loginctl enable-linger`, que o ERP já usa.

Atrás do Cloudflare, o endereço de IP gravado no histórico pode ser o da borda, e não o da pessoa.

## Chave do recibo

Depois de ativar, o servidor publica em `/financeiro-release.json` uma prova (HMAC) do commit, da execução e do pacote. O job calcula a mesma prova com a mesma chave, e o site não conta a ninguém que versão tem. Cada ambiente tem a sua chave:

```sh
umask 077
python3 -c 'import secrets; print(secrets.token_hex(32))' > ~/.config/lufan-financeiro/release-proof-key
# Na máquina com o gh autenticado, sem mostrar a chave:
ssh SERVIDOR 'cat ~/.config/lufan-financeiro/release-proof-key' | gh secret set RELEASE_PROOF_KEY --env production
```

Para trocá-la, repita os dois passos; o próximo deploy usa a nova.

## Trocar o segredo do diretório

O `financeiro-directory` é o único segredo que o Financeiro tem no login. Para trocá-lo:

1. No Keycloak do ERP, no realm do cliente, gere outro segredo para o `financeiro-directory`.
2. Apague `~/.config/lufan-financeiro/directory/<realm>.secret`.
3. Rode de novo o [cadastro do cliente](cadastrar-cliente.md#rodar-de-novo), com os mesmos dados: ele grava o arquivo com o segredo que está no Keycloak.

A API lê o arquivo a cada uso e não precisa reiniciar. Entre os passos 1 e 3, incluir pessoas responde "Diretório de identidades indisponível."; quem já entra não percebe.

## Backup diário

Todo dia às 4h15 o servidor copia o banco da produção para `~/.local/share/lufan-financeiro/backup`, em `financeiro-<data>.sql.gz`, e guarda 30 dias. O banco do login é do ERP, que já o copia. O staging não tem backup.

**Instalar.** Copie `infra/backup/backup.sh` para `~/.local/lib/lufan-financeiro/`, com modo 700, e as unidades para `~/.config/systemd/user/`. Depois, `systemctl --user daemon-reload`, `systemctl --user enable --now financeiro-backup.timer` e, para a primeira cópia, `systemctl --user start financeiro-backup.service`.

- A cópia usa a conta das migrações: a da API não tem o privilégio `TRIGGER`, e o dump para no primeiro gatilho.
- Só vale a cópia que terminou. Se falhar, as anteriores ficam, nenhuma antiga é apagada, e o serviço termina em `failed`. O motivo está em `ultimo-erro.log`, na mesma pasta; vazio, a última deu certo.
- Ninguém é avisado de uma falha: confira com `ls -l ~/.local/share/lufan-financeiro/backup`.
- As cópias ficam no mesmo servidor que o banco. Cobrem erro de operação e migração ruim, não a perda do servidor.

**Restaurar.** Crie um banco vazio e carregue com `zcat financeiro-<data>.sql.gz | mariadb --binary-mode BANCO`. Os gatilhos pertencem à conta das migrações, que precisa existir no destino. Compare a contagem das tabelas antes de apontar a API para ele. Ensaie uma restauração antes de confiar na primeira cópia.
