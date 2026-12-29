# Plano de contas

Contexto: `chart`.

Os grupos e as contas em que cada empresa classifica as receitas e as despesas, em dois níveis ([ADR 0022](../adr/0022-plano-de-contas-em-dois-niveis.md)). Os termos estão no [glossário](../glossario.md). O código fica em `finance/chart` e `finance/chart-api`; as telas, em `frontend/packages/chart`.

## Telas e ações

| Tela | Ação | Rota | Permissão | Prova |
|---|---|---|---|---|
| Plano de contas | Ver os grupos e as contas ativos, separados em receitas e despesas, e pedir também os inativos; a escolha continua quando se volta de um formulário | `GET /api/companies/{company}/chart` | `chart.open` | `chart.test.tsx › lista > separa receitas e despesas, com as contas dentro de cada grupo` `chart.test.tsx › lista > esconde os inativos até a pessoa pedir` `chart.spec.ts › quem só consulta vê o plano da empresa, sem nenhum comando` |
| Plano de contas | Distinguir o plano vazio do que só tem inativos, e tentar de novo quando a leitura falha | `GET /api/companies/{company}/chart` | `chart.open` | `chart.test.tsx › lista > sem nenhum grupo, convida a criar o primeiro: para quem pode %o` `chart.test.tsx › lista > a natureza sem grupo e o grupo só com inativos dizem o que falta` `chart.test.tsx › lista > a natureza só com grupos inativos diz isso` `chart.test.tsx › lista > a leitura que falha avisa e tenta de novo` |
| Plano de contas (todas) | Não ver comando nenhum, nem abrir formulário pelo endereço | `GET /api/companies/{company}/chart` | `chart.open`, sem `chart.write` | `chart.test.tsx › quem só consulta não vê botão de gravar nem abre o formulário pelo endereço: %s` `chart.spec.ts › quem só consulta vê o plano da empresa, sem nenhum comando` |
| Plano de contas › Novo grupo | Cadastrar um grupo numa natureza, com a recusa no campo de que ela fala | `POST /api/companies/{company}/chart/groups` | `chart.write` | `chart.test.tsx › cadastro > dois cliques em Salvar mandam um pedido só; o grupo novo aparece, com o aviso` `chart.test.tsx › cadastro > a recusa "%s" ao gravar um grupo aparece no campo %s` `chart.spec.ts › cria um grupo e uma conta com a resposta perdida no caminho, renomeia, inativa e reativa` |
| Plano de contas › Nova conta | Cadastrar uma conta num grupo ativo, com a recusa no campo de que ela fala e o reenvio quando a resposta não chega. Sem grupo ativo, o botão não aparece | `POST /api/companies/{company}/chart/accounts` | `chart.write` | `chart.test.tsx › cadastro > a conta entra num grupo ativo, e o código em branco vai nulo` `chart.test.tsx › cadastro > a recusa "%s" ao gravar uma conta aparece no campo %s` `chart.test.tsx › cadastro > com o login fora do ar, o que foi digitado fica, e o reenvio leva a mesma chave` `chart.test.tsx › lista > sem grupo ativo, não oferece cadastrar conta` `chart.spec.ts › cria um grupo e uma conta com a resposta perdida no caminho, renomeia, inativa e reativa` |
| Plano de contas › Editar grupo | Renomear, com a natureza só dita, e recarregar quando outra pessoa mudou o cadastro | `PUT /api/companies/{company}/chart/groups/{id}` | `chart.write` | `chart.test.tsx › edição > o grupo muda só de nome: a natureza é dita e não vai` `chart.test.tsx › edição > o cadastro que outra pessoa mudou se recarrega, depois de perguntar: %s` `chart.test.tsx › edição > o endereço de um cadastro que não existe diz isso e leva de volta: %s` |
| Plano de contas › Editar conta | Mudar o nome, o código e o grupo, só entre os ativos da mesma natureza, e recarregar quando outra pessoa mudou o cadastro | `PUT /api/companies/{company}/chart/accounts/{id}` | `chart.write` | `chart.test.tsx › edição > a conta manda o cadastro inteiro, com a situação e a revisão lidas, e só muda para grupo da mesma natureza` `chart.test.tsx › edição > a conta de um grupo inativo é editada sem sair dele` `chart.test.tsx › edição > o cadastro que outra pessoa mudou se recarrega, depois de perguntar: %s` |
| Plano de contas | Inativar e reativar um grupo, lendo antes o efeito nas contas dele | `PUT /api/companies/{company}/chart/groups/{id}` | `chart.write` | `chart.test.tsx › situação > inativar um grupo diz que as contas dele deixam de ser oferecidas` `chart.spec.ts › cria um grupo e uma conta com a resposta perdida no caminho, renomeia, inativa e reativa` |
| Plano de contas | Inativar e reativar uma conta, lendo antes o efeito, e reenviar quando a resposta não chega, mesmo depois de sair e voltar | `PUT /api/companies/{company}/chart/accounts/{id}` | `chart.write` | `chart.test.tsx › situação > inativar e reativar uma conta gravam só a situação, e a tela acompanha` `chart.test.tsx › situação > a inativação sem resposta se confirma no reenvio de quem saiu e voltou` `chart.test.tsx › situação > a situação que outra pessoa mudou se recarrega na hora, e o aviso anterior não fica ao lado da recusa` `chart.test.tsx › situação > a resposta que chega depois não tira a pessoa do formulário que ela abriu` |

## Rotas

Todas abaixo de `/api/companies/{company}/chart`. Os corpos e as respostas estão em [`openapi.json`](../openapi.json).

| Rota | Autorização | O que faz | Prova |
|---|---|---|---|
| `GET /api/companies/{company}/chart` | `chart.open` | O plano inteiro, com os inativos: os grupos por natureza e nome e, em cada um, as contas por código, com as sem código no fim, e nome. | `ChartRoutesTest#theTreeIsRegisteredReadAndEdited()` |
| `POST /api/companies/{company}/chart/groups` | `chart.write` | Cadastra um grupo, ativo e na revisão 1. O reenvio do mesmo `requestId` com os mesmos dados devolve o grupo que já criou. | `ChartRoutesTest#theTreeIsRegisteredReadAndEdited()`; `ChartRoutesTest#aRepeatedRequestReturnsTheFirstResult()` |
| `PUT /api/companies/{company}/chart/groups/{id}` | `chart.write` | Renomeia, inativa ou reativa o grupo pela revisão lida. O reenvio da mesma edição devolve o grupo que ela gravou. | `ChartRoutesTest#theTreeIsRegisteredReadAndEdited()`; `ChartRoutesTest#aRepeatedRequestReturnsTheFirstResult()` |
| `POST /api/companies/{company}/chart/accounts` | `chart.write` | Cadastra uma conta num grupo, com o reenvio como o do grupo. | `ChartRoutesTest#theTreeIsRegisteredReadAndEdited()`; `ChartRoutesTest#aRepeatedRequestReturnsTheFirstResult()` |
| `PUT /api/companies/{company}/chart/accounts/{id}` | `chart.write` | Grava o cadastro inteiro por cima, com o grupo, a situação e a revisão lida. O código vai nulo quando a conta não tem um: o que falta é recusado. O reenvio é como o do grupo. | `ChartRoutesTest#theTreeIsRegisteredReadAndEdited()`; `ChartRoutesTest#aRepeatedRequestReturnsTheFirstResult()`; `ResponseContractTest#anEditNamesEveryField()` |

## Regras de negócio

| Regra | Recusa | Prova |
|---|---|---|
| O nome de um grupo ou de uma conta tem de 1 a 160 caracteres, sem contar os espaços das pontas | 400 `Informe um nome de até 160 caracteres.` | `ChartTest#aNameHasUpTo160Characters()` |
| O nome do grupo é único na natureza, sem diferenciar caixa nem acento, contando os inativos | 409 `Já existe um grupo com este nome.` | `ChartTest#aGroupNameIsUniqueWithinItsNature()`; `ChartRacesTest#twoRecordsWithOneNameLeaveOne()` |
| O nome da conta é único no grupo, do mesmo jeito | 409 `Já existe uma conta com este nome neste grupo.` | `ChartTest#anAccountNameIsUniqueWithinItsGroup()`; `ChartRacesTest#twoRecordsWithOneNameLeaveOne()` |
| O código da conta é opcional, de até 20 letras sem acento, números, pontos ou hífens. É gravado em maiúsculas e único na empresa | 400 `Informe um código de até 20 letras, números, pontos ou hífens.`; 409 `Já existe uma conta com este código.` | `ChartTest#aCodeIsOptionalUppercasedAndUnique()`; `ChartRoutesTest#refusalsSayWhatToFix()` |
| A conta nova, ou a que muda de grupo, só entra num grupo ativo da empresa. A que já estava num grupo inativado continua editável | 400 `Escolha um grupo ativo.` | `ChartTest#anAccountEntersOnlyAnActiveGroup()` |
| A conta só muda para um grupo da mesma natureza, e a natureza do grupo não muda: o que já foi classificado não troca de sinal | 400 `A conta só muda para um grupo da mesma natureza.` | `ChartTest#anAccountStaysWithinItsNature()` |
| Nenhum grupo e nenhuma conta são excluídos. A conta inativa, ou a de grupo inativo, deixa de ser utilizável por um registro novo | — | `ChartTest#anAccountIsUsableWhileItAndItsGroupAreActive()`; `PortContractTest#theChartAnswersWithTheAccountsOfTheCompany()` |
| A inativação de um grupo ou de uma conta entra no histórico, uma vez só. Editar e reativar não entram | — | `ChartRoutesTest#onlyTheDeactivationEntersTheHistory()`; `ChartTest#onlyAnActiveRecordIsDeactivated()` |
| A edição de quem leu outra revisão é recusada | 409 `Este cadastro mudou; recarregue antes de salvar.` | `ChartTest#anEditOfAnotherRevisionIsRefused()`; `ChartRacesTest#twoEditsOfOneRevisionLeaveOne()` |
| O pedido repetido se confirma sem gravar de novo. Com outros dados, ou depois de uma edição, é recusado | 409 `Este cadastro mudou; recarregue antes de salvar.` | `ChartTest#aReplayComparesEveryField()`; `ChartRoutesTest#aRepeatedRequestReturnsTheFirstResult()` |
| O mesmo pedido enviado duas vezes ao mesmo tempo cria um registro só | — | `ChartRacesTest#oneRequestSentTwiceLeavesOneRecord()` |
| O grupo e a conta de outra empresa não existem aqui, nem para quem trabalha nas duas | 404 `Grupo não encontrado.` ou `Conta não encontrada.` | `ChartRoutesTest#theSameIdInAnotherCompanyIsAnotherAccount()`; `TenantIsolationTest#idsOfTheOtherClientAreNotFoundThroughTheOwnCompany()` |
| Quem só consulta não grava | 403 sem corpo | `ChartRoutesTest#whoOnlyReadsDoesNotWrite()` |

As permissões do módulo estão no catálogo, em `acesso.md`. Nenhum campo do plano é protegido. Entram no histórico a inativação de um grupo (`chart.group.deactivate`) e a de uma conta (`chart.account.deactivate`), com a revisão.

## Fatos publicados

| Fato | Quando | Quem consome | Prova |
|---|---|---|---|
| `ChartChanged(company)` | Um grupo ou uma conta foi cadastrado, alterado, inativado ou reativado. O pedido repetido não publica | Ninguém ainda | `ChartRoutesTest#aRepeatedRequestReturnsTheFirstResult()` |

## Dados

- `chart_group`: os grupos, com a chave `(company_id, id)`. Únicos por empresa: `(nature, name)` e `request_id`.
- `chart_account`: as contas, com a mesma chave. Únicos por empresa: `(group_id, name)`, `code` e `request_id`.

As chaves únicas do banco comparam o texto exato e são só a rede: o domínio compara sem caixa nem acento, com a empresa travada. O plano é um cadastro pequeno, e toda leitura traz a árvore inteira.

Os outros contextos apontam para `(company_id, id)` com chave estrangeira e leem pela porta `ChartAccounts` (`finance/chart-api`), que devolve o código, o nome, o grupo, a natureza e se a conta é utilizável (`PortContractTest#theChartAnswersWithTheAccountsOfTheCompany()`).
