# Parceiros

Contexto: `parties`.

Clientes, fornecedores e colaboradores de cada empresa, num cadastro só. Os termos estão no [glossário](../glossario.md).

## Rotas

Todas abaixo de `/api/companies/{company}/parties`. Os corpos e as respostas estão em [`openapi.json`](../openapi.json).

| Rota | Autorização | O que faz | Prova |
|---|---|---|---|
| `GET /api/companies/{company}/parties` | `parties.open` | Lista em ordem alfabética, sem diferenciar caixa nem acento, em páginas de 100 (`after` pede a seguinte). Filtra por `search` (nome ou documento), `role` e `active`. | `PartiesTest#theListFiltersAndFollowsTheAlphabet()`; `PartiesTest#thePagesCoverEveryPartyOnce()` |
| `POST /api/companies/{company}/parties` | `parties.write` com `parties.data.contacts` | Cadastra, ativo e na revisão 1. O reenvio do mesmo `requestId` com os mesmos dados devolve o parceiro que já criou. | `PartiesTest#aPartyIsRegisteredReadAndEdited()`; `PartiesTest#aRepeatedRequestReturnsTheFirstResult()` |
| `GET /api/companies/{company}/parties/{id}` | `parties.open` | O cadastro de um parceiro. | `PartiesTest#aPartyIsRegisteredReadAndEdited()` |
| `PUT /api/companies/{company}/parties/{id}` | `parties.write` com `parties.data.contacts` | Grava o cadastro inteiro por cima, com a situação (`active`) e a revisão lida. Todo campo vai, e o opcional sem valor vai nulo: o que falta é recusado. | `PartiesTest#aPartyIsRegisteredReadAndEdited()`; `PartiesTest#onlyTheDeactivationEntersTheHistory()` |

## Regras de negócio

| Regra | Recusa | Prova |
|---|---|---|
| O nome tem de 1 a 160 caracteres, sem contar os espaços das pontas | 400 `Informe um nome de até 160 caracteres.` | `PartyTest#theNameHasUpTo160Characters()` |
| O parceiro tem ao menos um papel; repetir um papel é o mesmo que informá-lo uma vez | 400 `Escolha ao menos um papel.` | `PartyTest#aPartyHasAtLeastOneRoleAndRepeatingOneIsTheSame()` |
| O documento é opcional. Informado, é um CPF ou CNPJ que fecha o dígito verificador, com ou sem letras e pontuação, com qualquer traço no lugar do hífen ([ADR 0021](../adr/0021-cnpj-com-letras.md)) | 400 `CPF ou CNPJ inválido.` | `TaxDocumentTest#acceptsTheAlphanumericCnpj()`; `TaxDocumentTest#acceptsTheWritingOfOtherPrograms()`; `TaxDocumentTest#refusesAnInvalidDocument()`; `TaxDocumentTest#aBlankDocumentIsTheLackOfOne()` |
| Na empresa, um documento é de um parceiro só, ativo ou inativo. Outra empresa tem o próprio cadastro | 409 `Já existe um parceiro com este documento.` | `PartiesTest#aDocumentBelongsToOnePartyOfTheCompany()`; `PartyRacesTest#twoPartiesWithOneDocumentLeaveOne()` |
| E-mail, telefone (até 40 caracteres) e endereço (até 255) são opcionais | 400 `E-mail inválido.`, `Informe um telefone de até 40 caracteres.`, `Informe um endereço de até 255 caracteres.` | `PartyTest#contactsAreOptionalAndLimited()` |
| A edição de quem leu outra revisão é recusada | 409 `Este cadastro mudou; recarregue antes de salvar.` | `PartyTest#anEditOfAnotherRevisionIsRefused()`; `PartyRacesTest#twoEditsOfOneRevisionLeaveOne()` |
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
| `PartiesChanged(company)` | Um parceiro foi cadastrado, alterado, inativado ou reativado. O pedido repetido não publica | Ninguém ainda | `PartiesTest#aRepeatedRequestReturnsTheFirstResult()` |

## Dados

- `party`: o cadastro, com a chave `(company_id, id)`. Únicos por empresa: `document` e `request_id`.
- `party_role`: os papéis de cada parceiro.

Os outros contextos apontam para `(company_id, id)` com chave estrangeira e leem pela porta `Parties` (`finance/parties-api`), que devolve nome, papéis e situação, sem documento nem contatos (`PortContractTest#theSummariesAreOfThePartiesOfTheCompany()`).
