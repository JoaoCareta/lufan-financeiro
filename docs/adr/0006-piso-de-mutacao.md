# 0006: O domínio mata ao menos 90% dos mutantes, em cada módulo

Data: 15/12/2026. Situação: aceita.

## Contexto

A cobertura diz que um teste passou por uma linha, não que ele perceberia uma mudança nela. O teste de mutação altera a regra (troca `<` por `<=`, nega uma condição, devolve nulo) e conta quantas alterações os testes percebem.

## Decisão

- O workflow `mutation.yml` roda toda noite e falha abaixo de **90%**, com o Pitest no back-end e o Stryker no front.
- O alvo é onde moram as regras: `finance.*.domain` e `finance.shared.kernel` no back-end; `src/domain` de cada pacote e os arquivos sem tela do `app` no front.
- Cada módulo e cada pacote passa do piso sozinho, só com os testes rápidos: os que não sobem o Spring, com a marca `@Tag("unit")`, e os do Vitest.
- Uma exclusão só: a conferência de nulo que o compilador Kotlin insere em valor vindo do Java. Ninguém a escreve e nenhum teste a enxerga. O filtro (`tools/mutation-filter`) tira essa instrução e mantém as outras alterações da mesma linha.
- O que cada rota devolve também tem retrato ([0012](0012-harness-confere-o-comportamento.md)): o `DomainJsonContractTest` compara o JSON de cada tipo de resposta com o arquivo versionado.

## Consequências

- Regra nova sem teste que a quebre derruba a nota da noite, e não o PR: quem implementa pode medir antes com `./gradlew pitest --continue -PmutationThreshold=90` e `npm run mutation`.
- O piso fica abaixo de 100% porque algumas alterações não mudam resultado nenhum.

Quem mantém: `mutation.yml`, `thresholds.break` em `frontend/stryker.config.json`, `scripts/test_infrastructure.py`, que reprova o módulo com domínio e o pacote do front que a noite não alcança, `BoundariesTest.springFreeTestsAreTagged` e `DomainJsonContractTest`.
