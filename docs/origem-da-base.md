# Origem da base

A base técnica foi copiada uma vez do ERP Industrial, commit `7d33acc5`, de 15/12/2026, e adaptada. Os dois projetos seguem separados: nada é sincronizado. Os nomes trocados estão na seção 3.2 do [plano mestre](plano-mestre.md).

## O que veio e o que saiu

Cada tarefa da fundação acrescenta aqui a parte que traz.

| Parte | Veio | Saiu ou mudou |
|---|---|---|
| `gradle/`, `gradlew*`, `detekt*.yml`, `ruff.toml` | tudo | o apelido `jackson-annotations` do catálogo de versões, que só os contratos da fábrica usavam |
| `build-logic/`, `tools/mutation-filter/` | tudo | só os nomes |
| `platform/kernel/` | erros, paginação, `Keyed`, textos, datas, dinheiro, `Shown` | abaixo |
| `platform/persistence/` | tudo | recebeu do kernel o que é SQL: `FilteredQuery`, com a busca por texto (`containing`), e `IN_CHUNK` |
| `platform/web/` | segurança, erros, rotas, prontidão, endereço do cliente, valores do kernel no JSON e limites de leitura | a API aceita só a audiência `financeiro-api`; abaixo |
| `platform/access-api/` | permissões, marcas das rotas, `Authorizer`, escopo do registro, auditoria de operação, trava e calendário da empresa | abaixo |
| `platform/access/` | o domínio: autoridade, catálogo, regras pessoais, pessoas, perfis, histórico e login por cliente | abaixo |
| `scripts/` | `modules.py` (só `modules` e `junit_reports`), `check_test_results.py`, `lint-requirements.txt` | um `settings.gradle.kts` sem módulo agora reprova |
| `.github/workflows/` | testes unitários, qualidade do back-end, Ruff e mutação do back-end | a mutação usa o espelho do Maven, como os outros jobs |

Do kernel saíram:

- o que descreve a fábrica: `Route.kt`, `CatalogChanged`, `OrderLabel`, `Quantity`, `UnitCost`, `BasisPoints`, os tetos de kits, unidades e preço unitário, os limites de etapa, canal de venda, ficha e estoque, e em `Shown`, `Finished`, `ContractUnit`, `Reach`, `Label`, `Reais` e `Percent`;
- o que só os contextos da fábrica usavam: `browserOffset`, `Text.ALPHABETICAL`, `Limits.NOTE`, `Caps.text`, `DecimalText.parsePositive`, `BigDecimal.plain` e as contas soltas sobre `BigDecimal` e `Long` (`fitsTyped`, `requireTyped`, `roundedTyped`, `roundedToCents`, `dividedToCents`, `dividedToNearest`).

Entraram `Money.minus`, `Money.split` e `DueDate`.

Do web saíram os leitores de campo do corpo JSON (`integerAtLeast`, `allow`, `optionalText`, `decimalText`, `positiveDecimal`, `listOrSingle`, `materialItem` e os demais) e os leitores de etapa e de quantidade do `ValueJson`: só os controladores da fábrica os usavam, e boa parte servia a `PATCH`, que aqui não existe. A primeira rota que receber dinheiro traz o `decimalText` de volta: ele recusa o número do JSON e só aceita o texto, que `moneyText` confere.

Do Acesso saíram:

- setores, equipes, perfis por setor ou por grupo, contas do modelo antigo, chaves antigas de permissão (`canonical`, `legacy`) e as ações concedidas fora do catálogo;
- `AccountNames` e `Correction`, que só os contextos da fábrica usavam;
- `Capability` (o resumo do que a tela pode fazer) e a revisão de acesso: a lista `actions` de cada empresa já traz todas as ações e os campos que valem, e a tela decide por ela.

A autoridade ficou com três fontes: o papel de administrador, a regra pessoal e o perfil, nessa ordem. No ERP, a conferência do que uma regra exige comparava as regras antigas com o perfil novo; aqui o antes e o depois usam cada um o próprio perfil. "Cadastrar e alterar" exige também o campo protegido "Documentos e contatos", porque quem não vê o campo o apagaria ao salvar.

## Como trazer uma correção do ERP

1. No repositório do ERP, veja o que mudou no arquivo desde a cópia: `git diff 7d33acc5..master -- platform/kernel`.
2. Confira se o problema existe aqui: escreva o teste que falha.
3. Aplique a correção à mão, com os nomes daqui. Não copie o arquivo inteiro: ele traria de volta o que saiu.
4. Cite o commit do ERP na descrição do PR.
