# 0012: Toda regra que dá para reconhecer no código reprova por teste, e cada regra prova que reprova

Data: 15/12/2026. Situação: aceita.

## Contexto

Regra escrita só em documento depende de quem revisa lembrar dela. Com muita gente, ou muita máquina, escrevendo código, a que não reprova deixa de valer aos poucos.

## Decisão

- Cada regra do projeto que se reconhece no código, no banco ou na execução é um teste que reprova. Ao conjunto chamamos **harness**. A lista, com o nome de cada teste, está no [AGENTS.md](../../AGENTS.md).
- Cada regra prova que reprova: tem um exemplo errado no `HarnessSelfTest`, em `scripts/test_*.py`, em `lint-rules.test.ts` ou na passada `detektLayersSelfTest`.
- **O comportamento também tem retrato**: um arquivo versionado com o que o sistema faz hoje, que um teste compara com o sistema no ar. Há um de rotas e permissões, um de respostas e consultas por rota e um das telas. Mudou, a diferença aparece no PR e alguém a aceita de propósito.
- **O que existe está descrito e provado.** O [mapa de comportamento](../comportamento/README.md) lista telas, rotas, permissões, regras e fatos, cada um com o teste que o prova, e o inventário `docs/qa/testes.txt` não deixa um teste sumir.
- Não há lista de exceções nem comentário que cale uma regra. A que atrapalha é revista por um ADR novo, para todos.
- O que nenhuma regra alcança, como um nome ruim ou uma regra de negócio sem teste, fica com quem revisa. A revisão por IA (`ai-review.yml`) comenta o PR, e nunca o reprova.

## Consequências

- A lista de conferência do PR fica curta: só o que é manual.
- A verificação completa demora mais, porque cada consulta dos testes de banco é contada e passa pelo `EXPLAIN`.
- Uma regra que lê texto pode acusar o que está certo. O conserto é na regra, com o caso no autoteste, e não no código para escapar dela.

Quem mantém: `BoundariesTest.everyRuleHasASelfTest` e `lintIsNeverSilenced`, `scripts/behavior_map.py`, `scripts/inventory.py` e os retratos (`SystemPortraitTest`, `HttpPortraitTest` e `portrait.spec.ts`).
