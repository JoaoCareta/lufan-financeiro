# 0011: Um módulo do Gradle e um pacote do npm por contexto; os outros só veem o `-api`

Data: 15/12/2026. Situação: aceita.

## Contexto

Com todo o código num projeto só, qualquer arquivo importa qualquer outro, e a fronteira entre dois assuntos depende de alguém notar na revisão.

## Decisão

Cada contexto do back-end tem dois módulos: `<contexto>-api`, com o que os outros podem usar, e `<contexto>`, com `domain`, `application` e `adapters`. O Acesso fica em `platform/`, ao lado da base comum (`kernel`, `persistence`, `web`); os contextos do negócio ficam em `finance/`. O `finance/app` junta tudo, sobe a aplicação e guarda os testes do sistema inteiro. No front, cada contexto é um pacote em `frontend/packages/`, ao lado do `shared` e do `app`.

As dependências seguem cinco regras:

1. A plataforma não depende de nenhum módulo do Financeiro, e do negócio só tem os nomes (permissões, módulos das rotas e operações do histórico); no front, o `shared` não conhece contexto nenhum.
2. Um contexto chega a outro só pelo `-api`; no front, só pelo `index.ts` do pacote.
3. Um `-api` depende do kernel e de outros `-api`, e não usa Spring.
4. Só o `finance:app` (no front, o `app`) depende das implementações.
5. A dependência declarada é exatamente a importada.

O `domain` não tem módulo próprio: ele não é usado fora do contexto, e as camadas já são conferidas por teste.

## Consequências

- O compilador recusa o `import` errado antes de qualquer teste.
- Cada módulo testa e mede a mutação sozinho.
- Um contexto novo custa mais arquivos de build; os plugins de `build-logic` deixam cada um com poucas linhas. O passo a passo está em [como criar uma feature](../como-criar-feature.md).

Quem mantém: `ModuleGraphTest`, `frontend/tests/package-graph.test.ts` e `BoundariesTest.layersPointInward`.
