# Glossário

Os termos da tela, em português, e o nome no código, em inglês. Um termo novo entra aqui no mesmo PR que o traz.

"Cliente" tem dois sentidos. Quem contrata o sistema é o `tenant`; quem compra da empresa é um parceiro com o papel `customer`. No código, nunca use `client` para nenhum dos dois.

| Termo | Código | Contexto | O que é |
|---|---|---|---|
| Empresa | `company`, `CompanyId` | Acesso | Onde tudo acontece: cadastros, lançamentos e permissões são de uma empresa, e nenhuma vê os da outra. |
| Grupo | `business_group`, `GroupId` | Acesso | As empresas de um mesmo dono e as pessoas que trabalham nelas. |
| Cliente (quem contrata) | `tenant` | Acesso | O grupo com o próprio emissor de login e, se tiver, o próprio endereço. Suspenso, ninguém dele entra. |
| Pessoa, conta | `account`, `Actor` | Acesso | Quem entra no sistema. A conta é do grupo; o que ela pode é de cada empresa. |
| Origem das pessoas | `people_source`, `PeopleSource` | Acesso | Onde as pessoas do cliente são cadastradas, com o login delas: no Financeiro (`own`) ou no ERP com que ele divide o login (`shared`). |
| Perfil | `access_profile` | Acesso | Conjunto de permissões com nome, de uma empresa, que várias pessoas usam. |
| Regra pessoal | `person_rule`, `PersonRule` | Acesso | Permissão dada ou negada a uma pessoa numa empresa. Vale mais que o perfil. |
| Permissão | `Permission` | Acesso | Ação de um módulo (`parties.write`) ou campo protegido (`parties.data.contacts`). |
| Campo protegido | `Permission`, `RecordScope` | Acesso | Dado que só sai do servidor para quem tem a permissão dele. |
| Administrador | `administrator` | Acesso | Pode tudo na empresa, e toda empresa tem ao menos um. |
| Histórico | `access_audit`, `OperationAudit`, `RecordNames` | Acesso | O registro de quem fez ou tentou fazer o quê. Só recebe linhas novas. Guarda o id do que foi tocado, e a tela mostra o nome de hoje (`RecordNames`). |
| Revisão | `revision`, `requireRevision` | Todos | Quantas vezes o cadastro foi gravado. Quem edita manda a que leu; se já é outra, a edição é recusada em vez de desfazer a da outra pessoa. |
| Chave do pedido | `requestId` | Todos | Identifica um envio da tela. O reenvio leva a mesma chave e devolve o primeiro resultado, sem criar outro registro. |
| Fato | `CompanyEvent` | Todos | O que aconteceu numa empresa, avisado aos outros contextos depois que a gravação se confirma. |
| Parceiro | `Party`, `PartyId` | Parceiros | Pessoa ou empresa com quem a empresa negocia ou que trabalha nela. Um cadastro só, qualquer que seja o papel. |
| Papel | `PartyRole` | Parceiros | O que o parceiro é para a empresa: cliente (`customer`), fornecedor (`supplier`) ou colaborador (`employee`). Pode ter mais de um, e tem ao menos um. |
| Documento | `TaxDocument` | Parceiros | CPF ou CNPJ, com ou sem letras. Opcional, e de um parceiro só em cada empresa. |
| Contatos | `Contacts` | Parceiros | E-mail, telefone e endereço. Com o documento, são os campos protegidos do parceiro. |
| Inativo | `active`, `deactivatedBy` | Parceiros, Plano de contas, Tesouraria | O parceiro, o grupo, a conta do plano ou a conta financeira que deixou de ser usada. Continua no cadastro e nos registros que já a citam: nenhum desses cadastros é excluído. A inativação entra no histórico; a reativação, não. |
| Plano de contas | `Chart` | Plano de contas | Os grupos e as contas em que a empresa classifica o que recebe e o que gasta. Cada empresa tem o seu. |
| Grupo de contas | `ChartGroup` | Plano de contas | Reúne contas da mesma natureza e é a linha do DRE em que elas se somam. Nenhum título aponta para ele. |
| Conta do plano | `ChartAccount`, `ChartAccountId` | Plano de contas | Onde o título se classifica, como "Aluguel" ou "Vendas". Não é a conta de quem entra no sistema (`account`). |
| Natureza | `Nature` | Plano de contas | Receita (`revenue`) ou despesa (`expense`). É do grupo, vale para as contas dele e não muda. |
| Conta financeira | `FinancialAccount`, `FinancialAccountId` | Tesouraria | Onde o dinheiro da empresa está: uma conta em banco (`bank`) ou o dinheiro em caixa (`cash`). Não é a conta do plano (`ChartAccount`) nem a de quem entra no sistema (`account`). |
| Saldo inicial | `Opening` | Tesouraria | Quanto havia na conta no começo do dia em que ela entrou no sistema. Negativo quando ela já devia (`overdrawn`). |
| Movimento, lançamento | `Movement`, `MovementId`, `CashEntry` | Tesouraria | Uma entrada (`inflow`) ou uma saída (`outflow`) de uma conta financeira, num dia. Não se altera nem se apaga. |
| Transferência | `Transfer` | Tesouraria | Dinheiro que passa de uma conta financeira para outra da mesma empresa: dois movimentos, que não são receita nem despesa. |
| Estorno | `reverse`, `reverses`, `SettlementReversal` | Tesouraria, Títulos | O movimento contrário que desfaz outro, com a data em que foi feito. O original fica como estava, tem um estorno só, e o estorno não se estorna. O de uma liquidação leva o motivo e devolve o principal ao saldo do título. |
| Extrato | `StatementPeriod`, `StatementEntry` | Tesouraria | Os movimentos de uma conta financeira num período, com o saldo depois de cada um. |
| Título | `Title`, `TitleId` | Títulos | Uma parcela a pagar ou a receber, com vencimento, valor e saldo. A natureza dela (`TitleKind`) não muda. |
| A pagar | `PAYABLE`, `payables` | Títulos | O título que a empresa deve, a um fornecedor, a um colaborador ou a ninguém cadastrado. Entra numa conta de despesa. |
| A receber | `RECEIVABLE`, `receivables` | Títulos | O título que um cliente deve à empresa. Entra numa conta de receita. |
| Lançamento de título | `issue`, `InstallmentPlan.issue` | Títulos | O pedido que cria um título, ou as parcelas dele. Não move dinheiro: o lançamento do caixa é o movimento, da Tesouraria. |
| Parcela | `Installment`, `InstallmentPlan` | Títulos | Um dos títulos de um mesmo lançamento de título, de 1 a 60, um por mês. As parcelas têm em comum o `plan_id`. |
| Competência | `competence` | Títulos | O mês a que a receita ou a despesa pertence, mesmo que o dinheiro entre ou saia em outro. |
| Vencimento | `dueDate` | Títulos | O dia em que o título deve ser liquidado. |
| Vencido | `overdue`, `Title.isOverdue` | Títulos | O título em aberto com vencimento antes do dia corrente da empresa. Não é uma situação gravada. |
| Cancelado | `CANCELLED`, `cancellation` | Títulos | O título que deixou de valer, com o motivo. Continua no cadastro, não se altera e não soma nos totais. |
| Liquidação | `Settlement`, `settle` | Títulos | O pagamento ou o recebimento de um título, inteiro ou em parte. Baixa o saldo dele e movimenta uma conta financeira, na mesma gravação. Está de pé enquanto não é estornada. |
| Principal | `principal` | Títulos | A parte da liquidação que baixa o saldo do título. |
| Juros | `interest` | Títulos | O que se paga a mais pelo tempo de atraso. Passa pelo caixa e não muda o saldo do título. |
| Multa | `fine` | Títulos | O que se paga a mais por ter atrasado, qualquer que seja o tempo. Passa pelo caixa e não muda o saldo do título. |
| Desconto | `discount` | Títulos | O que se deixou de pagar do principal, dos juros e da multa. Diminui o que passa pelo caixa, e o principal baixa inteiro. |
| DRE | `IncomeStatement` | Gestão | O demonstrativo do resultado: as receitas menos as despesas de cada mês, por grupo e conta do plano. |
| Fluxo de caixa | `CashFlow`; no contrato, `CashFlowReport` | Gestão | O saldo da empresa dia a dia: o realizado até hoje e, daí em diante, o previsto pelos títulos em aberto. |
| Saldo previsto | `closing` | Gestão | O saldo no fim do período do fluxo. Desconta o vencido a pagar e não conta com o vencido a receber. |
| Painel | `Dashboard` | Gestão | Os números de um mês numa tela só: o recebido, o pago, o que vence, o vencido, os saldos de hoje, as maiores categorias e clientes, e os doze meses até ele. |
| Regime | `Regime` | Gestão | Como um relatório conta: por competência (`accrual`), pelo mês a que o título pertence, ou por caixa (`cash`), pelo dia em que o dinheiro se moveu. |
| Resultado | `result` | Gestão | O total das receitas menos o das despesas. Por caixa, é a soma das liquidações e dos estornos do período. |
| Meio de pagamento | `PaymentMethod` | Títulos | Como a liquidação foi feita: dinheiro, Pix, cartão, boleto ou transferência. Não é a conta financeira, que diz de onde o dinheiro saiu ou onde entrou. |
