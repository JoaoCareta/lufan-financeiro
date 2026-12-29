# Documentação do Lufan Financeiro

O Lufan Financeiro cuida de contas a pagar e a receber, tesouraria, resultado e fluxo de caixa de pequenas e médias empresas. O back-end é Kotlin com Spring, o front é React com TypeScript, e o banco é MariaDB. Hoje ele tem a fundação (login, empresas, pessoas, perfis de acesso, histórico e o cadastro de parceiros), o núcleo financeiro (plano de contas, tesouraria e contas a pagar e a receber, com parcelas, liquidação e estorno) e a gestão: painel, DRE e fluxo de caixa, que ainda esperam a conferência do dono. O que vem depois está no [plano mestre](plano-mestre.md).

## Por onde começar

1. Suba o sistema na sua máquina, como descrito abaixo, e entre com uma conta de demonstração.
2. Leia o [mapa de comportamento](comportamento/README.md): o que o sistema faz, com o teste que prova cada coisa.
3. Leia as regras, no [AGENTS.md](../AGENTS.md), e as palavras que o projeto usa, no [glossário](glossario.md).
4. Para escrever código, siga [como criar uma feature](como-criar-feature.md).

## Como rodar

Você precisa de Git, Docker com o Compose, JDK 25, Node.js 24, Python 3.10 ou mais novo e PowerShell 7. As bibliotecas e as imagens têm a versão exata no [catálogo](versoes.md), e o `setup.ps1` e o `up.ps1` as baixam.

```powershell
./scripts/setup.ps1   # uma vez: baixa as dependências e liga a verificação que roda antes de cada push
./scripts/up.ps1      # sobe o banco, o login, a API e a página, com dados de demonstração
./scripts/down.ps1    # desliga; com -Volumes, apaga também o banco e os logins locais
```

A página abre em <http://localhost:18090>. As contas de demonstração e a senha delas estão em `infra/realm.json`, o arquivo que monta o servidor de login local (Keycloak), e só valem no ambiente local: `administrador` alcança tudo, `cadastro` e `consulta` têm menos acesso, e `sem-concessao` não tem nenhum.

O login local guarda a configuração do dia em que foi criado. Quando o `infra/realm.json` ou a versão do Keycloak muda, `./scripts/down.ps1 -Volumes` seguido de `./scripts/up.ps1` o refaz, junto com o banco.

## Como verificar

Um **retrato** é um arquivo versionado com o que o sistema faz hoje: as rotas, as permissões e as respostas. Um teste o compara com o sistema no ar, e qualquer diferença reprova.

```powershell
./scripts/verify.ps1 -Stage Fast          # sem Docker: estilo, arquitetura, regras de domínio e front
./scripts/verify.ps1 -Stage Integration   # com banco: migrações, retratos da API e testes de banco
./scripts/verify.ps1 -Stage E2E           # as jornadas no navegador
./scripts/verify.ps1 -Stage Operations    # cadastro de cliente do ERP, carga, parada forçada da API, cópia e restauração do banco
./scripts/verify.ps1                      # tudo o que o CI exige, menos o Sonar
```

O Fast roda sozinho antes de cada push. Quando uma mudança altera um retrato de propósito, `./scripts/verify.ps1 -Stage Portraits -Update` grava o novo, e a diferença é revista no PR.

O [mapa de comportamento](comportamento/README.md) é conferido no fim da verificação completa, com os resultados dela.

## Onde está cada coisa

| Documento | Responde |
|---|---|
| [AGENTS.md](../AGENTS.md) | Quais são as regras, e qual teste cobra cada uma |
| [Como criar uma feature](como-criar-feature.md) | O passo a passo, da tabela à tela |
| [Glossário](glossario.md) | O nome de cada coisa, igual na tela e no código |
| [Mapa de comportamento](comportamento/README.md) | O que o sistema faz hoje, e o que prova |
| [Sabotagens da fundação](qa/fundacao-sabotagens.md) | Que erro cada conferência automática já provou que barra |
| [Sabotagens da fase 1](qa/fase-1-sabotagens.md) | O mesmo, para títulos, liquidação e caixa |
| [Sabotagens da fase 2](qa/fase-2-sabotagens.md) | O mesmo, para o painel, o DRE e o fluxo de caixa |
| [Exemplo da fase 2](qa/fase-2-exemplo.md) | Que números o DRE, o fluxo de caixa e o painel têm de mostrar, com a conta de cada um |
| [Como cadastrar um cliente do ERP](cadastrar-cliente.md) | Como um cliente que já usa o ERP entra no Financeiro com o mesmo login |
| [Como publicar](deploy.md) | O que acontece do merge à produção, a primeira instalação, a volta atrás e o backup |
| [Decisões de arquitetura](adr/README.md) | Por que é assim |
| [Catálogo de versões](versoes.md) | Que bibliotecas usamos, em que versão, e o manual de cada uma |
| [Contrato da API](openapi.json) | Rotas, campos e respostas. Um teste o confere contra a API, e a tela é compilada contra ele |
| [Inventário de testes](qa/testes.txt) | Todo teste que existe. É gerado, e nenhum some sem aparecer no PR |
| [Plano mestre](plano-mestre.md), [plano da fundação](plano-fundacao.md), [plano da fase 1](plano-fase-1.md) e [plano da fase 2](plano-fase-2.md) | O que será construído, e em que ordem |
| [Origem da base](origem-da-base.md) | De onde veio a base técnica |

## Onde está o código

| Pasta | O que tem |
|---|---|
| `platform/` | A base comum (`kernel`, `persistence`, `web`) e o Acesso (`access-api`, `access`) |
| `finance/` | Os contextos do negócio, e o `app`, que junta tudo e guarda os testes do sistema inteiro |
| `frontend/packages/` | Um pacote por contexto, o `shared`, com as peças comuns, e o `app`, com o menu e o cabeçalho |
| `frontend/tests/`, `frontend/e2e/`, `frontend/operations/` | Os testes das telas, as jornadas no navegador e o teste de operação |
| `infra/` | O servidor da página, o login local e o banco da verificação. Em `production/`, `staging/` e `backup/`, o que se instala no servidor |
| `scripts/` | Os comandos acima e os conferidores |
