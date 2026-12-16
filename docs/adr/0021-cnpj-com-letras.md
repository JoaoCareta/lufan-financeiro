# 0021: o documento aceita CNPJ com letras

Data: 16/12/2026. Situação: aceita.

## Contexto

O CNPJ passa a ter letras nas doze primeiras posições; as duas últimas, do dígito verificador, seguem numéricas. Um cadastro que só aceita algarismos recusaria uma empresa que existe. O CPF não muda.

## Decisão

- `TaxDocument` (`finance/parties`, `domain`) recebe CPF ou CNPJ, com ou sem pontuação, e guarda só os caracteres do documento, em maiúsculas: `12.abc.345/01de-35` vira `12ABC34501DE35`. A coluna `party.document` só aceita essa escrita, porque a chave única compara byte a byte.
- O que se cola de um PDF ou de uma planilha também serve: algarismo e letra de largura inteira viram os comuns, e qualquer traço vale como o hífen. Letra acentuada não é de documento nenhum, e é recusada.
- O dígito verificador é o mesmo módulo 11 para todos:
  - cada caractere vale o seu código ASCII menos 48: o `0` vale 0, o `9` vale 9, o `A` vale 17 e o `Z` vale 42;
  - os pesos vão de 2 a 9, da direita para a esquerda, e recomeçam no 2. No CPF eles seguem até o 11, sem recomeçar;
  - resto 0 ou 1 dá dígito 0; os outros dão 11 menos o resto;
  - o segundo dígito repete a conta com o primeiro já no fim.
- O documento com todos os caracteres iguais (`000.000.000-00`) é recusado, embora feche a conta.
- A conferência é só da escrita. Ninguém consulta a Receita Federal para saber se o documento existe.

Para os CNPJs só com algarismos a conta dá o mesmo dígito de antes: não há dois caminhos no código.

## Fontes

O exemplo oficial, `12.ABC.345/01DE-35`, é um dos testes.

- [Perguntas e respostas sobre o CNPJ alfanumérico, Receita Federal](https://www.gov.br/receitafederal/pt-br/centrais-de-conteudo/publicacoes/perguntas-e-respostas/cnpj/cnpj-alfanumerico.pdf)
- [Cálculo do dígito verificador do CNPJ alfanumérico, Serpro](https://serpro.gov.br/menu/noticias/videos/calculodvcnpjalfanaumerico.pdf)

## Consequências

- Nenhum outro código pode supor que documento é número: ele é texto na API, no banco e na tela.
- A busca por documento compara a mesma escrita gravada: quem procura `12.abc.345` acha `12ABC345...`. As doze primeiras posições podem ser todas letras, e por isso uma busca só de letras também olha o documento.

Quem mantém: `TaxDocumentTest`, `PartyFilterTest.aSearchLooksAtTheNameAndAtTheDocument` e `PartiesSchemaTest`.
