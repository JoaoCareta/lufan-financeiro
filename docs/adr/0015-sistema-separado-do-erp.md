# 0015: O Financeiro é um sistema separado do ERP, com repositório, banco e endereço próprios

Data: 15/12/2026. Situação: aceita.

## Contexto

O mesmo dono tem um ERP para indústrias. O Financeiro precisa servir a quem já usa esse ERP e também ser vendido sozinho, para empresas que não são indústrias.

## Decisão

- Repositório, banco, endereço, pessoas e publicação próprios. Nenhum dos dois lê o banco do outro.
- No ERP, o Financeiro será uma opção do menu, que abre este endereço. A ligação entra depois das fases de construção do [plano mestre](../plano-mestre.md), e nada aqui depende dela para funcionar.
- O vocabulário é o do financeiro: empresa, parceiro, título, liquidação. Nome vindo da indústria não entra no código, no banco nem nas telas.
- A unidade de trabalho é a empresa (`CompanyId`), porque contas, títulos e resultados são dela.

## Consequências

- Os dois sistemas mudam e são publicados em ritmos diferentes.
- O que for comum, como pessoas e compras, terá de atravessar uma integração, com o custo de mantê-la.
- O login já nasce pronto para ficar em outro endereço ([0008](0008-login-por-cliente.md)).

Quem mantém: `VocabularyTest.neutralVocabulary`.
