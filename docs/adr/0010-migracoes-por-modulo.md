# 0010: Cada módulo do banco tem as próprias migrações e o próprio histórico, só para a frente

Data: 15/12/2026. Situação: aceita.

## Contexto

Numa pasta só de migrações, o esquema do acesso e o do financeiro ficariam misturados, e uma branch de cada assunto disputaria o mesmo número.

## Decisão

Um módulo do banco é um `SchemaModule`: uma chave, uma pasta e a ordem em que sobe, com o próprio histórico do Flyway (`flyway_history_<chave>`). Hoje há três, nesta ordem: `platform` (`db/platform`, do Acesso), `finance` (`db/finance`, dos contextos do negócio) e `demo` (`seed/demo`, que só sobe com `FINANCE_DEMO=true`).

Regras de uma migração:

1. **Dono.** Ela só cria, altera e cita tabelas do próprio contexto: em `db/platform`, o Acesso; em `db/finance`, o que abre o nome do arquivo. A chave estrangeira pode apontar para a tabela de outro, menos na plataforma, e uma visão pode ler a visão que outro publica. A demonstração só inclui linhas.
2. **Número e nome.** Sequência de 1 em diante em cada módulo: `V<n>__<contexto>_<o_que_muda>.sql`, em inglês. Se duas branches criam o mesmo número, a segunda a entrar renumera.
3. **Imutável depois do merge.** Corrigir ou desfazer é uma migração nova.
4. **Compatível com a versão anterior**, que ainda está no ar durante a troca: renomear ou tornar obrigatório é acrescentar, preencher, passar a usar e só depois remover, em entregas separadas. Apagar coluna ou tabela com dado pede ADR.
5. **Estilo.** InnoDB, `utf8mb4_nopad_bin`, chaves estrangeiras que levam o grupo ou a empresa junto do id, e nomes explícitos (`fk_`, `ix_`, `uq_`, `ck_`).

A API usa uma conta que só lê e grava dados; as migrações usam a dona do esquema.

## Consequências

- O esquema de um módulo se lê numa pasta, e o negócio não mexe na numeração da plataforma. Os contextos do negócio dividem uma sequência só, a de `db/finance`: duas branches de contextos diferentes também podem disputar um número.
- Diante de um banco com tabelas que não reconhece, a API recusa subir.
- Não há volta automática: desfazer é escrever outra migração.

Quem mantém: `MigrationLayoutTest`, `TableOwnershipTest` (`eachModuleCreatesOnlyItsOwnTables` e `onlyTheOwnerChangesItsTables`), `MigrationsTest` e o ensaio `scripts/upgrade.ps1`, que sobe esta revisão sobre o banco da `master` e compara o resultado com uma instalação do zero. Enquanto a `master` não tem migrações, o ensaio parte desta própria revisão e não prova uma atualização entre versões.
