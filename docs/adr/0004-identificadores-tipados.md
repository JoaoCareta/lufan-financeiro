# 0004: `CompanyId`, `GroupId` e `Actor` em todas as assinaturas; texto só na borda

Data: 15/12/2026. Situação: aceita.

## Contexto

Empresa e grupo são textos. Se as assinaturas recebessem `String`, trocar um pelo outro compilaria, e o erro só apareceria como dado de uma empresa na tela de outra.

## Decisão

- `CompanyId` e `GroupId` (kernel) são o tipo da empresa e do grupo em `api`, `domain`, `application` e `adapters/persistence`. Quem age é um `Actor`, o emissor e o assunto do token, sempre inteiro.
- `String` aparece em dois lugares: no controller, que converte o trecho do endereço na hora, e no SQL, que recebe `company.value`.
- O mesmo vale para o resto do kernel: dinheiro é `Money`, motivo é `Reason`, e o texto só existe na borda HTTP.

## Consequências

- Passar o grupo no lugar da empresa não compila.
- Na máquina virtual, `CompanyId` é uma `String` comum. Por isso a regra lê o código-fonte, e não a classe compilada.
- O `JdbcTemplate` aceita qualquer objeto: esquecer o `.value` compila e só falha ao rodar. Quem pega isso são os testes de banco.

Quem mantém: `BoundariesTest.companyTravelsAsCompanyId`, e os testes de banco no que ela não alcança.
