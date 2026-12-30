# Origem da base

A base técnica foi copiada uma vez do ERP Industrial, commit `7d33acc5`, de 15/12/2026, e adaptada. Os dois projetos seguem separados: nada é sincronizado. Os nomes trocados estão na seção 3.2 do [plano mestre](plano-mestre.md).

## O que veio e o que saiu

Cada tarefa da fundação acrescenta aqui a parte que traz.

| Parte | Veio | Saiu ou mudou |
|---|---|---|
| `gradle/`, `gradlew*`, `detekt*.yml`, `ruff.toml` | tudo | o apelido `jackson-annotations` do catálogo de versões, que só os contratos da fábrica usavam |
| `build-logic/`, `tools/mutation-filter/` | tudo | só os nomes |
| `platform/kernel/` | erros, paginação, `Keyed`, textos, datas, dinheiro, `Shown` | abaixo |
| `platform/persistence/` | tudo | recebeu do kernel o que é SQL: `FilteredQuery`, com a busca por texto (`containing`), e `IN_CHUNK`; a página em ordem alfabética (`pageByName`) veio do Acesso, e `rehydrated` é nova: monta um registro gravado pelas fábricas do domínio |
| `platform/web/` | segurança, erros, rotas, prontidão, endereço do cliente, valores do kernel no JSON e limites de leitura | a API aceita só a audiência `financeiro-api`; abaixo |
| `platform/access-api/` | permissões, marcas das rotas, `Authorizer`, escopo do registro, auditoria de operação, trava e calendário da empresa | abaixo |
| `platform/access/` | autoridade, catálogo, regras pessoais, pessoas, perfis, histórico, login por cliente, diretório de identidades, rotas e repositórios | as tabelas foram reescritas em três migrações, sem o histórico do ERP; abaixo |
| `finance/app/` | a aplicação, as regras de arquitetura com o autoteste delas, os retratos e os testes de banco do acesso | os contextos são os daqui, descobertos pelo pacote; abaixo |
| `frontend/` | os pacotes `shared`, `access` e `app`, as regras de código, a mutação, as jornadas, o teste de operação e o retrato das telas | abaixo |
| `compose.yaml`, `infra/` | banco, login, API e página do ambiente local; o banco em memória da verificação, com a conta da API separada da dona do esquema | o login usa o tema padrão do Keycloak; saíram os modelos e os serviços de produção; abaixo |
| `scripts/*.ps1`, `.githooks/` | preparar, subir, descer, verificar por estágio e ensaiar a atualização | o ensaio da virada do banco antigo; abaixo |
| `scripts/*.py` | módulos, resultados dos testes, cobertura, inventário, cenários de aceite, mapa de comportamento, catálogo de versões, avisos de segurança, comparação de esquemas e regras de código | abaixo |
| `.github/workflows/` | testes unitários, qualidade do back-end com a suíte de arquitetura, Ruff, avisos de segurança, testes de banco com o ensaio de atualização, front, jornadas no navegador, carga e restauração, cobertura, Sonar, revisão por IA e mutação | a mutação usa o espelho do Maven, como os outros jobs; as jornadas e a operação rodam sobre o que os jobs de qualidade compilaram, sem recompilar; o Sonar só roda com a variável `SONAR_ENABLED` |

Do kernel saíram:

- o que descreve a fábrica: `Route.kt`, `CatalogChanged`, `OrderLabel`, `Quantity`, `UnitCost`, `BasisPoints`, os tetos de kits, unidades e preço unitário, os limites de etapa, canal de venda, ficha e estoque, e em `Shown`, `Finished`, `ContractUnit`, `Reach`, `Label`, `Reais` e `Percent`;
- o que só os contextos da fábrica usavam: `browserOffset`, `Text.ALPHABETICAL`, `Limits.NOTE`, `Caps.text`, `BigDecimal.plain` e as contas soltas sobre `BigDecimal` e `Long` (`fitsTyped`, `requireTyped`, `roundedTyped`, `roundedToCents`, `dividedToCents`, `dividedToNearest`);
- o que nenhum contexto daqui usa nem o plano pede: `Reason`, `DecimalText`, com a recusa dele, `Limits`, `isAboveCap` e `Page.ofKeyed`.

Entraram `Money.minus`, `Money.split` e `DueDate`. A revisão do cadastro e a criação repetida (`Revision.kt`) e o e-mail digitado (`Email`) vieram do Acesso, porque todo cadastro os usa, e a recusa da edição concorrente tem um texto só: "Este cadastro mudou; recarregue antes de salvar". `conflict` e `notFound` recebem a mensagem numa lambda, como o `ensure`, e `forbidden()` saiu: assim nenhum `@Suppress` é preciso, e a regra os proíbe todos.

Do web saíram os leitores de campo do corpo JSON (`integerAtLeast`, `allow`, `optionalText`, `decimalText`, `positiveDecimal`, `listOrSingle`, `materialItem` e os demais) e os leitores de etapa e de quantidade do `ValueJson`: só os controladores da fábrica os usavam, e boa parte servia a `PATCH`, que aqui não existe. A primeira rota que receber dinheiro traz o `decimalText` de volta: ele recusa o número do JSON e só aceita o texto, que `moneyText` confere.

Do Acesso saíram:

- setores, equipes, perfis por setor ou por grupo, contas do modelo antigo, chaves antigas de permissão (`canonical`, `legacy`) e as ações concedidas fora do catálogo;
- `AccountNames` e `Correction`, que só os contextos da fábrica usavam, e o nome de quem age em `CompanyAccess`, que o histórico lê da conta;
- `Capability` (o resumo do que a tela pode fazer) e a revisão de acesso: a lista `actions` de cada empresa já traz todas as ações e os campos que valem, e a tela decide por ela.

A autoridade ficou com três fontes: o papel de administrador, a regra pessoal e o perfil, nessa ordem. No ERP, a conferência do que uma regra exige comparava as regras antigas com o perfil novo; aqui o antes e o depois usam cada um o próprio perfil. "Cadastrar e alterar" exige também o campo protegido "Documentos e contatos", porque quem não vê o campo o apagaria ao salvar.

As tabelas do Acesso nascem sem setores, sem equipes e sem colunas que repetem um estado:

- a conta removida é a que tem `removed_at`, e o cliente suspenso é o que tem `suspended_at`; não há `active` em nenhuma das duas;
- toda chave estrangeira leva o grupo ou a empresa junto do id, e por isso `user_policy` tem `group_id` e `access_profile_right` tem `company_id`, que um gatilho preenche;
- `removed_record` guarda conta e perfil excluídos, e `access_audit` guarda o grupo e a empresa, sem setor.

Também mudou o que está em volta delas:

- o login de cada cliente vem só da linha dele em `tenant`: saíram a instalação de um cliente só (`OIDC_*`) e o nome do cliente de serviço por linha, que aqui é sempre `financeiro-directory`; `/api/tenant` devolve também o endereço do login (`authUrl`), que é o emissor sem o realm;
- o segredo do diretório é um arquivo por realm (`<realm>.secret`), na pasta de `FINANCE_DIRECTORY_SECRETS`; saiu a variável com um segredo único;
- o que os serviços e os repositórios decidiam (o histórico de cada gravação, a página do histórico, a ação que falta, a janela das negativas repetidas) foi para o domínio, com teste;
- o login e o e-mail de um administrador, como a senha, só o próprio titular muda;
- toda empresa mantém um administrador: numa edição, o papel só sai pela mão do próprio titular, e nem ele o larga, nem a conta é removida, quando não sobra outro;
- a negativa é gravada na borda da rota, depois que a transação do comando negado termina, e não numa segunda transação aberta dentro dela;
- a criação retomada e a edição de uma pessoa mandam ao diretório o cadastro inteiro, e não só a diferença;
- a mudança do login, do nome, do e-mail ou da senha, e a remoção da conta, entram no histórico de todas as empresas da pessoa;
- sem as chaves do login em até 4 s para conectar e 4 s para ler, a API responde 503, e não 401: a sessão e o formulário aberto continuam na tela. O 401 fica para o token que falta ou não vale.

Dos testes da aplicação saíram:

- as cenas da fábrica, do corte e das migrações antigas; a conferência de grupo, setor e quantidade nas regras que os citavam;
- as partes de regra sem objeto aqui: os nomes de quantidade em `decimalsTravelTypedInContracts`, o `stripTrailingZeros` em `kernelHelpersAreReused`, o rótulo "Concluído" em `screenTextStaysOutOfTheBack` e, em `PermissionKeysTest`, as listas de exceções para chaves antigas.

Entraram:

- o contexto de ensaio `sample`, só de teste, para as regras entre contextos terem um exemplo que reprova;
- a regra `aRequestHoldsOneConnection`, que proíbe `REQUIRES_NEW`, `NESTED` e `NOT_SUPPORTED` no código de produção: um pedido nunca segura uma conexão enquanto pede outra;
- a descoberta no lugar das listas fixas: o contexto vem do pacote, a pasta de migrações vem do disco (`RepoFiles.migrationModules()`) e precisa de um `SchemaModule`, e o módulo que a aplicação não junta reprova;
- o dono de cada tabela vem da migração que a cria, e não de uma lista, e só as migrações dele a citam (`onlyTheOwnerChangesItsTables`). Toda tabela nasce como a que cresce com o uso: só o cadastro pequeno é marcado (`bounded`). A leitura sem chave é conferida também quando a consulta dá um apelido à tabela;
- `everyRuleHasASelfTest`: regra sem um teste de mesmo nome no `HarnessSelfTest`, ou que ele nunca chama, não passa;
- as regras do domínio financeiro: `neutralVocabulary`, `readsNeverWrite`, `ledgersAreAppendOnly` e `overdueIsDerived`. O `ReadOnlyTransactionTest` prova no banco o que `readsNeverWrite` supõe;
- `Demo` e `TestTenants`, com os ids da demonstração e os cadastros que cada teste cria para si, e `FakeDirectory`, o diretório de identidades dos testes;
- em `ResponseContractTest`, a recusa do campo que a API devolve e o `docs/openapi.json` não declara.

No front:

- o endereço do login vem do `authUrl` do cliente, e não da página, e a origem dele entra na política de segurança por `LOGIN_ORIGIN`;
- saiu `EntryArea`, que guardava a confirmação do formulário que some da tela: nenhuma tela daqui a usa;
- o armazenamento do navegador, bloqueado ou cheio, não derruba a tela nem trava o formulário. O envio sem resposta fica então na memória da página e volta com a tela; só recarregar ou fechar a página o perde, e ela avisa e pergunta antes. A empresa escolhida é esquecida na recarga;
- sem o servidor, a página avisa e abre sozinha quando ele responde; sem o login, o proxy mostra uma página própria (`login-indisponivel.html`);
- toda página sem tela a mostrar (sem login, sem rede, sessão encerrada, acesso negado, nada liberado) diz o que houve e o que fazer;
- o campo recusado mostra só a mensagem da tela, sem a bolha do navegador, e toda tabela rola na própria caixa (`.table-scroll`). Um teste confere o contraste das cores do tema.

No ambiente e na verificação:

- a demonstração é nova: dois grupos que entram pelo mesmo realm, três empresas e cinco contas, com os mesmos ids no banco, no realm e no `Demo.kt` dos testes. Ligada sem `FINANCE_DEMO_ISSUER` e `FINANCE_DEMO_JWKS`, a aplicação não sobe;
- o segredo do cliente de serviço do diretório é sorteado na primeira subida e chega à API como arquivo, como em produção. Ele fica fora da cópia do projeto, porque os volumes valem para todas as cópias da máquina;
- a API usa a conta que só lê e grava dados também no ambiente local, e não só na verificação;
- a API copia as bibliotecas para o disco do contêiner a cada subida: lidas da pasta montada do Windows, com a máquina ocupada, elas atrasavam o primeiro login em um minuto;
- o proxy sobrescreve o `X-Forwarded-For`: o endereço que entra no histórico é o da conexão, e não o que o pedido diz;
- todo script roda com as variáveis de ambiente isoladas (`Invoke-Isolated`) e diz qual arquivo do Compose usa;
- o teste de operação cadastra parceiros, derruba a API no meio deles e refaz o próprio banco, vazio, com a cópia, no lugar de subir um segundo banco e uma segunda API ao lado. O `database_compare.py` confere as linhas com o `checksum table` do MariaDB;
- um teste reprova o módulo com domínio e o pacote do front que a mutação da noite não alcança;
- o estágio `All` inclui as jornadas, sobre um banco recém-semeado, e os retratos não dependem da porta do `-WebPort`;
- o ensaio de atualização parte sempre da `master`. Enquanto ela não tem banco, ele parte da própria revisão e percorre os mesmos passos;
- nenhum script tem lista de módulos ou de contextos: a cobertura mede cada projeto do `settings.gradle.kts` e cada pacote do front, com o piso de 90% em cada um. O mapa de comportamento acha o arquivo de cada contexto pela linha `Contexto:` dele e reprova o contexto sem arquivo;
- `check_test_results.py` reprova também o teste que falhou e o que foi pulado, a não ser que o ensaio de atualização o tenha aprovado. `advisories.py` reprova todo aviso que não seja sabidamente baixo ou médio, e a resposta cortada, e ganhou teste. `inventory.py` reprova também o teste novo que ainda não entrou no inventário, e `acceptance.py`, o contexto sem cenário;
- `junit.py` lê os relatórios para todos os scripts, com uma regra só para o teste que rodou mais de uma vez.

O `onboard_tenant.py` foi reescrito: o do ERP cria o realm e a primeira pessoa, e o daqui só usa os que já existem. Ficaram no ERP os scripts de segredos e de saída de cliente, os da virada do banco antigo, os da planilha e o `ncloc.py`, que nada chamava.

Nos testes de banco, as listas fixas viraram conferência: o isolamento entre clientes percorre todas as rotas de empresa, cada rota do contrato precisa de uma resposta conferida, cada porta publicada é exercida contra o provedor real, e toda rota com variável tem a amostra dela nos retratos. Entraram o pool de duas conexões sob negativas simultâneas, o custo de leitura da página do histórico e a prova de que as conferências de leitura e de corrida estão ligadas.

Os scripts de publicação vieram depois, do commit `69abe72a`, de 29/12/2026, e encolheram:

- `deploy_release.py` instala também a primeira versão (`--bootstrap`), só numa pasta pública vazia, e a deixa vazia se falhar. O do ERP exige uma versão anterior no ar;
- não há `deploy.json`: endereço, porta, serviço e pastas de cada ambiente estão em `SITES`, e o ambiente vai no comando, em vez de numa variável;
- saiu a conferência do login antes e depois de ativar (`check_directory.py`): o login é do ERP, e a queda dele não pode devolver uma versão boa daqui. O cadastro de um cliente já prova o diretório, e o job confere o emissor pelo endereço público;
- a página chega à pasta pública como `index.page`, para o nginx da hospedagem não a entregar sem os cabeçalhos, e o `public_release.py` os confere em `/` e em `/index.html`;
- do `upload_release.py` ficou só a montagem do pacote, em `package_release.py`. O envio por SSH saiu, porque é o servidor que busca o pacote: nenhum dado de acesso a ele chega ao GitHub;
- o `infra/backup/backup.sh` copia só o banco do Financeiro, com o nome tirado do `DB_URL`; o do login é do ERP, que já o copia;
- `configure_directory.py`, `rotate_secrets.py` e `offboard_tenant.py` não vieram. O `onboard_tenant.py` cria o cliente do diretório.

## Como trazer uma correção do ERP

1. No repositório do ERP, veja o que mudou no arquivo desde a cópia: `git diff 7d33acc5..master -- platform/kernel`.
2. Confira se o problema existe aqui: escreva o teste que falha.
3. Aplique a correção à mão, com os nomes daqui. Não copie o arquivo inteiro: ele traria de volta o que saiu.
4. Cite o commit do ERP na descrição do PR.

## Proteções que os dois têm em comum

O que um repositório ganha na parte copiada, e se vale no outro. Cada um tem a sua versão, escrita e testada nele.

| Proteção | Nasceu | Vale no outro? |
|---|---|---|
| O impasse entre duas gravações vira 503 e vai ao log (`WebErrorsTest`, `aLockFailureAsksToTryAgain`) | no ERP | Veio, com a mesma frase. A ordem das travas não precisou mudar: aqui todo comando de um contexto do negócio trava primeiro a linha da empresa, e os da administração, a do grupo |
| A mutação mede todos os módulos, com `--continue` | no ERP | Veio. Quem cobra aqui é o `test_infrastructure.py`, que já conferia o comando inteiro |
| A leitura de tabela que cresce consegue usar uma chave: a que só aparece como possível não conta (`QueryChecks`, `readsUseAKey`) | aqui | Vale no ERP, e falta levar. Com ela vai o `EXPLAIN` com a varredura no custo máximo: sem isso, a tabela de poucas linhas reprova com a chave certa. A escolha do banco pelo custo, com o volume real, fica fora da regra, como a que pediu a `V7__treasury_index_movement_day.sql` |
| A leitura sem chave é reconhecida também pelo apelido da tabela, e o cursor não se compara pela linha inteira (`QueryChecks`) | aqui | O apelido vale no ERP, e falta levar. O cursor, só nas listas de lá que se paginam por colunas com chave |
