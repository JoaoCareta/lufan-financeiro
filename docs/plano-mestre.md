# Lufan Financeiro: plano mestre

> Construir o sistema do zero (fundação, fases 1 e 2), publicar e só depois conectar ao ERP. Em 16/12/2026 o dono parou na fundação, e em 28/12/2026 pediu a continuação. As tarefas da fundação estão em [plano-fundacao.md](plano-fundacao.md). Hospedagem e publicação têm plano próprio, fora deste repositório.

**O que será entregue:** um Financeiro em Kotlin, TypeScript e MariaDB, em repositório próprio, aberto por um item do menu do ERP e vendável sozinho. Nasce com os mesmos portões de qualidade do ERP.

**Fontes:** ERP em `origin/master`, commit `7d33acc5` (15/12/2026); o financeiro anterior serviu só de fonte de requisitos.

---

## 1. Decisões

### Do dono do produto

| # | Decisão |
|---|---|
| 1 | Sistema separado do ERP: repositório, banco e endereço próprios. No ERP, é uma opção do menu |
| 3 | Harness rígido, modular e 10/10 desde o início, como o ERP |
| 4 | O legado nunca foi para produção. Não há dados de cliente para migrar |
| 6 | Primeiro o sistema é construído no próprio Git; a conexão com o ERP vem depois |

### Adotadas neste plano, para você rever

| # | Decisão | Motivo |
|---|---|---|
| A | As regras financeiras são escritas do zero. A base técnica do ERP (kernel, segurança, harness, CI) é **copiada uma vez**, do commit `7d33acc5`, e adaptada | É o que garante o mesmo harness. Extrair uma plataforma comum exigiria refatorar o ERP primeiro. Custo: uma correção nessa base passa a ser feita nos dois repositórios |
| B | Tudo troca de nome já na cópia: pacote `finance`, npm `@finance/*`, variáveis `FINANCE_*` | Depois de haver telas e migrações, renomear fica caro |
| C | A unidade de trabalho é a **empresa** (`CompanyId`), no lugar da fábrica | É a unidade de contas, títulos e DRE |
| D | **Setores, equipes e papéis antigos do ERP não vêm.** Ficam administrador, perfil e regra por pessoa | Servem ao chão de fábrica. No Financeiro seriam código morto |
| E | Cadastros são por empresa, e não por grupo | É como o legado funciona. Compartilhar no grupo entra por ADR, se alguém pedir |
| F | A fundação inclui **Parceiros** como primeiro módulo completo | Com zero módulos, várias regras do harness passariam sem ter o que conferir |

---

## 2. Arquitetura

Monólito modular, como o ERP: um módulo Gradle por contexto e um pacote npm por contexto. Outro contexto só é acessado pelo módulo `-api` dele.

| Módulo | Responsabilidade | Depende de (`-api`) | Fase |
|---|---|---|---|
| `platform/{kernel,persistence,web}` | Tipos, JDBC, migrações, segurança | nenhum | Fundação |
| `platform/{access-api,access}` | Clientes, login, pessoas, perfis, auditoria | nenhum | Fundação |
| `finance/app` | Montagem, migrações `db/finance`, testes de integração | todos | Fundação |
| `finance/parties` | **Parceiros**: cliente, fornecedor, colaborador | nenhum | Fundação |
| `finance/chart` | **Plano de contas** gerencial | nenhum | 1 |
| `finance/treasury` | **Tesouraria**: contas, movimentos, transferências, saldo | nenhum | 1 |
| `finance/titles` | **Títulos**: a pagar, a receber, parcelamento, liquidação, estorno | `parties`, `chart`, `treasury` | 1 |
| `finance/reports` | **Gestão**: painel, DRE, fluxo de caixa. Só leitura | `titles`, `treasury`, `chart`, `parties` | 2 |
| `finance/integration` | Leitura de compras, vendas e terceiros do ERP | `titles`, `parties` | 5 |

**Liquidação e caixa na mesma transação.** Liquidar um título chama a Tesouraria pela `treasury-api` e grava os dois juntos. Não é evento: uma queda entre um e outro deixaria o título pago sem saída no caixa. Os eventos só avisam telas abertas, como no ERP.

**Banco:** MariaDB 11.8, com `db/platform` e `db/finance` em históricos separados desde a V1. Duas contas: uma só de dados para a API e outra para migrações.

**Regras próprias do domínio financeiro:**

- Liquidação e movimento só aceitam inclusão; a correção é um estorno. Um gatilho no banco garante.
- "Vencido" é calculado, nunca gravado.
- Saldo é o saldo inicial, com data, mais a soma dos movimentos.
- Todo relatório informa o regime: competência ou caixa.

---

## 3. Tudo o que muda

### 3.1 O que vem do ERP

| Parte do ERP | Trazer | Adaptar | Deixar fora |
|---|---|---|---|
| `build-logic`, Gradle, `detekt*.yml`, `ruff.toml`, `.editorconfig`, `.githooks` | tudo | nomes; alvos do Pitest; `applicationName` | |
| `platform/kernel` | erros, paginação, `Keyed`, entradas, `Money` | seção 3.3 | `Route.kt`, limites e tetos da fábrica |
| `platform/persistence` | tudo | pacote | |
| `platform/web` | segurança, erros, rotas, prontidão | audiência `financeiro-api` | `materialItem`, `materialQuantity` e, no `ValueJson`, o leitor de etapas e o de `Quantity` |
| `platform/access*` | clientes, login, pessoas, perfis, auditoria | seção 3.4 | setores, equipes, papéis antigos, prévia do operador |
| `erp/app` | `Application`, testes do harness, retratos | listas de módulos e tabelas | testes industriais, planilha, PDF da OS, corte de migrações |
| `erp/<contextos>` | nada | | os nove contextos |
| `frontend/packages/shared` | http, comandos, leituras, formatos, componentes | sessão por empresa; rotas | `partBalance`, `priceInUse`, `parameters`, `format/order` |
| `frontend/packages/access` e `app` | pessoas, perfis, histórico, shell | menu, marca, login | `Sectors`, `NewSector`, `SectorParameters`, `Team*`, `OperatorPreview` |
| `infra` | compose, nginx, modelo do realm, unidades do systemd | nomes, portas, tema de login neutro | tema "Estação de turno", realm `industrial` |
| `scripts` | harness, clientes, segredos, publicação | endereço e nomes em configuração | `cutover*`, `compare_install.py`, `check_workbook.ps1`, `check_order_pdf.py` |
| `.github` | os três workflows e o modelo de PR | nomes, projeto Sonar, artefatos | |
| `docs` | receita de feature, versões, estrutura de ADR, comportamento e QA | vocabulário | planos e QA da fábrica |

### 3.2 Nomes

| ERP | Financeiro |
|---|---|
| pacote e pastas `erp` | `finance` |
| `:erp:app` / `@erp/*` | `:finance:app` / `@finance/*` |
| `ERP_*`, propriedade `erp.root` | `FINANCE_*`, `finance.root` |
| `erp-industrial` (binário, pastas do servidor) | `lufan-financeiro` |
| `erp-web`, `erp-api`, `erp-directory`, `erpAccountId` | `financeiro-web`, `financeiro-api`, `financeiro-directory`, `financeiroAccountId` |
| banco `erp`, conta `erp_app` | `finance`, `finance_app` |
| realm local `industrial` | `demonstracao` |
| `Plant`, `plant_id`, `/api/units/{plant}` | `Company`, `company_id`, `/api/companies/{company}` |
| `UnitModule`, `UnitRoutes`, `UnitProjectionGuard` | `CompanyModule`, `CompanyRoutes`, `CompanyProjectionGuard` |
| portas locais 55432/18080 e 55433/18081 | 55442/18090 e 55443/18091, para os dois rodarem na mesma máquina |

### 3.3 Kernel

- **Sai:** `Route.kt`, `CatalogChanged`, `Caps.KITS`, `Caps.UNITS`, `Limits.STEP_NAME`, `STEP_PARAMETERS`, `SALE_CHANNEL`, `SHEET_QUANTITY_SCALE`, `LEDGER_SCALE`, `UNIT_COST_SCALE`, `UnitCost`, `fitsMaterialLedger`, `requireSheetQuantity` e `Quantity`, com as operações de `Money` que dependem dela; `Shown.Reach`, que descreve setores.
- **Entra:** `Money.minus`; `Money.split(n)`, com a diferença na última parcela; `DueDate`, que aceita data futura; vencimento mensal que respeita o fim do mês.
- `BusinessDate.of` continua recusando futuro. Serve para liquidação e movimento.

### 3.4 Acesso

- De 22 tabelas para 10: `business_group`, `company` (com o fuso), `account`, `tenant`, `access_profile`, `access_profile_right`, `user_policy`, `person_rule`, `access_audit`, `removed_record`.
- `Authority` fica com administrador, perfil e regra pessoal. Somem a conta "legada", o alcance por setor e as ações duplicadas (`production.read` e `board.open`).
- O Financeiro nasce com as próprias pessoas. A **origem por cliente** (`tenant.people_source`) entra só na conexão com o ERP:
  - `shared`: cliente que tem o ERP. A pessoa é criada e desligada **no ERP**. O Financeiro localiza pelo login e só concede acesso.
  - `own`: cliente avulso. O Financeiro cadastra, redefine senha e desliga.
- Desligar no ERP impede renovar a sessão. O acesso ao Financeiro cai quando o token em uso vence: 5 minutos no padrão do Keycloak, valor que precisa ser conferido no realm de produção.

### 3.5 Login

O front do ERP supõe o Keycloak no próprio endereço (`origin + "/auth"`). O Financeiro não pode supor isso, porque na conexão com o ERP o login estará em outro endereço. Então:

- `/api/tenant` passa a devolver também o `authUrl`, tirado do emissor do cliente, e o front usa esse valor;
- o cliente `financeiro-web` autoriza a origem do Financeiro, com retorno só para ela;
- a política de segurança da página (CSP) libera conexão com esse endereço.

### 3.6 Harness: o que vem, o que se ajusta e o que é novo

**Vêm todas as regras do ERP:** camadas, fronteiras D1–D6, dono de tabela, autorização declarada, atomicidade, corrida por comando, fato depois da gravação, leituras limitadas, lint que ninguém cala, retratos, mapa de comportamento, inventário de testes, cobertura e mutação.

**Listas fixas a ajustar.** São as que deixam um módulo sem conferência se forem esquecidas:

| Arquivo | Lista |
|---|---|
| `BoundariesTest.kt` | contextos conhecidos |
| `ModuleGraphTest.kt` | raiz dos pacotes e `APP` |
| `TableOwnershipTest.kt` | donos, visões publicadas, crescimento, pastas `db/` |
| `HarnessSelfTest.kt` e as classes `*Fixture` | exemplos errados, hoje em `erp.stock` e `erp.costs` |
| `coverage.py`, `behavior_map.py` | contextos |
| `acceptance.py` | cenários de aceite |
| `verify.yml`, `sonar-project.properties` | caminhos e projeto |

**Regras novas, cada uma com o caso errado que prova que ela reprova:**

| Regra | Impede |
|---|---|
| `neutralVocabulary` | vocabulário de fábrica ou nome do ERP no código |
| `readsNeverWrite` | consulta que grava. O legado muda o status para "Atrasado" durante um GET |
| `ledgersAreAppendOnly` | tabela de lançamento sem gatilho que recuse alterar e apagar |
| `overdueIsDerived` | "vencido" gravado em coluna ou enum |
| `reportsNameTheirRegime` (fase 2) | relatório sem dizer se é competência ou caixa |

### 3.7 O que o legado faz e para onde vai

| Legado | Sistema novo | Fase |
|---|---|---|
| Login, perfil, troca de senha | Keycloak | Fundação |
| Usuários | Pessoas e perfis, conferidos na API | Fundação |
| Clientes e fornecedores (duas telas, sem editar cliente) | Parceiros, um cadastro com papéis e CPF/CNPJ validado | Fundação |
| Categorias e subcategorias | Plano de contas com natureza | 1 |
| Contas bancárias | Contas financeiras, saldo inicial com data, transferência, extrato completo | 1 |
| Lançamentos (pagar) e faturas (receber) | Títulos: um modelo só, duas telas | 1 |
| "Pagar" e "baixar" | Liquidação com data, valor, juros, multa, desconto, conta e meio; histórico e estorno | 1 |
| Parcelas soltas que repetem o valor | Parcelamento com identidade, que divide o total | 1 |
| Dashboard, financeiro, relatórios | Painel de gestão | 2 |
| DRE, fluxo de caixa | DRE por competência e por caixa; fluxo previsto e realizado | 2 |
| Painel master: empresas | `onboard_tenant.py` e `offboard_tenant.py` | 3 |
| Painel master: mensalidades | **Fora por enquanto.** Só faz falta com vários clientes avulsos | 6 |
| Vertical de laboratório (`__sys_old`) | **Fora.** Só com cliente que peça | nenhuma |

### 3.8 Riscos e o que os impede

| Risco | Proteção |
|---|---|
| Relatório mistura dados de empresas | `TenantIsolationTest` e `CompanyId` obrigatório |
| Excluir ou pagar por link, sem CSRF | Comando só por POST, PUT ou DELETE, com token no cabeçalho e sem cookie de sessão |
| Papel nunca conferido | `everyRouteDeclaresItsAuthorization` |
| Id de outra empresa aceito na gravação | chave estrangeira `(company_id, id)` e teste de isolamento |
| Dinheiro em ponto flutuante | `Money` e as regras de dinheiro do harness |
| Pagamento sem data, baixa que apaga a anterior | liquidação como lançamento só de inclusão |
| 31/01 mais um mês vira 03/03 | `DueDate.monthly`, com teste |
| Arquivos e scripts expostos na web | pasta pública só com o front; `.env`, SQL e scripts fora dela |

---

## 4. Padrão 10/10: os portões

Um PR só entra com tudo verde. São os limites do ERP:

| Portão | Limite |
|---|---|
| Cobertura | 90% de linhas e de desvios **por módulo**, no total e no que mudou |
| Mutação do domínio (noturna) | 90%, back e front |
| Arquitetura, fronteiras, dono de tabela | zero violação |
| Corrida | todo comando com teste de concorrência |
| Estilo | ktlint, detekt em duas passadas, ESLint com Sonar, Prettier, ruff: zero aviso, sem supressão |
| SonarCloud | zero issue nova |
| Retratos, contrato e mapa | sem diferença não revisada |
| Integração, E2E, carga e restauração | verdes |
| Atualização do banco | instalação do zero igual à atualizada |

**Lacunas do ERP que o Financeiro não herda:**

| No ERP hoje | No Financeiro |
|---|---|
| Vulnerabilidade Maven só barra em CRITICAL; no npm, em HIGH | HIGH barra nos dois |
| `verify.ps1` completo difere do CI | o estágio `All` roda o mesmo que o CI, menos o Sonar |
| `.worktrees/` fora do `.gitignore` | dentro desde o primeiro commit |

---

## 5. O que muda no ERP

Só na fase 4. É um PR pequeno. O item só aparece quando o endereço estiver preenchido.

| # | Mudança | Onde |
|---|---|---|
| E1 | `finance_url`, opcional, na tabela `tenant` | `V10__access_add_finance_url.sql` em `db/platform` (a última é a V9); `onboard_tenant.py` |
| E2 | Permissão "Abrir o Financeiro" | `Permission.kt`, `PermissionCatalog.kt` |
| E3 | `/api/me/context` devolve o endereço a quem tem a permissão | `WorkContextQuery.kt`, `openapi.json` |
| E4 | Item que abre outro endereço, em nova aba | `menu.ts`, `PlantWorkspace.tsx` |
| E5 | ADR da ligação e escopo do plano mestre | `docs/` |

**No Keycloak, sem código:** `financeiro-web` e `financeiro-directory` no realm do cliente. O segundo só com permissão de consultar pessoas.

---

## 6. Hospedagem

O plano de publicação é próprio. O que ele entregou está aqui: [como publicar](deploy.md) e o [ADR 0030](adr/0030-o-servidor-busca-a-versao-aprovada-no-staging.md).

---

## 7. Fases

**Agora:** a fundação e a fase 1 estão prontas. A fase 2 foi implementada em 29/12/2026, por ordem do dono, e ainda não terminou: falta ele conferir o [exemplo](qa/fase-2-exemplo.md) linha por linha.

| Etapa | Fase | Entrega | Pronta quando |
|---|---|---|---|
| **Construir** | **Fundação** | Repositório Git, base, harness, login, acessos e Parceiros | portões da seção 4 verdes, sabotagens reprovadas e sistema rodando na sua máquina |
| | **1. Núcleo** | Plano de contas, Tesouraria e Títulos | lançar, parcelar, liquidar em parte, estornar e conferir o saldo, com teste de corrida |
| | **2. Gestão** | Painel, DRE e fluxo de caixa | os números batem com um exemplo conferido por você |
| **Publicar** | **3. Publicação** | Sistema novo no ar | aceite do dono no endereço público |
| **Conectar** | **4. Menu e login** | Opção no menu do ERP e login compartilhado | clicar no ERP e entrar sem digitar senha |
| | **5. Dados do ERP** | Títulos gerados a partir de compras e vendas | ler duas vezes não duplica título |
| **Vender** | **6. Venda avulsa** | Segundo cliente; mensalidades, se fizer falta | cliente novo entra só com script e painel |

Cada fase de construção tem o próprio plano de tarefas. O da fundação é o [plano-fundacao.md](plano-fundacao.md), com a situação de cada tarefa. O da [fase 1](plano-fase-1.md) está concluído. O da [fase 2](plano-fase-2.md) foi implementado e tem um [exemplo](qa/fase-2-exemplo.md): o dono aceitou as regras de leitura dele em 29/12/2026, e a conferência linha por linha está pendente.

---

## 8. Decisões que faltam

**Antes da publicação (fase 3):** hospedagem e segundo fator, no plano próprio.

**Antes da fase 1.** A coluna do meio é o que entra se você não mudar:

| Regra | Proposta | Legado |
|---|---|---|
| DRE | os dois regimes, competência como padrão | mistura os dois |
| Liquidação | data, principal, juros, multa, desconto, conta, meio | despesa sem data |
| Pagamento parcial | permitido, com histórico | sobrescreve |
| Pagar acima do saldo | recusado; o excedente entra como juros ou multa | aceito |
| Parcelamento | o valor digitado é o total, dividido; centavos na última | repete o valor |
| Cancelar | só sem liquidação; com liquidação, estornar antes | cancelado entra nos totais |
| Vencido | a partir do dia seguinte ao vencimento | no próprio dia |
| Despesa recorrente | fora da primeira versão | não existe |

**Depois da fase 2:** como registrar a perda de um título que não será pago. Hoje só dá para cancelá-lo, e isso tira a receita do mês antigo, em vez de lançar a perda no mês em que ela é reconhecida.

**Antes da fase 5:** a venda vira título ao ser confirmada ou expedida? De onde vêm vencimento e condição de pagamento?
