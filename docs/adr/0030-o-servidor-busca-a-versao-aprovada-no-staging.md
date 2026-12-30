# 0030: O servidor busca a versão verificada, e a produção só recebe a que o staging testou

Data: 29/12/2026. Situação: aceita.

## Contexto

O Financeiro vai ao ar na hospedagem do ERP, numa conta sem root e que os dois dividem. O repositório é público. O ERP já publica assim, com um staging antes da produção, e o que ele aprendeu vale aqui. Três coisas mudam: a pasta pública do Financeiro fica dentro da do ERP, o login não é daqui ([0029](0029-pessoas-mantidas-no-erp.md)) e, na primeira vez, não há versão anterior para onde voltar.

## Decisão

- **O servidor busca, e ninguém entra nele.** O job oferece o pacote no Actions; o `pull_release.py`, num timer do servidor, o baixa por HTTPS com um token que só lê, confere o resumo e o ativa. Nenhum acesso ao servidor fica no GitHub.
- **Uma execução, dois ambientes.** O merge de um PR vai sozinho para o staging. A produção espera a aprovação e recebe o mesmo arquivo, pelo ID, e só se o staging ainda tiver aquela versão.
- **Desligado até o servidor estar pronto.** Sem a variável do repositório `DEPLOY_ENABLED` igual a `true`, nenhum dos jobs roda.
- **Ativar é trocar um link e reiniciar.** A versão só fica se `/api/ready` responder em 120 segundos; senão a anterior volta. Um diário no disco desfaz também a ativação que foi interrompida. A prontidão é só a da API: a queda do login do ERP não devolve uma versão boa daqui.
- **A primeira versão tem um comando próprio.** O `--bootstrap` só entra numa pasta pública vazia e, se falhar, a deixa vazia. O timer nunca faz a primeira instalação.
- **A página se chama `index.page` no servidor.** O nginx da hospedagem entrega sozinho o que termina em `.html`, sem o `.htaccess` e, portanto, sem os cabeçalhos de segurança. Com outro nome, ela só sai pelo Apache, que também recusa o pedido feito por outro endereço. O job confere os cabeçalhos em `/` e em `/index.html`.
- **Só com HTTPS.** Quem chega por `http://` é mandado para `https://`, pelo painel da hospedagem e pelo `.htaccess`, e o job reprova se isso não acontecer.
- **Nada em comum com o ERP além da conta e do login.** Pastas, portas, serviços, bancos, contas de banco, Java e backup são próprios.
- **Memória com teto.** 512 MB na produção e 384 MB no staging (`MemoryMax`), com o heap na metade ou menos. Passar do teto derruba e reinicia só o Financeiro, e não o ERP ao lado. Isso só vale com o cgroup v2 e o controle de memória entregue à conta. No cgroup v1, o systemd não aplica limite aos serviços de uma conta, e só o heap fica limitado: por isso o [deploy.md](../deploy.md) confere a versão e a folga antes de instalar.
- **Endereço só no DNS.** O registro não passa pelo proxy do Cloudflare, e o certificado é o da hospedagem. O gratuito do Cloudflare não cobre dois níveis, e o modo de SSL é da zona inteira, com os outros sites dela.
- **O que o repositório público pode mostrar.** O endereço público e os nomes de instalação: realm, portas locais, pastas, serviços e environments. Sem eles, os arquivos de `infra/` e os testes que os comparam não existiriam, e nenhum deles dá acesso. Senha, token, chave, IP e dado de cliente continuam proibidos. É a exceção escrita na regra do [AGENTS.md](../../AGENTS.md).

## Consequências

- Com o staging fora do ar, nada chega à produção pelo Actions; resta o comando manual do [deploy.md](../deploy.md).
- Mudança nos scripts do servidor, nas unidades ou no `.htaccess` é copiada à mão. O job reprova se os cabeçalhos servidos não forem os do repositório.
- `SITES` e os arquivos de `infra/` repetem endereço, porta e pasta, porque o Apache e o systemd não leem Python.
- O `Strict-Transport-Security` é o valor que o nginx da hospedagem já soma às respostas, sem `includeSubDomains`: com dois diferentes, o navegador só obedece ao primeiro.
- Os cabeçalhos do `.htaccess` daqui ficam dentro de um `<If "true">`. Os do ERP, na pasta de cima, estão em `<If>`, e o Apache aplica esses blocos depois de tudo o que está fora de um, também na pasta de baixo. A ordem entre o `<If>` de cima e o de baixo não está no manual: quem a prova é o `test_server_files.py`, com a forma do arquivo do ERP, e em 30/12/2026 ela foi conferida no Apache da hospedagem.
- As condições dos jobs de deploy são por extenso, sem o `success()` implícito: com o Sonar desligado, o job pulado pularia a publicação em cadeia.
- Cada merge tem o próprio grupo de concorrência: uma execução que espera a aprovação não segura a verificação do merge seguinte.

Quem mantém: `test_deploy_release.py` e `test_pull_release.py`, com o ensaio de instalar, atualizar, falhar e voltar; `test_server_files.py`, que no CI sobe o Apache com o `.htaccess` de cada ambiente; `test_public_release.py`, para o recibo e os cabeçalhos; `test_backup.py`; e `DeployTest`, no `test_infrastructure.py`, para a variável, a ordem e o pacote de cada job.

## Documentação

- [Actions: ambientes](https://docs.github.com/en/actions/reference/workflows-and-actions/deployments-and-environments): o job só começa, e só recebe os segredos do environment, depois das regras dele. E [um environment que não existe é criado](https://docs.github.com/en/actions/how-tos/deploy/configure-and-manage-deployments/manage-environments) sem regra nenhuma: por isso eles vêm antes da variável.
- [Actions: `needs`](https://docs.github.com/en/actions/reference/workflows-and-actions/workflow-syntax#jobsjob_idneeds): a falha ou o pulo de um job vale para toda a cadeia que depende dele, a não ser que a condição diga o contrário.
- [Actions: concorrência](https://docs.github.com/en/actions/how-tos/write-workflows/choose-when-workflows-run/control-workflow-concurrency): por padrão, quem chega cancela quem já esperava no grupo; `queue: max` guarda a fila.
- [Actions: contextos](https://docs.github.com/en/actions/reference/workflows-and-actions/contexts): `vars` pode ser lido no `if` de um job, e a variável que não existe é um texto vazio.
- [Apache: mod_rewrite](https://httpd.apache.org/docs/2.4/mod/mod_rewrite.html): as regras da pasta de cima só valem na de baixo com `RewriteOptions Inherit`, e o `R=404` encerra o pedido ali.
- [Apache: como as seções se juntam](https://httpd.apache.org/docs/2.4/sections.html#merging): o `<If>` vem por último, e o da pasta de cima vale depois do que a de baixo diz fora de um.
- [Apache: mod_headers](https://httpd.apache.org/docs/2.4/mod/mod_headers.html): com `always`, o cabeçalho vai também nas respostas de erro.
- [Apache: mod_proxy](https://httpd.apache.org/docs/2.4/mod/mod_proxy.html#x-headers): o proxy acrescenta o endereço pedido ao `X-Forwarded-Host` que já veio. A API lê o primeiro, então o do navegador é retirado antes.
- [RFC 6797, seção 8.1](https://www.rfc-editor.org/rfc/rfc6797#section-8.1): com mais de um `Strict-Transport-Security`, o navegador só lê o primeiro, e o que vem sem HTTPS é ignorado.
- [systemd: controle de recursos](https://www.freedesktop.org/software/systemd/man/latest/systemd.resource-control.html): `MemoryMax` só vale na hierarquia unificada (cgroup v2); passar dele aciona o OOM killer dentro da unidade. O [manual da versão 239](https://github.com/systemd/systemd/blob/v239/man/systemd.resource-control.xml) diz o que acontece no cgroup v1: o controle de recursos fica desligado no systemd do usuário. O v1 [saiu do systemd na versão 258](https://github.com/systemd/systemd/blob/v258/NEWS).
- Cloudflare: [o certificado gratuito](https://developers.cloudflare.com/ssl/edge-certificates/universal-ssl/limitations/) só cobre o domínio e o primeiro nível; [o registro só DNS](https://developers.cloudflare.com/dns/proxy-status/) leva direto à hospedagem.
- [MariaDB: mariadb-dump](https://mariadb.com/docs/server/clients-and-utilities/backup-restore-and-import-clients/mariadb-dump): `--single-transaction` copia um retrato só do banco, e a linha `Dump completed` fecha a cópia inteira.
