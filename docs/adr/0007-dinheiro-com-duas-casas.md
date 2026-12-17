# 0007: Dinheiro tem duas casas em todo o sistema e viaja como texto

Data: 15/12/2026. Situação: aceita.

## Contexto

Centavo perdido em arredondamento faz o total não bater com a soma das parcelas. O número com ponto flutuante do JavaScript não representa todo valor em centavos, e cada lugar que arredonda por conta própria é uma diferença a mais para procurar.

## Decisão

- Dinheiro é `Money` (kernel): sempre duas casas, arredondado meio para cima ao nascer. Nenhum outro lugar arredonda.
- No JSON ele viaja como texto decimal (`"1234.50"`). A API confere o que chega com `moneyText`, com o teto do `Caps`.
- Dividir em parcelas é `Money.split`: as partes somam exatamente o total, e a diferença dos centavos fica na última.
- Na tela, a conta é feita em centavos inteiros (`bigint`), e o texto `R$ 1.234,50` sai de um lugar só, o `@finance/shared`.

## Consequências

- O total de um parcelamento bate com o valor digitado, centavo por centavo.
- A conta que precisa de mais casas no meio do caminho faz a divisão com precisão cheia e só então vira `Money`.

Quem mantém: `KernelValuesTest`, `MoneySplitTest`, `BoundariesTest` (`moneyTravelsTypedInContracts`, `decimalsTravelTypedInContracts`, `moneyIsRoundedInTheKernel`, `moneyTextLivesInTheKernel`) e as regras de dinheiro do `frontend/eslint.config.js`.
