# Decisões de arquitetura (ADR)

Cada arquivo registra uma decisão que não é óbvia para quem lê o código: o problema, o que se faz, o que isso custa e o teste ou a regra que a mantém de pé.

Uma decisão nova entra no mesmo PR que a aplica. Uma decisão revista ganha um ADR novo, que cita o anterior; o antigo só muda de situação.

| Nº | Decisão |
|---|---|
| [0001](0001-leitura-por-sql-direto.md) | A consulta sai por SQL direto para o tipo da resposta; o comando passa pelo domínio |
| [0002](0002-spi-na-api-do-consumidor.md) | A interface que um contexto pede a outro fica na `api` de quem pede |
| [0003](0003-autorizacao-por-empresa.md) | O acesso vale por empresa: administrador, regra pessoal e perfil, e a rota que não se declara é negada |
| [0004](0004-identificadores-tipados.md) | `CompanyId`, `GroupId` e `Actor` em todas as assinaturas; texto só na borda |
| [0005](0005-visoes-publicadas.md) | Uma visão do banco lê outro contexto só pelas visões que ele publica |
| [0006](0006-piso-de-mutacao.md) | O domínio mata ao menos 90% dos mutantes, em cada módulo |
| [0007](0007-dinheiro-com-duas-casas.md) | Dinheiro tem duas casas em todo o sistema e viaja como texto |
| [0008](0008-login-por-cliente.md) | Cada cliente entra pelo próprio emissor, e a tela pergunta à API onde fica o login |
| [0009](0009-toda-acao-e-atomica.md) | O comando trava o que decide antes de ler e grava tudo ou nada |
| [0010](0010-migracoes-por-modulo.md) | Cada módulo do banco tem as próprias migrações e o próprio histórico, só para a frente |
| [0011](0011-modulos-por-contexto.md) | Um módulo do Gradle e um pacote do npm por contexto; os outros só veem o `-api` |
| [0012](0012-harness-confere-o-comportamento.md) | Toda regra que dá para reconhecer no código reprova por teste, e cada regra prova que reprova |
| [0013](0013-campo-digitado-com-duas-casas.md) | Todo decimal digitado tem no máximo duas casas, na tela e na API |
| [0014](0014-validacao-nativa-e-so-apoio.md) | A validação do navegador é só apoio: a frase da recusa é da tela |
| [0015](0015-sistema-separado-do-erp.md) | O Financeiro é um sistema separado do ERP, com repositório, banco e endereço próprios |
| [0016](0016-base-copiada-uma-vez.md) | A base técnica foi copiada uma vez e segue sozinha |
| [0017](0017-lancamento-so-de-inclusao.md) | Lançamento só aceita inclusão, e o vencido é calculado |
| [0018](0018-negativa-gravada-na-borda-da-rota.md) | A negativa de acesso é gravada na borda da rota: um pedido usa uma conexão por vez |
| [0019](0019-toda-empresa-mantem-um-administrador.md) | Toda empresa mantém um administrador, e só ele mesmo larga o papel |
| [0020](0020-empresa-escolhida-por-aba.md) | A empresa escolhida vale para a aba do navegador |
| [0021](0021-cnpj-com-letras.md) | O documento aceita CNPJ com letras |
| [0022](0022-plano-de-contas-em-dois-niveis.md) | O plano de contas tem dois níveis: o grupo, com a natureza, e a conta |
| [0023](0023-caixa-por-lancamento.md) | O caixa é a soma dos lançamentos |
| [0024](0024-um-titulo-so-com-natureza.md) | Um título só, com natureza |
| [0025](0025-liquidacao-e-caixa-na-mesma-transacao.md) | A liquidação e o caixa mudam na mesma transação |
| [0026](0026-relatorio-calculado-na-leitura-com-regime.md) | Relatório calculado na leitura, com regime |
| [0027](0027-o-saldo-previsto-nao-conta-com-o-vencido-a-receber.md) | O saldo previsto não conta com o vencido a receber |
| [0028](0028-o-login-volta-sempre-para-a-raiz.md) | O login volta sempre para a raiz, e a página só fala com o login declarado |
| [0029](0029-pessoas-mantidas-no-erp.md) | O cliente que divide o login com o ERP mantém as pessoas lá, e o Financeiro só decide o acesso |
| [0030](0030-o-servidor-busca-a-versao-aprovada-no-staging.md) | O servidor busca a versão verificada, e a produção só recebe a que o staging testou |

## Formato

```markdown
# NNNN: a decisão, numa frase no presente, igual à da tabela acima

Data: dd/mm/aaaa. Situação: aceita | substituída pelo NNNN.

## Contexto
O problema e as restrições.

## Decisão
O que se faz, com os nomes do código.

## Consequências
O que fica mais fácil, o que fica mais difícil e qual teste ou regra mantém a decisão.
```
