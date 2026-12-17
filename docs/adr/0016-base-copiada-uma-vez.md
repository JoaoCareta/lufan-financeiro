# 0016: A base técnica foi copiada uma vez e segue sozinha

Data: 15/12/2026. Situação: aceita.

## Contexto

O kernel, a segurança, o harness e o CI já existiam, provados, no ERP do mesmo dono. Havia três caminhos: escrever tudo de novo, extrair uma biblioteca comum aos dois sistemas ou copiar.

## Decisão

- A base foi copiada uma vez, de um commit fixo, e adaptada aos nomes e às regras daqui. A [origem da base](../origem-da-base.md) diz o que veio, o que saiu e o que mudou.
- Nada é sincronizado. Uma correção feita lá só entra aqui à mão, com o teste que prova que o problema existe aqui.
- As regras financeiras são escritas do zero, neste repositório.

A biblioteca comum ficou de fora porque prenderia o ritmo dos dois sistemas a um terceiro projeto, antes de haver certeza do que é mesmo comum.

## Consequências

- Cada sistema muda a própria base sem quebrar o outro.
- O mesmo erro pode precisar de duas correções. O custo é aceito enquanto forem dois sistemas.
- O que foi copiado e não tem uso aqui sai: código sem uso não fica à espera de um dia servir.
- Ficam sem uso em produção, por enquanto, só as peças que o [plano da fundação](../plano-fundacao.md) mandou entregar prontas, com teste, para a [fase 1](../plano-fase-1.md) começar pelas regras financeiras: `Money`, com `moneyText` e `Caps`, `BusinessDate` e `DueDate`, no kernel; `CompanyDirectory` e `Authorizer.availableScope`, no `access-api`; e a porta `Parties`, no `parties-api`. A que a fase 1 terminar sem usar sai.

Quem mantém: a revisão, com o roteiro de "Como trazer uma correção" em [origem da base](../origem-da-base.md); e `VocabularyTest.neutralVocabulary`, que reprova o nome que veio junto.
