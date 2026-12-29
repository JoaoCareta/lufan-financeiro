# 0022: O plano de contas tem dois níveis: o grupo, com a natureza, e a conta

Data: 28/12/2026. Situação: aceita.

## Contexto

Todo título precisa dizer do que ele é, para o DRE somar receitas e despesas sem ninguém reclassificar nada no fim do mês. Um plano contábil aceita uma árvore de qualquer profundidade, com contas que só somam e contas que recebem lançamento. Quem usa este sistema quer saber quanto gastou com aluguel, e não montar uma árvore.

## Decisão

- **O título se classifica sempre numa conta** (`ChartAccount`), nunca num grupo: não há lançamento "solto" no grupo que o detalhe das contas não explique.
- **O grupo (`ChartGroup`) organiza o DRE e dá a natureza** (`Nature`: receita ou despesa) às contas dele. A natureza se escolhe na criação e não se edita, e a conta só muda para um grupo da mesma natureza: o que já foi classificado não troca de sinal.
- **São dois níveis, sem árvore livre.** O grupo não tem grupo acima, e a conta não tem conta abaixo.
- As regras que olham os vizinhos (nome e código únicos, grupo ativo) moram no `Chart`, a árvore inteira da empresa lida com ela travada. São dezenas de linhas, e não milhares.
- Nada é excluído. A conta é utilizável enquanto ela e o grupo dela estão ativos (`ChartAccountSummary.usable`).

## Consequências

- O DRE é uma soma por conta e outra por grupo, sem recursão.
- Quem quer um terceiro nível usa o código da conta (`3.1.02`) para ordenar, ou mais grupos. Se um dia isso não bastar, um ADR novo revê este.
- A conta criada na natureza errada não é corrigida por edição: inativa-se e cria-se outra.

Quem mantém: `ChartTest.anAccountStaysWithinItsNature`, `ChartTest.anAccountEntersOnlyAnActiveGroup` e `ChartTest.anAccountIsUsableWhileItAndItsGroupAreActive`.
