# Parceiros

Contexto: `parties`.

Clientes, fornecedores e colaboradores de cada empresa, num cadastro só. Os termos estão no [glossário](../glossario.md). O código fica em `finance/parties` e `finance/parties-api`; as telas, em `frontend/packages/parties`.

## Telas e ações

| Tela | Ação | Rota | Permissão | Prova |
|---|---|---|---|---|
| Parceiros | Ver todos os parceiros da empresa, com os papéis, o documento e a situação | `GET /api/companies/{company}/parties` | `parties.open` | `parties.test.tsx › lista > mostra cada parceiro na ordem do servidor, com o documento pontuado, e abre a ficha pelo nome` `parties.test.tsx › lista > a página seguinte entra por Mostrar mais` |
| Parceiros | Buscar por nome ou documento e filtrar por papel e situação; a busca e os filtros continuam quando se volta da ficha | `GET /api/companies/{company}/parties` | `parties.open` | `parties.test.tsx › lista > a busca e os filtros vão ao servidor, e continuam quando se volta da ficha` `parties.test.tsx › lista > a busca que o servidor recusa mostra o motivo, sem dizer que nada foi encontrado` `parties.spec.ts › a busca e os filtros levam à ficha, e continuam depois do Voltar` |
| Parceiros | Distinguir o cadastro vazio da busca sem resultado, e tentar de novo quando a leitura falha | `GET /api/companies/{company}/parties` | `parties.open` | `parties.test.tsx › lista > sem nenhum cadastro, convida a fazer o primeiro; sem resultado, oferece limpar os filtros` `parties.test.tsx › lista > a leitura que falha avisa e tenta de novo` |
| Parceiros › Ficha | Consultar um parceiro | `GET /api/companies/{company}/parties/{id}` | `parties.open` | `parties.test.tsx › permissões > quem só consulta não vê botão de gravar, nem abre o formulário pelo endereço` `parties.test.tsx › edição > a ficha que não existe diz isso, e a que falhou tenta de novo` |
| Parceiros (todas) | Ler que falta a permissão, no lugar do documento e dos contatos | `GET /api/companies/{company}/parties` | `parties.open`, sem `parties.data.contacts` | `parties.test.tsx › permissões > quem não vê os contatos lê que falta a permissão, e não um campo vazio` `parties.test.tsx › permissões > para quem vê os contatos, o campo sem valor diz que não foi informado` `parties.spec.ts › quem não vê os contatos consulta o parceiro sem eles, e a tela diz por quê` |
| Parceiros › Novo parceiro | Cadastrar, com a recusa no campo de que ela fala e o reenvio quando a resposta não chega | `POST /api/companies/{company}/parties` | `parties.write` com `parties.data.contacts` | `parties.test.tsx › cadastro > cadastra com uma chave só em dois cliques, abre a ficha e avisa; o Voltar vai à lista` `parties.test.tsx › cadastro > a recusa "%s" aparece no campo %s, e o que foi digitado fica` `parties.test.tsx › cadastro > com o login fora do ar, o que foi digitado fica, e o reenvio leva a mesma chave` `parties.spec.ts › cadastra com a resposta perdida no caminho, edita, inativa e reativa um parceiro` |
| Parceiros › Editar parceiro | Mudar o cadastro, reenviar quando a resposta não chega, e recarregar quando outra pessoa o mudou | `PUT /api/companies/{company}/parties/{id}` | `parties.write` com `parties.data.contacts` | `parties.test.tsx › edição > manda o cadastro inteiro, o campo apagado como nulo, com a situação e a revisão lidas` `parties.test.tsx › edição > a edição sem resposta é reenviada como foi, e o reenvio confirma` `parties.test.tsx › edição > o cadastro que outra pessoa mudou se recarrega, depois de perguntar pelo que foi digitado` `parties.spec.ts › o cadastro que mudou enquanto se editava avisa, e recarregar mostra o que está gravado` |
| Parceiros › Ficha | Inativar e reativar, lendo antes o efeito, e reenviar quando a resposta não chega, mesmo depois de sair e voltar | `PUT /api/companies/{company}/parties/{id}` | `parties.write` com `parties.data.contacts` | `parties.test.tsx › situação > inativar e reativar dizem o efeito, pedem confirmação e gravam só a situação` `parties.test.tsx › situação > a inativação sem resposta se confirma no reenvio de quem saiu da ficha e voltou` `parties.spec.ts › cadastra com a resposta perdida no caminho, edita, inativa e reativa um parceiro` `parties.test.tsx › situação > a ficha que outra pessoa mudou se recarrega na hora, porque nada foi digitado` `parties.test.tsx › situação > o aviso do comando anterior sai quando o seguinte começa, e não fica ao lado da falha dele` |

## Rotas

Todas abaixo de `/api/companies/{company}/parties`. Os corpos e as respostas estão em [`openapi.json`](../openapi.json).

| Rota | Autorização | O que faz | Prova |
|---|---|---|---|
| `GET /api/companies/{company}/parties` | `parties.open` | Lista em ordem alfabética, sem diferenciar caixa nem acento, em páginas de 100 (`after` pede a seguinte). Filtra por `search` (nome ou documento), `role` e `active`. | `PartiesTest#theListFiltersAndFollowsTheAlphabet()`; `PartiesTest#thePagesCoverEveryPartyOnce()` |
| `POST /api/companies/{company}/parties` | `parties.write` com `parties.data.contacts` | Cadastra, ativo e na revisão 1. O reenvio do mesmo `requestId` com os mesmos dados devolve o parceiro que já criou. | `PartiesTest#aPartyIsRegisteredReadAndEdited()`; `PartiesTest#aRepeatedRequestReturnsTheFirstResult()` |
| `GET /api/companies/{company}/parties/{id}` | `parties.open` | O cadastro de um parceiro. | `PartiesTest#aPartyIsRegisteredReadAndEdited()` |
| `PUT /api/companies/{company}/parties/{id}` | `parties.write` com `parties.data.contacts` | Grava o cadastro inteiro por cima, com a situação (`active`) e a revisão lida. Todo campo vai, e o opcional sem valor vai nulo: o que falta é recusado. O reenvio da mesma edição devolve o parceiro que ela gravou. | `PartiesTest#aPartyIsRegisteredReadAndEdited()`; `PartiesTest#aRepeatedEditReturnsTheSavedParty()`; `PartiesTest#onlyTheDeactivationEntersTheHistory()` |

## Regras de negócio

| Regra | Recusa | Prova |
|---|---|---|
| O nome tem de 1 a 160 caracteres, sem contar os espaços das pontas | 400 `Informe um nome de até 160 caracteres.` | `PartyTest#theNameHasUpTo160Characters()` |
| O parceiro tem ao menos um papel; repetir um papel é o mesmo que informá-lo uma vez | 400 `Escolha ao menos um papel.` | `PartyTest#aPartyHasAtLeastOneRoleAndRepeatingOneIsTheSame()` |
| O documento é opcional. Informado, é um CPF ou CNPJ que fecha o dígito verificador, com ou sem letras e pontuação, com qualquer traço no lugar do hífen ([ADR 0021](../adr/0021-cnpj-com-letras.md)) | 400 `CPF ou CNPJ inválido.` | `TaxDocumentTest#acceptsTheAlphanumericCnpj()`; `TaxDocumentTest#acceptsTheWritingOfOtherPrograms()`; `TaxDocumentTest#refusesAnInvalidDocument()`; `TaxDocumentTest#aBlankDocumentIsTheLackOfOne()` |
| Na empresa, um documento é de um parceiro só, ativo ou inativo. Outra empresa tem o próprio cadastro | 409 `Já existe um parceiro com este documento.` | `PartiesTest#aDocumentBelongsToOnePartyOfTheCompany()`; `PartyRacesTest#twoPartiesWithOneDocumentLeaveOne()` |
| E-mail, telefone (até 40 caracteres) e endereço (até 255) são opcionais | 400 `E-mail inválido.`, `Informe um telefone de até 40 caracteres.`, `Informe um endereço de até 255 caracteres.` | `PartyTest#contactsAreOptionalAndLimited()` |
| A edição de quem leu outra revisão é recusada | 409 `Este cadastro mudou; recarregue antes de salvar.` | `PartyTest#anEditOfAnotherRevisionIsRefused()`; `PartyRacesTest#twoEditsOfOneRevisionLeaveOne()` |
| A edição, a inativação ou a reativação reenviada depois de uma resposta perdida se confirma, sem outra linha no histórico: vale quando o gravado é tudo o que ela pede, na revisão seguinte à lida | 409 `Este cadastro mudou; recarregue antes de salvar.` quando o gravado é outro | `PartyTest#aRepeatedEditAsksForWhatThePartyAlreadyIs()`; `PartiesTest#aRepeatedEditReturnsTheSavedParty()` |
| O mesmo `requestId` com outros dados, ou depois de uma edição, é recusado: repetir desfaria a edição em silêncio | 409 `Este cadastro mudou; recarregue antes de salvar.` | `PartyTest#aRepeatedRegistrationIsTheOneThatWasNeverEdited()`; `PartiesTest#aRepeatedRequestReturnsTheFirstResult()` |
| O mesmo pedido enviado duas vezes ao mesmo tempo cria um parceiro só | — | `PartyRacesTest#oneRequestSentTwiceLeavesOneParty()` |
| Nenhum parceiro é excluído. A inativação entra no histórico da empresa como `parties.deactivate`, com a revisão e sem nome nem documento; reativar e editar não entram | — | `PartiesTest#onlyTheDeactivationEntersTheHistory()` |
| Sem `parties.data.contacts`, o documento, o e-mail, o telefone e o endereço vêm nulos | — | `CompanyFieldProjectionTest#contactsLeaveOnlyForWhoMaySeeThem()` |
| Sem `parties.data.contacts`, a busca olha só o nome: achar pelo documento o revelaria | — | `CompanyFieldProjectionTest#whoDoesNotSeeTheDocumentDoesNotFindAPartyByIt()`; `PartyFilterTest#whoDoesNotSeeDocumentsNeverSearchesThem()` |
| Sem `parties.data.contacts`, ninguém grava, mesmo com `parties.write`: apagaria os campos que não vê | 403 sem corpo | `CompanyFieldProjectionTest#writingTakesTheWholeRecord()` |
| O parceiro de outra empresa não existe aqui, nem para quem trabalha nas duas | 404 `Parceiro não encontrado.` | `PartiesTest#aPartyOfAnotherCompanyDoesNotExist()`; `PartiesTest#theSameIdInAnotherCompanyIsAnotherParty()`; `TenantIsolationTest#idsOfTheOtherClientAreNotFoundThroughTheOwnCompany()` |
| Papel desconhecido no filtro e corpo sem um campo obrigatório são recusados. Na edição todos são, até os opcionais: supor o que falta apagaria o gravado | 400 `Papel desconhecido.`, `Dados inválidos.` | `PartiesTest#refusalsSayWhatToFix()`; `ResponseContractTest#anEditNamesEveryField()`; `PartyFilterTest#theRoleComesAsItsKey()` |

As permissões do módulo estão no catálogo, em `acesso.md`.

## Fatos publicados

| Fato | Quando | Quem consome | Prova |
|---|---|---|---|
| `PartiesChanged(company)` | Um parceiro foi cadastrado, alterado, inativado ou reativado. O pedido repetido não publica | Ninguém ainda | `PartiesTest#aRepeatedRequestReturnsTheFirstResult()`; `PartiesTest#aRepeatedEditReturnsTheSavedParty()` |

## Dados

- `party`: o cadastro, com a chave `(company_id, id)`. Únicos por empresa: `document` e `request_id`.
- `party_role`: os papéis de cada parceiro.

Os outros contextos apontam para `(company_id, id)` com chave estrangeira e leem pela porta `Parties` (`finance/parties-api`), que devolve nome, papéis e situação, sem documento nem contatos (`PortContractTest#theSummariesAreOfThePartiesOfTheCompany()`).
