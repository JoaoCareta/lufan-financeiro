# Acesso

Contexto: `access`.

Quem entra, em que empresa trabalha e o que pode fazer nela. O código fica em `platform/access` e `platform/access-api`; as telas, em `frontend/packages/access` e `frontend/packages/app`.

Um **cliente** é um grupo de empresas, com o próprio endereço e o próprio login ([ADR 0008](../adr/0008-login-por-cliente.md)). A pessoa tem uma conta no grupo e entra em uma ou mais **empresas** dele. Os acessos valem por empresa.

## Telas e ações

| Tela | Ação | Rota | Permissão | Prova |
|---|---|---|---|---|
| Entrada | Abrir o endereço e entrar pelo login do cliente | `GET /api/tenant` | pública | `tenant.test.ts › o endereço leva ao cliente e ao login dele` `tenant.test.ts › o login abre no endereço que o cliente informa, e não no da página` |
| Entrada | Abrir um link direto para uma tela: depois do login, a pessoa cai nela | `GET /api/tenant` | pública | `login-return.test.tsx › o link direto volta do login pela raiz e retoma a tela pedida, uma vez só` `access.spec.ts › com o login em outro endereço, o link direto volta à tela pedida, a sessão se renova e o Sair encerra` |
| Entrada | Saber por que não entrou: endereço sem cliente, ou login fora do ar | `GET /api/tenant` | pública | `tenant.test.ts › o endereço sem cliente avisa e não abre login nenhum` `tenant.test.ts › quando o login não abre, a página avisa que ele está indisponível` |
| Entrada | Esperar o servidor voltar: a página avisa, tenta de novo a cada 10 segundos e abre sozinha | `GET /api/tenant` | pública | `tenant.test.ts › quando o servidor %s, a página avisa e abre sozinha quando ele volta` |
| Cabeçalho | Ver o sistema, o grupo, a empresa e a tela aberta; sair, o que encerra também a sessão do ERP | `GET /api/me/context` | conta ativa | `ui.test.tsx › o cabeçalho diz o sistema, o grupo, a empresa e a tela aberta, e o Sair encerra` `tenant.test.ts › sair esquece os comandos guardados e volta ao endereço da página` |
| Cabeçalho | Escolher a empresa e trocar de empresa | `GET /api/me/context` | conta ativa | `ui.test.tsx › quem tem várias empresas escolhe uma, troca pelo cabeçalho, e a escolha volta na próxima vez` |
| Menu | Abrir só o que a pessoa pode usar | `GET /api/me/context` | conta ativa | `ui.test.tsx › menu pelas permissões > cada item aparece só com a permissão que o abre, e Permissões fica por último` `ui.test.tsx › menu pelas permissões > a rota sem permissão vira a primeira liberada, ou nenhuma` |
| Qualquer tela | Confirmar antes de perder o que foi digitado, ao recarregar, trocar de tela, voltar no navegador, trocar de empresa, fechar a aba ou sair | sem rota | a da tela | `reload-tab.test.tsx › com um cadastro alterado e não salvo, pergunta antes de recarregar e descarta só na confirmação` `reload-tab.test.tsx › com um cadastro alterado e não salvo, pergunta antes de trocar de aba e só sai na confirmação` `reload-tab.test.tsx › com um cadastro alterado e não salvo, o Voltar do navegador pergunta antes e só sai na confirmação` `reload-tab.test.tsx › com um cadastro alterado e não salvo, trocar de empresa pergunta antes` `reload-tab.test.tsx › com um cadastro alterado e não salvo, Sair pergunta antes e só encerra na confirmação` `parties.spec.ts › com o formulário alterado, o Voltar, o menu e a troca de empresa perguntam antes de descartar` |
| Permissões › Pessoas e acessos | Listar as pessoas da empresa, com o papel de cada uma, em páginas | `GET /api/companies/{company}/administration/people` | administrador | `user-administration.test.tsx › a lista diz o papel de cada um, e a pessoa escolhida aparece no detalhe` `user-administration.test.tsx › a lista de pessoas cresce por Mostrar mais` |
| Permissões › Pessoas e acessos | Buscar pelo nome ou login | `GET /api/companies/{company}/administration/people` | administrador | `user-administration.test.tsx › a busca vai ao servidor depois da pausa na digitação e diz quando ninguém foi encontrado` `user-administration.test.tsx › a busca acima do limite é recusada pela tela, com o campo marcado, sem ir ao servidor` |
| Permissões › Pessoas e acessos | Ver o acesso efetivo de uma pessoa em cada módulo | `GET /api/companies/{company}/administration/people/{id}` | administrador | `user-administration.test.tsx › o acesso efetivo mostra o que o servidor calculou em cada módulo, e o cadeado segue o que ele concedeu` |
| Permissões › Cadastrar pessoa | Incluir uma pessoa com nome, login, e-mail e senha temporária | `POST /api/companies/{company}/administration/people` | administrador | `user-administration.test.tsx › incluir uma pessoa pede nome, login, e-mail e senha temporária` `user-administration.test.tsx › o cadastro sem resposta é reenviado com a mesma chave` |
| Permissões › Cadastrar pessoa | Com as pessoas no ERP, incluir só pelo login que a pessoa já usa lá | `POST /api/companies/{company}/administration/people` | administrador | `user-administration.test.tsx › a pessoa que já é do ERP se inclui só pelo login, e o que ela não achou lá marca o campo` |
| Permissões › Editar pessoa | Mudar o cadastro, o tipo de acesso, o perfil e as regras pessoais | `PUT /api/companies/{company}/administration/people/{id}` | administrador | `user-administration.test.tsx › o perfil escolhido já marca o que concede, e a pessoa grava só a diferença para ele` `user-administration.test.tsx › o e-mail de recuperação se edita` `user-administration.test.tsx › a senha temporária digitada vai como foi escrita e some ao reabrir` |
| Permissões › Editar pessoa | Mudar o próprio login, senha e papel, sendo administrador | `PUT /api/companies/{company}/administration/people/{id}` | administrador | `user-administration.test.tsx › o administrador muda o próprio login, a senha e o papel` `user-administration.test.tsx › de outro administrador a tela só muda o nome: login, e-mail, senha e papel são dele` |
| Permissões › Editar pessoa | Com as pessoas no ERP, ver o nome, o login e o e-mail travados e mudar só o acesso | `PUT /api/companies/{company}/administration/people/{id}` | administrador | `user-administration.test.tsx › os dados de login de %s que é do ERP aparecem travados, e o acesso se muda` |
| Permissões › Editar e excluir pessoa | Salvar ou confirmar de novo quando a resposta não chega | `PUT /api/companies/{company}/administration/people/{id}` `DELETE /api/companies/{company}/administration/people/{id}` | administrador | `user-administration.test.tsx › a edição e a exclusão sem resposta se reenviam iguais da mesma tela, e o reenvio confirma` `user-administration.spec.ts › um administrador cadastra outro, que entra, deixa o papel com a tela aberta e recebe senha nova` `user-administration.spec.ts › a pessoa com perfil entra só com o que ele concede e, excluída, perde o acesso com a tela aberta` |
| Permissões › Excluir pessoa | Excluir, depois de confirmar, sabendo o nome que fica nos registros | `DELETE /api/companies/{company}/administration/people/{id}` | administrador | `user-administration.test.tsx › a exclusão diz o nome que fica nos registros e só grava depois de confirmar, com a revisão` |
| Permissões › Perfis de acesso | Criar um perfil com descrição e acessos | `POST /api/companies/{company}/administration/profiles` | administrador | `user-administration.test.tsx › cria um perfil com descrição e acessos` |
| Permissões › Perfis de acesso | Editar e excluir, sabendo quantas pessoas o usam | `PUT /api/companies/{company}/administration/profiles/{id}` `DELETE /api/companies/{company}/administration/profiles/{id}` | administrador | `user-administration.test.tsx › o perfil em uso avisa quantos o usam ao editar e ao excluir, e a exclusão leva a revisão` `user-administration.test.tsx › excluir um perfil com %s pessoas diz quem perde os acessos` |
| Permissões › Histórico de acessos | Ver quem fez o quê, quando e de que endereço, com nomes no lugar dos ids | `GET /api/companies/{company}/administration/history` | administrador | `user-administration.test.tsx › o histórico mostra quem fez o quê, soma negativas, troca ids por nomes e pagina para trás` |
| Permissões (todas) | Tentar de novo quando a leitura falha, e recarregar quando outra pessoa mudou o cadastro | `GET /api/companies/{company}/administration` | administrador | `user-administration.test.tsx › nada aparece quando a leitura falha, e a nova tentativa lê de novo` `user-administration.test.tsx › o conflito de revisão com o texto do servidor mantém o formulário e oferece recarregar` |

## Rotas

| Rota | Autorização | O que faz | Prova |
|---|---|---|---|
| `GET /api/tenant` | pública | Diz o nome do cliente do endereço aberto e onde fica o login dele. Endereço sem cliente, ou de cliente suspenso, responde 404 | `AccessRoutesTest#theLoginIsOfTheAddressTheBrowserOpened()` `TenantIsolationTest#theLoginPageFindsTheClientByItsAddressAndRevealsNoOther()` |
| `GET /api/me/context` | conta ativa | Diz quem é a pessoa, as empresas dela e o que pode fazer em cada uma | `AccessRoutesTest#theContextBelongsToWhoSignsTheToken()` `AuthorizationServiceTest#theContextListsTheCompaniesWithWhatHoldsInEach()` |
| `GET /api/companies/{company}/administration` | administrador da empresa | Devolve o catálogo de permissões, os perfis e onde as pessoas são cadastradas | `AdministrationJsonTest#theDirectoryTravelsWithTheCatalogAndTheProfiles()` `AuthorizationServiceTest#theAdministrationIsReadOnlyByTheAdministrator()` |
| `GET /api/companies/{company}/administration/people` | administrador da empresa | Lista as pessoas em ordem alfabética, sem separar os acentos, 100 por página, com busca por `q` | `UserAdministrationTest#peopleListIsPagedSearchedAndEachPersonIsReadAlone()` `UserAdministrationTest#peopleAreAlphabeticalAcrossPagesWhateverTheAccent()` |
| `GET /api/companies/{company}/administration/people/{id}` | administrador da empresa | Devolve uma pessoa, com o papel, o perfil, as regras e o acesso efetivo | `AdministrationJsonTest#peopleTravelWithTheirRoleProfileAndEffectiveAccess()` |
| `POST /api/companies/{company}/administration/people` | administrador da empresa | Inclui a pessoa e cria o login dela, ou a liga ao login que ela já tem no ERP | `AccessRoutesTest#thePeopleRoutesCreateReadEditAndRemove()` `PersonAdministrationTest#aNewPersonIsWrittenAfterTheLockAndPublishedLast()` |
| `PUT /api/companies/{company}/administration/people/{id}` | administrador da empresa; para mudar nome, login, e-mail ou senha, de todas as empresas da pessoa | Altera o cadastro e os acessos | `PersonAdministrationTest#anEditAdvancesTheRevisionAndTheDirectoryComesLast()` |
| `DELETE /api/companies/{company}/administration/people/{id}` | administrador de todas as empresas da pessoa | Exclui: tira de toda empresa, desliga o login que é daqui e guarda o registro | `PersonAdministrationTest#aRemovedPersonLeavesEveryCompanyAndTheLoginIsDisabledLast()` |
| `POST /api/companies/{company}/administration/profiles` | administrador da empresa | Cria um perfil | `AccessRoutesTest#theProfileRoutesWriteAndTheDirectoryListsThem()` `ProfileAdministrationTest#aProfileIsCreatedOnceWithItsHistory()` |
| `PUT /api/companies/{company}/administration/profiles/{id}` | administrador da empresa | Altera o perfil; quem o usa passa a ter os acessos novos | `ProfileAdministrationTest#anEditChecksTheRevisionAndTheName()` `UserAdministrationTest#profilesGrantWhatTheyHoldAndFollowEveryEdit()` |
| `DELETE /api/companies/{company}/administration/profiles/{id}` | administrador da empresa | Exclui o perfil; quem o usava fica só com as regras pessoais | `ProfileAdministrationTest#aRemovedProfileIsGoneAndAudited()` |
| `GET /api/companies/{company}/administration/history` | administrador da empresa | Devolve o histórico da empresa e do grupo, do mais novo para o mais antigo, 50 por página | `UserAdministrationTest#historyShowsOnlyThisCompanyAndTheGroupNewestFirstInPages()` `AuditTrailTest#aPageOfTheHistoryReadsOnlyItsOwnRows()` |

## Regras de negócio

### Catálogo de permissões

A permissão é concedida por empresa, num perfil ou numa regra da pessoa. Ela só vale junto com as que exige.

| Módulo | Ações | Campos protegidos | O que abre | Exige | Prova |
|---|---|---|---|---|---|
| Parceiros | `parties.open` | nenhum | Consultar e, para quem consulta os relatórios, os clientes do painel | nenhuma | `PermissionRulesTest#everyOptionRequiresTheConsultationOfItsModule()` |
| Parceiros | `parties.write` | nenhum | Cadastrar e alterar | a consulta e os documentos e contatos | `AuthorityTest#writingNeedsTheConsultationAndTheContacts()` |
| Parceiros | nenhuma | `parties.data.contacts` | Documentos e contatos: CPF ou CNPJ, e-mail, telefone e endereço | a consulta | `AuthorityTest#theContactsFieldDoesNotShowWithoutTheConsultation()` |
| Plano de contas | `chart.open` | nenhum | Consultar | nenhuma | `PermissionRulesTest#everyOptionRequiresTheConsultationOfItsModule()` |
| Plano de contas | `chart.write` | nenhum | Cadastrar e alterar | a consulta | `PermissionRulesTest#everyOptionRequiresTheConsultationOfItsModule()` |
| Tesouraria | `treasury.open` | nenhum | Consultar | nenhuma | `PermissionRulesTest#everyOptionRequiresTheConsultationOfItsModule()` |
| Tesouraria | `treasury.write` | nenhum | Cadastrar e alterar contas | a consulta e os saldos | `PermissionRulesTest#everyOptionRequiresTheConsultationOfItsModule()` `TreasuryFieldsTest#balancesLeaveOnlyForWhoMaySeeThem()` |
| Tesouraria | `treasury.transfer` | nenhum | Transferir e estornar | a consulta e os saldos | `PermissionRulesTest#everyOptionRequiresTheConsultationOfItsModule()` `TreasuryFieldsTest#balancesLeaveOnlyForWhoMaySeeThem()` |
| Tesouraria | nenhuma | `treasury.data.balances` | Saldos e extrato: o saldo inicial, o atual, o total e os lançamentos de cada conta, e, para quem consulta os relatórios, o fluxo de caixa e os saldos do painel. O extrato mostra a descrição dos títulos liquidados, também a quem não consulta contas a pagar nem a receber | a consulta | `TreasuryFieldsTest#balancesLeaveOnlyForWhoMaySeeThem()` |
| Contas a pagar | `payables.open` | nenhum | Consultar | nenhuma | `PermissionRulesTest#everyOptionRequiresTheConsultationOfItsModule()` |
| Contas a pagar | `payables.write` | nenhum | Lançar, alterar e cancelar | a consulta | `PermissionRulesTest#everyOptionRequiresTheConsultationOfItsModule()` |
| Contas a pagar | `payables.settle` | nenhum | Liquidar e estornar | a consulta | `PermissionRulesTest#everyOptionRequiresTheConsultationOfItsModule()` |
| Contas a receber | `receivables.open` | nenhum | Consultar | nenhuma | `PermissionRulesTest#everyOptionRequiresTheConsultationOfItsModule()` |
| Contas a receber | `receivables.write` | nenhum | Lançar, alterar e cancelar | a consulta | `PermissionRulesTest#everyOptionRequiresTheConsultationOfItsModule()` |
| Contas a receber | `receivables.settle` | nenhum | Liquidar e estornar | a consulta | `PermissionRulesTest#everyOptionRequiresTheConsultationOfItsModule()` |
| Gestão | `reports.open` | nenhum | Consultar os relatórios, com os totais de contas a pagar e a receber também para quem não consulta nenhuma das duas | nenhuma | `PermissionRulesTest#everyOptionRequiresTheConsultationOfItsModule()` `ReportsTest#onlyWhoOpensTheReportsSeesThem()` |
| Permissões | `admin.open` | nenhum | Administrar pessoas. Só o papel de administrador a dá; perfil e regra pessoal não | o papel de administrador | `AuthorityTest#nobodyElseReachesTheAdministrationNotEvenByAPersonalRule()` `user-administration.test.tsx › administrar pessoas não é permissão de perfil nem de pessoa` |

### Login e cliente

| Regra | Recusa | Prova |
|---|---|---|
| O endereço aberto escolhe o cliente, sem diferenciar maiúsculas. Com um cliente só na instalação, qualquer endereço serve | 404 "Empresa não encontrada." | `TenantLoginsTest#theAddressChoosesItsClientIgnoringCase()` `TenantLoginsTest#aSingleClientAnswersAnyAddressButNotWhenAnotherIsSuspended()` |
| O token só vale assinado pelo login de um cliente ativo, dentro do prazo e emitido para esta API | 401 sem corpo | `TenantAuthenticationTest#aWellSignedTokenStillNeedsTheAudienceTheIssuerAndToBeInForce()` `TenantAuthenticationTest#onlyTokensIssuedForTheFinanceApiAreAccepted()` `TenantIsolationTest#aTokenOfAnUnknownIssuerIsRefused()` `SecurityTest#onlyAValidTokenGetsIn()` |
| Sem as chaves do login, pedidas com limite de 4 segundos para conectar e 4 para ler, não há como conferir o token. A falha é do serviço: a sessão e o formulário aberto continuam na tela, e o log diz o endereço das chaves | 503 "O login não respondeu. Tente de novo em instantes." | `SecurityTest#theLoginOutOfReachIsAnOutageAndNotTheEndOfTheSession()` `ContractTest#declaredResponsesAreTheOnesTheRoutesProduce()` |
| O cliente suspenso perde o acesso no pedido seguinte, e volta quando é reativado | 401 ou 403, sem corpo | `TenantAuthenticationTest#anUnknownOrSuspendedIssuerIsRefused()` `TenantIsolationTest#aSuspendedClientLosesAccessAtOnceAndComesBackWhenReactivated()` |
| Um cliente não alcança nada do outro, nem por um id conhecido, nem numa lista, nem na soma de um relatório | 403 sem corpo, ou 404 pela própria empresa; a lista só traz os registros dela, e o relatório só soma os dela | `TenantIsolationTest#anAdministratorOfOneClientReachesNothingOfTheOther()` `TenantIsolationTest#idsOfTheOtherClientAreNotFoundThroughTheOwnCompany()` `TenantIsolationTest#noListShowsARecordOfTheOtherClient()` `TenantIsolationTest#noReportCountsAFactOfTheOtherClient()` `TenantIsolationTest#anAccountOnlyCountsWithTheIssuerOfItsOwnGroup()` |
| O login mal configurado de um cliente não para os outros | o cliente com defeito fica sem login | `TenantLoginsTest#aClientWithABrokenIssuerDoesNotStopTheOthers()` |

### Empresa escolhida e sessão

| Regra | Recusa | Prova |
|---|---|---|
| A empresa aberta é de cada aba do navegador; a aba nova abre a última escolhida ([ADR 0020](../adr/0020-empresa-escolhida-por-aba.md)) | nenhuma | `account-context.test.tsx › recarregar a aba mantém a empresa dela, e só a aba nova abre a última escolhida no navegador` `account-context.test.tsx › trocar a empresa em outra aba do navegador não troca a desta nem apaga o que foi digitado` |
| O navegador não escolhe uma empresa que o servidor não liberou | a tela pede a escolha | `ui.test.tsx › um valor adulterado no navegador não escolhe empresa` |
| A mudança de permissão chega à tela aberta sem entrar de novo, e só ela remonta a empresa | a tela que a pessoa perdeu fecha | `AccessDecisionsTest#theAdvertisedActionsFollowEachChangeWithTheSameToken()` `account-context.test.tsx › só a mudança das permissões remonta a empresa: a releitura igual mantém o que a pessoa digitou` `account-context.test.tsx › o 403 de um pedido relê o contexto, e quem perdeu o acesso perde a tela aberta` |
| Sem rede ou sem o servidor, a empresa e o que foi digitado continuam na tela | "Sem conexão com o servidor. A tela volta sozinha quando ele responder." | `account-context.test.tsx › sem rede, a empresa continua na tela, e o primeiro acesso avisa em português` `account-context.test.tsx › o servidor fora do ar na releitura mantém a empresa aberta e o que foi digitado` |
| A sessão encerrada e a conta suspensa não mostram empresa nenhuma | a tela pede para entrar de novo | `ui.test.tsx › sessão encerrada e conta suspensa não mostram empresa nenhuma` `account-context.test.tsx › a renovação do token que falha pela rede mantém a empresa e o que foi digitado; a sessão encerrada fecha` |

### Autorização

| Regra | Recusa | Prova |
|---|---|---|
| O administrador alcança tudo, só na própria empresa | 403 sem corpo | `AccessDecisionsTest#theAdministratorReachesEverythingOnlyInTheirOwnCompany()` `UserAdministrationTest#managementRequiresAnAdministratorInTheChosenCompany()` |
| A regra da pessoa vence o perfil, para liberar e para negar; sem regra, vale o perfil | 403 sem corpo | `AuthorityTest#thePersonalRuleBeatsTheProfileToAllowAndToDeny()` `UserAdministrationTest#rulesOfThePersonWinOverTheProfile()` |
| O campo protegido só sai para quem pode vê-lo, e o registro inteiro só para quem pode ver todos os campos dele | o campo não vai, ou 403 sem corpo | `AccessDecisionsTest#wholeRecordsNeedEveryProtectedFieldOfTheirOwnModule()` `CompanyFieldProjectionTest#contactsLeaveOnlyForWhoMaySeeThem()` |
| Toda rota de empresa é conferida; a que não declara o módulo é negada | 403 sem corpo | `CompanyProjectionGuardTest#theControllerModuleGoesToTheWholeRecordsCheck()` `CompanyProjectionGuardTest#withoutAnAccountOrACompanyInThePathTheRouteIsDenied()` `BoundariesTest#everyRouteDeclaresItsAuthorization()` |
| Quem não é administrador é recusado antes de o corpo do pedido ser lido | 403 sem corpo | `AccessRoutesTest#whoIsNotAnAdministratorIsRefusedBeforeTheBodyIsRead()` |
| Toda negativa entra no histórico, e a repetida dentro de um minuto soma na mesma linha ([ADR 0018](../adr/0018-negativa-gravada-na-borda-da-rota.md)) | 403 sem corpo, mesmo quando a gravação falha | `AuditTrailTest#repeatedDenialsWithinAMinuteBecomeOneLineWithACounter()` `DenialConnectionsTest#aDenialThatCannotBeRecordedIsStillADenial()` |
| Muitas negativas ao mesmo tempo não param a API | 403 sem corpo | `DenialPoolTest#simultaneousDenialsNeverWaitForEachOther()` `DenialConnectionsTest#aDenialInsideATransactionHoldsOneConnection()` |

### Pessoas

| Regra | Recusa | Prova |
|---|---|---|
| Nome de 1 a 128 caracteres; login de 3 a 64 letras minúsculas sem acento, números, ponto, hífen ou sublinhado; senha temporária de 12 a 128 | 400 "Nome inválido.", "Use no login de 3 a 64 letras minúsculas sem acento, números, ponto, hífen ou sublinhado.", "Use de 12 a 128 caracteres na senha temporária." | `AdministrationRulesTest#personNameLoginAndPasswordHaveBounds()` `UserAdministrationTest#refusedInputNeverReachesTheDirectory()` |
| A senha temporária é diferente do login | 400 "Use uma senha temporária diferente do login." | `AdministrationRulesTest#theTemporaryPasswordDiffersFromTheLogin()` |
| O e-mail é opcional e precisa parecer um endereço | 400 "E-mail inválido." | `AdministrationRulesTest#emailIsOptionalButMustLookLikeAnAddress()` |
| A pessoa nova precisa de uma senha temporária, que ela troca no primeiro acesso | 400 "Informe uma senha temporária entre 12 e 128 caracteres." sem ela, e "Use de 12 a 128 caracteres na senha temporária." fora do tamanho | `UserAdministrationTest#refusedInputNeverReachesTheDirectory()` `DirectoryIdentityTest#aNewLoginIsCreatedInTheRealmOfTheClientAndAsksForAnotherPassword()` |
| A pessoa cadastrada entra pelo login do cliente com a senha temporária, escolhe a dela e cai na empresa, só com o que lhe foi concedido | a senha antiga deixa de entrar quando o administrador dá outra | `user-administration.spec.ts › um administrador cadastra outro, que entra, deixa o papel com a tela aberta e recebe senha nova` `user-administration.spec.ts › a pessoa com perfil entra só com o que ele concede e, excluída, perde o acesso com a tela aberta` |
| No login de um cliente, dois cadastros não têm o mesmo login nem o mesmo e-mail | 409 "Login já cadastrado.", "Login em uso.", "E-mail em uso." ou "Login ou e-mail em uso." | `DirectoryIdentityTest#aConflictSaysWhetherTheLoginOrTheEmailIsTaken()` `CommandRacesTest#peopleRaceToOneLoginOneRevisionAndOneRemoval()` |
| O cadastro enviado duas vezes cria uma pessoa só | 409 "Este cadastro mudou; recarregue antes de salvar." quando os dados mudaram | `UserAdministrationTest#aRepeatedCreationReturnsThePersonAndAChangedOneIsStale()` `CommandRacesTest#oneCreationSentTwiceLeavesOnePerson()` |
| Quem grava sobre uma leitura antiga é recusado, para não desfazer a mudança de outra pessoa | 409 "Este cadastro mudou; recarregue antes de salvar." | `RevisionTest#staleRevisionsAreConflicts()` |
| A edição de pessoa ou de perfil reenviada depois de uma resposta perdida se confirma, sem outra linha no histórico nem outro pedido ao login: vale quando o gravado é tudo o que ela pede, na revisão seguinte à lida. A que traz senha nova não se confirma, porque a senha não se compara | 409 "Este cadastro mudou; recarregue antes de salvar." quando o gravado é outro, ou com senha nova | `RevisionTest#anEditReplaysOnlyTheNextRevisionThatAlreadyHoldsIt()` `AdministrationRulesTest#aPersonEditReplaysOnlyWhatTheRecordHoldsAndNeverAPassword()` `UserAdministrationTest#aRepeatedEditOrRemovalAnswersLikeTheFirst()` `UserAdministrationTest#profilesGrantWhatTheyHoldAndFollowEveryEdit()` |
| Excluir de novo a pessoa ou o perfil que a própria pessoa já excluiu responde como da primeira vez. Para os outros, o cadastro não existe | 404 "Pessoa não encontrada." ou "Perfil não encontrado." | `UserAdministrationTest#onlyWhoRemovedIsAnsweredLikeTheFirstTime()` `CommandRacesTest#peopleRaceToOneLoginOneRevisionAndOneRemoval()` `CommandRacesTest#profilesRaceToOneNameOneRevisionAndOneRemoval()` |
| A edição, de pessoa ou de perfil, leva todos os campos, e o opcional sem valor vai nulo. O que falta é recusado: supor um valor apagaria o gravado, e no acesso as permissões | 400 "Dados inválidos." | `ResponseContractTest#anEditNamesEveryField()` |
| A senha, o login e o e-mail de um administrador, só ele mesmo muda | 409 "Um administrador não redefine a senha de outro administrador."; para os outros dois, "não altera o login" e "não altera o e-mail" | `IdentityChangeTest#onlyTheOwnerChangesHowAnAdministratorSignsIn()` `UserAdministrationTest#anAdministratorCannotTakeOverTheAccountOfAnother()` |
| O papel de administrador só sai pela mão do titular ([ADR 0019](../adr/0019-toda-empresa-mantem-um-administrador.md)) | 409 "Um administrador não tira o papel de outro administrador." | `AdministratorRoleTest#onlyTheOwnerDropsTheRoleAndOnlyWhenAnotherStays()` |
| Toda empresa mantém um administrador, mesmo quando dois saem ao mesmo tempo | 409 "A empresa precisa de ao menos um administrador." | `AdministratorRoleTest#noCompanyIsLeftWithoutAnAdministrator()` `CommandRacesTest#twoAdministratorsLeavingTogetherKeepOne()` `UserAdministrationTest#theLastAdministratorNeitherLeavesNorDropsTheRole()` |
| Mudar nome, login, e-mail ou senha de quem participa de várias empresas, ou excluir essa pessoa, exige administrar todas elas | 403 sem corpo | `UserAdministrationTest#changingOrRemovingASharedLoginRequiresAuthorityInAllItsCompanies()` |
| A mudança de acesso fica na empresa em que foi feita | nenhuma | `PersonAdministrationTest#aChangeOfAccessStaysInTheCompany()` |
| O papel e a exclusão valem no pedido seguinte | 403 sem corpo | `UserAdministrationTest#promotionRenunciationAndRemovalTakeEffectOnTheNextRequest()` |
| O login só muda junto com o cadastro: se o diretório recusa, nada fica gravado | 503 "Diretório de identidades indisponível." ou a recusa do diretório | `UserAdministrationTest#aRefusalOfTheDirectoryUndoesTheWholeCommand()` `PersonAdministrationTest#aDirectoryRefusalReachesTheCallerToUndoTheTransaction()` |
| O endereço errado do diretório não deixa a API subir, em vez de só falhar no primeiro cadastro | a API não sobe, e o log diz "FINANCE_DIRECTORY_BASE precisa ser um endereço completo, com http:// ou https://" | `DirectoryIdentityTest#anAddressThatIsNotHttpStopsTheStart()` |
| A pessoa excluída libera o login e o e-mail, e o nome dela continua nos registros | nenhuma | `DirectoryIdentityTest#aDisabledLoginFreesItsNameAndEmail()` `AccessSchemaTest#onlyTheRemovedAccountHasNoLogin()` |

### Pessoas mantidas no ERP

O cliente que divide o login com o ERP pode manter as pessoas lá ([ADR 0029](../adr/0029-pessoas-mantidas-no-erp.md)). Quem diz é a coluna `people_source` do `tenant`: `own`, com as pessoas cadastradas aqui, que é o padrão e segue as regras acima; ou `shared`, com elas no ERP. Em `shared`, o Financeiro só consulta o login e decide o acesso:

| Regra | Recusa | Prova |
|---|---|---|
| A pessoa entra pelo login exato e ativo que já tem no ERP, e o nome e o e-mail vêm de lá. Quem não tem nome lá aparece pelo login | 404 "Login não encontrado no ERP." | `SharedPeopleTest#aNewPersonIsLinkedToTheLoginTheyAlreadyHave()` `SharedPeopleTest#whoHasNoActiveLoginThereIsNotIncluded()` `SharedPeopleTest#whatComesFromThereFollowsTheRulesOfTheRecord()` `DirectoryIdentityTest#onlyAnActiveLoginWithThatNameIsFound()` |
| O nome e o e-mail do ERP seguem as regras do cadastro daqui, e o que não vale se corrige lá. O aviso da tela diz isso, e o Login fica marcado | 400 "O nome deste login no ERP passa de 128 caracteres; corrija no ERP." ou "O e-mail deste login no ERP não é válido; corrija no ERP." | `SharedPeopleTest#whatComesFromThereFollowsTheRulesOfTheRecord()` `user-administration.test.tsx › %s que não vale aqui se corrige no ERP: o aviso da tela diz isso, e o Login fica marcado` |
| Sem o diretório no ar, ninguém é incluído | 503 "Diretório de identidades indisponível." | `SharedPeopleTest#withoutTheDirectoryNobodyIsIncluded()` |
| A senha é a do ERP, e nenhuma se informa aqui | 400 "Esta pessoa é cadastrada no ERP; informe só o login." | `SharedPeopleTest#aRefusedInclusionNeverReachesTheDirectory()` |
| Repetir a inclusão não duplica a pessoa, nem quando ela trocou de login no ERP | a mesma pessoa, ou 409 "Login já cadastrado." | `SharedPeopleTest#aRepeatedInclusionReturnsThePersonWithoutAnotherSearch()` `SharedPeopleTest#whoChangedTheirLoginThereIsNotIncludedTwice()` |
| Nome, login, e-mail e senha só mudam no ERP, também os do próprio administrador | 409 "Os dados de login são mantidos no ERP." | `SharedPeopleTest#theLoginDataIsOnlyChangedInTheOtherSystem()` |
| O papel, o perfil e as regras pessoais mudam aqui, como sempre | nenhuma | `SharedPeopleTest#roleProfileAndRulesStayFree()` |
| Excluir tira a pessoa só do Financeiro, e o login continua valendo no ERP. Incluída de novo, ela ganha uma conta nova | nenhuma | `SharedPeopleTest#aRemovalLeavesTheLoginAlone()` `SharedPeopleTest#whoWasRemovedMayComeBack()` `UserAdministrationTest#peopleOfTheOtherSystemComeAndGoWithoutTouchingTheirLogin()` |
| Nada se grava no login a partir daqui, por nenhum caminho | 409 "Os dados de login são mantidos no ERP." | `SharedPeopleTest#noWriteToTheDirectoryGoesAroundTheRule()` |

Limites conhecidos:

- Quem muda de nome, login ou e-mail no ERP continua entrando, mas o cadastro daqui mostra o dado antigo.
- Se alguém troca de login no ERP e outra pessoa recebe o antigo, a inclusão da segunda é recusada com "Login já cadastrado." até a primeira ser excluída daqui, o que libera o login antigo. Se a primeira continua na equipe, é incluída de novo com o login atual.
- Quem é desligado no ERP perde o Financeiro em até 5 minutos, que é a validade do token já emitido.
- Um cliente `shared` não volta para `own` enquanto tiver contas ligadas a logins do ERP: a partir daí, editar e excluir uma pessoa gravariam no login dela, que é o do ERP. O sistema não confere isso. De `own` para `shared`, as contas continuam ligadas ao mesmo login.

### Perfis e regras

| Regra | Recusa | Prova |
|---|---|---|
| O perfil precisa de nome e de ao menos um acesso | 400 "Nome ou descrição inválida." ou "Marque ao menos um acesso." | `AdministrationRulesTest#profilesNeedANameAndAtLeastOneAccess()` |
| O nome do perfil não se repete na empresa | 409 "Já existe um perfil com esse nome." | `AdministrationRulesTest#aProfileNameIsFreeOnlyForTheProfileThatHoldsIt()` `CommandRacesTest#profilesRaceToOneNameOneRevisionAndOneRemoval()` |
| Cada permissão aparece uma vez, existe no catálogo e não é a de administrar | 400 "Regra repetida." ou "Permissão inválida." | `PermissionRulesTest#rulesAreUniqueKnownAndNeverGrantTheAdministration()` |
| A permissão concedida vem com as que exige; só a falta que esta edição abre é recusada | 400 "Marque … em … para …." | `AdministrationRulesTest#personalRulesComeWithWhatTheyRequire()` `PermissionRulesTest#onlyTheGapThisEditOpensIsRefused()` |
| A pessoa só usa perfil da própria empresa | o banco recusa | `AccessSchemaTest#aPersonNeverUsesAProfileOfAnotherCompany()` |

### Histórico

| Regra | Recusa | Prova |
|---|---|---|
| Cada mudança de pessoa, perfil, papel ou regra entra no histórico, com quem, onde, o que mudou e o motivo | nenhuma | `AccessHistoryTest#eachLineNamesWhereItHappenedAndAlwaysHasAReason()` `AccessHistoryTest#anEditRecordsWhatChangedInThePersonRecord()` `AuditTrailTest#eachEntryNamesWhoWhereAndInWhichGroup()` |
| O histórico e o registro do que foi excluído só aceitam inclusão ([ADR 0017](../adr/0017-lancamento-so-de-inclusao.md)) | o banco recusa: "O histórico só aceita inclusão" | `AuditTrailTest#historyAndRemovedRecordsOnlyAcceptNewRows()` |
| O histórico nunca traz o nome de alguém de outro cliente | o id fica sem nome | `AuditTrailTest#aPersonOfAnotherClientIsNeverNamedInTheHistory()` |
| O registro que uma operação tocou aparece pelo nome de hoje: o parceiro, o grupo e a conta do plano, a conta financeira, a transferência e o título pela descrição, com o lugar da parcela, e a liquidação pela data. Vale também para as linhas gravadas antes. Cada contexto dá os nomes dele numa consulta por página | o registro de outra empresa fica sem nome | `PortContractTest#everyContextNamesItsRecordsForTheHistory()` `UserAdministrationTest#historyShowsOnlyThisCompanyAndTheGroupNewestFirstInPages()` `domain-access-history.test.ts › a operação de negócio diz o registro pelo nome, e o detalhe, em português` |
| Só o administrador recebe o histórico: ele traz nomes, valores e datas sem olhar as outras permissões | 403 sem corpo | `AuthorizationServiceTest#theAdministrationIsReadOnlyByTheAdministrator()` `UserAdministrationTest#managementRequiresAnAdministratorInTheChosenCompany()` |
| Cada ação gravada tem um texto próprio na tela | nenhuma | `domain-access-history.test.ts › rótulo do histórico > toda ação gravada tem um rótulo próprio, no passado, sem repetir` |

## Fatos publicados

| Fato | Quando | Quem consome | Prova |
|---|---|---|---|
| `AdministrationChanged` | no fim de cada mudança de pessoa, perfil ou acesso, dentro da mesma transação | ninguém ainda | `FactDisciplineTest#factsNeedAWriteBeforeAndNoneAfter()` `PersonAdministrationTest#aNewPersonIsWrittenAfterTheLockAndPublishedLast()` |

## Dados

Tabelas: `tenant`, `business_group`, `company`, `account`, `user_policy` (a pessoa na empresa), `person_rule`, `access_profile`, `access_profile_right`, `access_audit` e `removed_record`. As duas últimas crescem com o uso e só aceitam inclusão, por gatilho; em `access_audit`, só o contador de negativas repetidas muda.

A visão `account_display` é a que os outros contextos podem ler, para mostrar o nome de quem fez algo.

A coluna `people_source` do `tenant` diz onde as pessoas são cadastradas; o banco só aceita `own` e `shared` (`EnumColumnsTest#everyEnumColumnHasTheKeysOfItsEnum()` `AccessSchemaTest#aClientHasOneOfTheKnownSourcesOfPeople()`).

O `TableOwnershipTest` confere o dono de cada tabela e o `AccessSchemaTest`, as restrições.

## Integrações e configuração

- **Keycloak**, o servidor de login. Cada cliente tem nele um **realm**: uma área com as próprias contas, senhas e chaves. A página se apresenta a ele como `financeiro-web`, e a API aceita só token emitido para `financeiro-api`. O realm só aceita devolver a pessoa à raiz do endereço, no login e no "Sair", e a tela pedida fica guardada na aba enquanto ela entra ([ADR 0028](../adr/0028-o-login-volta-sempre-para-a-raiz.md)). O "Sair" encerra a sessão da pessoa no realm, e não só a do Financeiro: quem usa o realm do ERP sai também de lá, no mesmo navegador, e a aba aberta do ERP pede o login quando o token dela vence. Para criar, alterar e desligar logins, a API se apresenta como `financeiro-directory`; o cliente dela no realm precisa do escopo `kc-admin-api`; o segredo de cada realm é um arquivo `<realm>.secret`, na pasta de `FINANCE_DIRECTORY_SECRETS`, e o endereço vem de `FINANCE_DIRECTORY_BASE`. O login e o e-mail só mudam por aqui, e não pela página da conta do Keycloak: o sistema não saberia da troca, e a próxima edição do cadastro a desfaria. O `scripts/test_infrastructure.py` confere isso, o endereço de volta e o escopo no `infra/realm.json`. Com as pessoas no ERP, a API só procura o login, e nunca grava nele: o `financeiro-directory` desse realm só tem `view-users` e `query-users`. O `scripts/onboard_tenant.py` cadastra esse cliente ([passo a passo](../cadastrar-cliente.md)), o `scripts/test_onboard_tenant.py` confere o que ele cria e o que recusa, e o `scripts/check_onboarding.py`, no estágio `Operations`, o prova num Keycloak e num banco de verdade.
- **Para os outros contextos**, o `access-api` publica: `Authorizer` e `RequiresAction` (conferir a permissão), `OperationAudit` (gravar no histórico), `CompanyLock` (travar a empresa no comando) e `CompanyDirectory` (o dia de hoje no fuso da empresa). E pede uma: `RecordNames`, com que cada contexto dá o nome dos registros que o histórico cita. O `PortContractTest` prova as interfaces; o `AccessRoutesTest`, que a rota com `RequiresAction` entrega a permissão conferida ou responde 403.
