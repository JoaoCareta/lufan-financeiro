# 0013: Todo decimal digitado tem no máximo duas casas, na tela e na API

Data: 15/12/2026. Situação: aceita.

## Contexto

O [0007](0007-dinheiro-com-duas-casas.md) vale para o dinheiro guardado. Falta dizer o que acontece com o que a pessoa digita: arredondar "10,555" em silêncio grava um valor que ela não escreveu, e "1.500" pode ser mil e quinhentos ou um e meio.

## Decisão

- O kernel diz quantas casas o digitado tem: `Limits.TYPED_SCALE`, duas. A terceira é recusada, e nunca arredondada, com a mesma frase na tela e na API: "Informe no máximo 2 casas decimais."
- A tela lê em português: a vírgula separa os centavos, e o ponto só separa milhares, de três em três. "1.500" é mil e quinhentos; "1.5" é recusado, porque não dá para saber o que a pessoa quis dizer.
- O campo fica como a pessoa escreveu. A conversão para o texto da API acontece no envio, num lugar só (`parseDecimal`).
- A recusa fica na borda do que se digita. A conta interna usa a precisão de que precisa.

## Consequências

- Ninguém encontra gravado um valor diferente do que digitou.
- Uma taxa com mais de duas casas, quando aparecer, pede um ADR que reveja este.

Quem mantém: `KernelValuesTest.typedDecimalsTakeAtMostTwoPlaces`, `frontend/tests/decimal-input.test.tsx` e os testes de `decimal` em `shared.test.tsx`.
