# Mapa de comportamento

O que o sistema faz hoje, contexto por contexto: cada tela, rota, permissão, regra e fato publicado, com o teste que o prova. Serve para saber o que existe antes de mudar, e para ninguém perder um comportamento sem perceber.

Um conferidor compara o mapa com o retrato do sistema (o arquivo versionado com as rotas, as permissões e os fatos que existem), com o menu e com os resultados dos testes. Ele reprova o item que existe e não está aqui, o que aparece em dois arquivos, a linha sem prova e a prova que não passou na última execução.

Ele roda no fim de `./scripts/verify.ps1` e do CI, porque lê os resultados que uma verificação completa deixa em `reports/` e em `build/`. Depois dela, `python scripts/behavior_map.py` confere de novo em segundos. Depois só do Fast, que o push também roda, ele acusa provas que não rodaram: faltam os testes de banco, as jornadas e o teste de operação.

## Arquivos

- [Plataforma](plataforma.md): o que vale para todo contexto, como erros, limites, dinheiro, datas, migrações e a peça comum dos formulários.
- [Acesso](acesso.md): login, empresa escolhida, permissões, pessoas, perfis e histórico.
- [Parceiros](parceiros.md): clientes, fornecedores e colaboradores.
- [Plano de contas](plano-de-contas.md): os grupos e as contas que classificam receitas e despesas.
- [Tesouraria](tesouraria.md): as contas financeiras, as transferências, os estornos e o extrato.
- [Títulos](titulos.md): as contas a pagar e a receber, as parcelas, a liquidação e o estorno dela, e o cancelamento.
- [Gestão](gestao.md): os relatórios. Por enquanto, o painel do mês, o DRE por competência ou por caixa, e o fluxo de caixa realizado e previsto.

## Formato

Logo abaixo do título, cada arquivo diz o contexto que descreve, pelo nome do pacote: ``Contexto: `parties`.`` Ele tem estas seções, e a tabela de cada uma tem estas colunas:

- `## Telas e ações`: Tela, Ação, Rota, Permissão, Prova.
- `## Rotas`: Rota, Autorização, O que faz, Prova.
- `## Regras de negócio`: Regra, Recusa, Prova.
- `## Fatos publicados`: Fato, Quando, Quem consome, Prova.
- `## Dados` e `## Integrações e configuração`: texto livre, quando houver.

O conferidor lê o que está entre crases:

- rota: `GET /api/companies/{company}/administration`;
- prova do back-end: `Classe#metodo()`;
- prova do front: `arquivo.test.tsx › título do teste`, ou `arquivo.spec.ts › título` para uma jornada no navegador.

A coluna Tela começa pelo nome do item do menu. Uma barra vertical dentro da célula é escrita `\|`.

O catálogo de permissões, com a tela de cada uma, fica em [acesso](acesso.md), porque é o Acesso que as concede. Os outros arquivos citam a permissão só na coluna Permissão ou Autorização.

## Quando a mudança traz algo novo

1. Grave o retrato novo com `./scripts/verify.ps1 -Stage Portraits -Update`. `python scripts/behavior_map.py --write` acrescenta a linha de cada rota e fato novo, com `**a descrever**` e `**sem prova**`.
2. Descreva e cite o teste. A tela, a regra e a permissão novas são escritas à mão.
3. Um contexto novo ganha o arquivo dele aqui, com a linha `Contexto:`. O conferidor acha o arquivo por ela e reprova o contexto sem arquivo.
