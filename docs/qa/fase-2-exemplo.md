# Fase 2: o exemplo conferido à mão

Um trimestre pequeno, com todos os números que o DRE, o fluxo de caixa e o painel têm de mostrar, e a conta de cada um. Foi escrito antes de existir código da fase 2, a partir das definições do [plano da fase 2](../plano-fase-2.md). Se o sistema mostrar outro número, um dos dois está errado, e é preciso descobrir qual.

A empresa, as pessoas e os valores são inventados.

- **Período:** outubro, novembro e dezembro de 2026.
- **Hoje:** 15/12/2026. O que vem depois ainda não aconteceu e só aparece como previsão.
- **Sinais:** nas contas, o que sai tem `-`. No DRE, a despesa aparece positiva e é subtraída no resultado; o negativo ali quer dizer estorno.

## 1. O que aconteceu

### Contas financeiras

| Conta | Saldo inicial | Data do saldo inicial |
|---|---|---|
| Banco Exemplo | 10.000,00 | 30/09/2026 |
| Caixa | 500,00 | 30/09/2026 |
| Banco Novo | 2.000,00 | 16/11/2026 |

O Banco Novo foi aberto no meio do período, já com dinheiro.

### Plano de contas

| Natureza | Grupo | Conta |
|---|---|---|
| Receita | Outras receitas | 1.10 Locação de equipamentos |
| Receita | Receita operacional | 1.01 Vendas |
| Receita | Receita operacional | 1.02 Serviços |
| Despesa | Despesas fixas | 2.01 Aluguel |
| Despesa | Despesas fixas | 2.02 Internet |
| Despesa | Despesas variáveis | 3.01 Fornecedores |
| Despesa | Despesas variáveis | 3.02 Fretes |

A conta 2.02 Internet foi inativada em 30/11/2026. Ela continua nos relatórios, com o que já foi lançado nela.

### Títulos

"Competência" é o mês a que a receita ou a despesa pertence. "Saldo hoje" é o que falta receber ou pagar em 15/12/2026.

| Título | Natureza | Parceiro | Conta | Competência | Vencimento | Valor | Saldo hoje | Situação hoje |
|---|---|---|---|---|---|---|---|---|
| A | A receber | Cliente Aurora | 1.01 | 09/2026 | 15/10/2026 | 400,00 | 0,00 | Liquidado |
| B1 | A receber | Cliente Aurora | 1.01 | 10/2026 | 20/10/2026 | 333,33 | 0,00 | Liquidado |
| B2 | A receber | Cliente Aurora | 1.01 | 10/2026 | 20/11/2026 | 333,33 | 0,00 | Liquidado |
| B3 | A receber | Cliente Aurora | 1.01 | 10/2026 | 20/12/2026 | 333,34 | 333,34 | Em aberto |
| C | A receber | Cliente Bromélia | 1.02 | 11/2026 | 10/11/2026 | 900,00 | 900,00 | Em aberto, vencido |
| D | A receber | Cliente Cedro | 1.01 | 11/2026 | 15/12/2026 | 1.800,00 | 500,00 | Em aberto, vence hoje |
| E | A receber | Cliente Cedro | 1.10 | 12/2026 | 08/01/2027 | 600,00 | 600,00 | Em aberto |
| F | A pagar | Imobiliária Fictícia | 2.01 | 10/2026 | 05/11/2026 | 1.200,00 | 0,00 | Liquidado |
| G | A pagar | Imobiliária Fictícia | 2.01 | 11/2026 | 05/12/2026 | 1.200,00 | 0,00 | Liquidado |
| H | A pagar | Imobiliária Fictícia | 2.01 | 12/2026 | 05/01/2027 | 1.200,00 | 1.200,00 | Em aberto |
| I | A pagar | nenhum | 2.02 | 11/2026 | 25/11/2026 | 150,00 | 0,00 | Liquidado |
| J1 | A pagar | Fornecedor Dália | 3.01 | 10/2026 | 30/10/2026 | 450,00 | 0,00 | Liquidado |
| J2 | A pagar | Fornecedor Dália | 3.01 | 10/2026 | 30/11/2026 | 450,00 | 450,00 | Em aberto, vencido |
| K | A pagar | Fornecedor Dália | 3.01 | 11/2026 | 18/11/2026 | 700,00 | não conta | Cancelado em 01/12/2026 |
| L | A pagar | Transportadora Embaúba | 3.02 | 11/2026 | 10/12/2026 | 95,50 | 95,50 | Em aberto, vencido |
| M | A pagar | Transportadora Embaúba | 3.02 | 12/2026 | 22/12/2026 | 180,00 | 180,00 | Em aberto |

- **B** é uma venda de 1.000,00 em 3 parcelas. O centavo que sobra fica na última: 333,33 + 333,33 + 333,34 = 1.000,00.
- **J** é uma compra de 900,00 em 2 parcelas: 450,00 + 450,00 = 900,00.
- **A, B2, B3, D, E, F, G, H, J2 e L** têm a competência num mês e o vencimento em outro.
- **K** foi lançado em dobro e pago por engano. O pagamento foi estornado, e o título, cancelado.

### Liquidações e estornos

"Caixa" é o que passou pela conta: principal + juros + multa − desconto.

| Nº | Data | Título | O que foi | Principal | Juros | Multa | Desconto | Caixa | Conta financeira |
|---|---|---|---|---|---|---|---|---|---|
| 1 | 15/10/2026 | A | recebimento | 400,00 | 0,00 | 0,00 | 0,00 | 400,00 | Banco Exemplo |
| 2 | 20/10/2026 | B1 | recebimento | 333,33 | 0,00 | 0,00 | 0,00 | 333,33 | Banco Exemplo |
| 3 | 30/10/2026 | J1 | pagamento | 450,00 | 0,00 | 0,00 | 30,00 | -420,00 | Banco Exemplo |
| 4 | 05/11/2026 | F | pagamento | 1.200,00 | 0,00 | 0,00 | 0,00 | -1.200,00 | Banco Exemplo |
| 5 | 10/11/2026 | C | recebimento | 900,00 | 0,00 | 0,00 | 50,00 | 850,00 | Banco Exemplo |
| 6 | 18/11/2026 | K | pagamento | 700,00 | 0,00 | 0,00 | 0,00 | -700,00 | Banco Exemplo |
| 7 | 20/11/2026 | B2 | recebimento de uma parte | 200,00 | 0,00 | 0,00 | 0,00 | 200,00 | Caixa |
| 8 | 25/11/2026 | I | pagamento | 150,00 | 0,00 | 0,00 | 0,00 | -150,00 | Caixa |
| 9 | 01/12/2026 | K | estorno da 6 | 700,00 | 0,00 | 0,00 | 0,00 | 700,00 | Banco Exemplo |
| 10 | 03/12/2026 | C | estorno da 5 | 900,00 | 0,00 | 0,00 | 50,00 | -850,00 | Banco Exemplo |
| 11 | 05/12/2026 | B2 | recebimento do resto | 133,33 | 4,00 | 2,67 | 0,00 | 140,00 | Caixa |
| 12 | 07/12/2026 | G | pagamento em atraso | 1.200,00 | 12,00 | 24,00 | 0,00 | -1.236,00 | Banco Exemplo |
| 13 | 15/12/2026 | D | recebimento de uma parte | 1.300,00 | 0,00 | 0,00 | 0,00 | 1.300,00 | Banco Novo |

As contas do caixa que não são só o principal:

- Nº 3: 450,00 - 30,00 = 420,00, que saem.
- Nº 5: 900,00 - 50,00 = 850,00, que entram. O nº 10 devolve os mesmos 850,00.
- Nº 11: 133,33 + 4,00 + 2,67 = 140,00, que entram.
- Nº 12: 1.200,00 + 12,00 + 24,00 = 1.236,00, que saem.

### Transferências entre as contas da empresa

| Data | De | Para | Valor | O que foi |
|---|---|---|---|---|
| 12/11/2026 | Banco Exemplo | Caixa | 1.000,00 | transferência |
| 02/12/2026 | Caixa | Banco Exemplo | 1.000,00 | estorno da transferência |

O dinheiro só muda de lugar. Nenhum relatório abaixo tem linha para 12/11 nem para 02/12.

## 2. Como estas contas leem o plano

Em alguns pontos o plano aceita mais de uma leitura. O exemplo usa estas, aceitas pelo dono em 29/12/2026:

1. **Título cancelado:** o K não aparece no DRE por competência nem no previsto. O pagamento e o estorno dele aparecem no DRE de caixa, no fluxo e no painel, cada um no seu mês, porque o dinheiro saiu e voltou.
2. **Estorno no fluxo:** é um movimento no sentido contrário. O estorno de um recebimento é uma saída. No DRE e no painel, ele diminui o recebido.
3. **Vencido no fluxo:** o a pagar é descontado do saldo, numa linha própria logo depois de hoje; se o período é todo futuro, já saiu do saldo inicial. O a receber não entra em saldo nenhum, porque não tem data para chegar: aparece à parte, com o saldo que haveria se ele fosse pago. Foi a decisão do dono em 29/12/2026. No período só passado não há vencido.
4. **Vencido neste mês, no painel:** aparece em "a pagar no período" e também em "vencido". São duas perguntas diferentes, e não se somam.
5. **Hoje, no fluxo:** o exemplo separa em duas linhas o que já aconteceu e o que ainda se espera para o dia. Se a tela mostrar uma linha só, ela tem a soma das duas.
6. **Conta sem valor nenhum no período** não tem linha no DRE.
7. **Grupos, no painel:** são os do DRE por caixa, só com o principal. O grupo ou o cliente que fica negativo por causa de um estorno aparece negativo.

## 3. DRE por competência

Cada título conta pelo valor inteiro, no mês de competência, tenha sido pago ou não. O K, cancelado, não conta. O A é de setembro e fica fora. Juros, multas e descontos contam na data da liquidação ou do estorno.

| Linha | 10/2026 | 11/2026 | 12/2026 | Total |
|---|---|---|---|---|
| 1.10 Locação de equipamentos | 0,00 | 0,00 | 600,00 | 600,00 |
| **Outras receitas** | 0,00 | 0,00 | 600,00 | 600,00 |
| 1.01 Vendas | 1.000,00 | 1.800,00 | 0,00 | 2.800,00 |
| 1.02 Serviços | 0,00 | 900,00 | 0,00 | 900,00 |
| **Receita operacional** | 1.000,00 | 2.700,00 | 0,00 | 3.700,00 |
| Juros e multas recebidos | 0,00 | 0,00 | 6,67 | 6,67 |
| Descontos obtidos | 30,00 | 0,00 | 0,00 | 30,00 |
| **Total das receitas** | 1.030,00 | 2.700,00 | 606,67 | 4.336,67 |
| 2.01 Aluguel | 1.200,00 | 1.200,00 | 1.200,00 | 3.600,00 |
| 2.02 Internet | 0,00 | 150,00 | 0,00 | 150,00 |
| **Despesas fixas** | 1.200,00 | 1.350,00 | 1.200,00 | 3.750,00 |
| 3.01 Fornecedores | 900,00 | 0,00 | 0,00 | 900,00 |
| 3.02 Fretes | 0,00 | 95,50 | 180,00 | 275,50 |
| **Despesas variáveis** | 900,00 | 95,50 | 180,00 | 1.175,50 |
| Juros e multas pagos | 0,00 | 0,00 | 36,00 | 36,00 |
| Descontos concedidos | 0,00 | 50,00 | -50,00 | 0,00 |
| **Total das despesas** | 2.100,00 | 1.495,50 | 1.366,00 | 4.961,50 |
| **Resultado** | -1.070,00 | 1.204,50 | -759,33 | -624,83 |

De onde vem cada número:

- **Vendas, outubro (B1, B2 e B3):** 333,33 + 333,33 + 333,34 = 1.000,00
- **Vendas, novembro (D):** 1.800,00
- **Serviços, novembro (C):** 900,00. O estorno do recebimento não muda a competência: o serviço continua valendo, e o cliente continua devendo.
- **Locação, dezembro (E):** 600,00
- **Aluguel:** 1.200,00 em cada mês (F, G e H)
- **Internet, novembro (I):** 150,00
- **Fornecedores, outubro (J1 e J2):** 450,00 + 450,00 = 900,00
- **Fretes:** 95,50 em novembro (L) e 180,00 em dezembro (M)
- **Juros e multas recebidos, dezembro (nº 11):** 4,00 + 2,67 = 6,67
- **Descontos obtidos, outubro (nº 3):** 30,00
- **Juros e multas pagos, dezembro (nº 12):** 12,00 + 24,00 = 36,00
- **Descontos concedidos:** 50,00 em novembro (nº 5) e -50,00 em dezembro, quando o nº 10 estornou

Os totais e o resultado:

- Receitas, outubro: 0,00 + 1.000,00 + 0,00 + 30,00 = 1.030,00
- Receitas, novembro: 0,00 + 2.700,00 + 0,00 + 0,00 = 2.700,00
- Receitas, dezembro: 600,00 + 0,00 + 6,67 + 0,00 = 606,67
- Despesas, outubro: 1.200,00 + 900,00 + 0,00 + 0,00 = 2.100,00
- Despesas, novembro: 1.350,00 + 95,50 + 0,00 + 50,00 = 1.495,50
- Despesas, dezembro: 1.200,00 + 180,00 + 36,00 - 50,00 = 1.366,00
- Resultado, outubro: 1.030,00 - 2.100,00 = -1.070,00
- Resultado, novembro: 2.700,00 - 1.495,50 = 1.204,50
- Resultado, dezembro: 606,67 - 1.366,00 = -759,33
- Resultado do trimestre: -1.070,00 + 1.204,50 - 759,33 = -624,83

## 4. DRE por caixa

Cada liquidação conta pelo principal, no mês em que aconteceu. O estorno conta negativo, no mês dele. O mês da liquidação não muda.

| Linha | 10/2026 | 11/2026 | 12/2026 | Total |
|---|---|---|---|---|
| 1.01 Vendas | 733,33 | 200,00 | 1.433,33 | 2.366,66 |
| 1.02 Serviços | 0,00 | 900,00 | -900,00 | 0,00 |
| **Receita operacional** | 733,33 | 1.100,00 | 533,33 | 2.366,66 |
| Juros e multas recebidos | 0,00 | 0,00 | 6,67 | 6,67 |
| Descontos obtidos | 30,00 | 0,00 | 0,00 | 30,00 |
| **Total das receitas** | 763,33 | 1.100,00 | 540,00 | 2.403,33 |
| 2.01 Aluguel | 0,00 | 1.200,00 | 1.200,00 | 2.400,00 |
| 2.02 Internet | 0,00 | 150,00 | 0,00 | 150,00 |
| **Despesas fixas** | 0,00 | 1.350,00 | 1.200,00 | 2.550,00 |
| 3.01 Fornecedores | 450,00 | 700,00 | -700,00 | 450,00 |
| **Despesas variáveis** | 450,00 | 700,00 | -700,00 | 450,00 |
| Juros e multas pagos | 0,00 | 0,00 | 36,00 | 36,00 |
| Descontos concedidos | 0,00 | 50,00 | -50,00 | 0,00 |
| **Total das despesas** | 450,00 | 2.100,00 | 486,00 | 3.036,00 |
| **Resultado** | 313,33 | -1.000,00 | 54,00 | -632,67 |

De onde vem cada número:

- **Vendas, outubro (nº 1 e 2):** 400,00 + 333,33 = 733,33. O nº 1 é de uma venda de setembro, mas o dinheiro entrou em outubro.
- **Vendas, novembro (nº 7):** 200,00
- **Vendas, dezembro (nº 11 e 13):** 133,33 + 1.300,00 = 1.433,33
- **Serviços:** 900,00 em novembro (nº 5) e -900,00 em dezembro (nº 10)
- **Aluguel:** 1.200,00 em novembro (nº 4) e 1.200,00 em dezembro (nº 12, só o principal)
- **Internet, novembro (nº 8):** 150,00
- **Fornecedores:** 450,00 em outubro (nº 3), 700,00 em novembro (nº 6) e -700,00 em dezembro (nº 9)
- **Juros, multas e descontos:** os mesmos do DRE por competência

Locação e Fretes não têm linha: nada foi recebido nem pago nelas.

Os totais e o resultado:

- Receitas, outubro: 733,33 + 0,00 + 30,00 = 763,33
- Receitas, novembro: 1.100,00 + 0,00 + 0,00 = 1.100,00
- Receitas, dezembro: 533,33 + 6,67 + 0,00 = 540,00
- Despesas, outubro: 0,00 + 450,00 + 0,00 + 0,00 = 450,00
- Despesas, novembro: 1.350,00 + 700,00 + 0,00 + 50,00 = 2.100,00
- Despesas, dezembro: 1.200,00 - 700,00 + 36,00 - 50,00 = 486,00
- Resultado, outubro: 763,33 - 450,00 = 313,33
- Resultado, novembro: 1.100,00 - 2.100,00 = -1.000,00
- Resultado, dezembro: 540,00 - 486,00 = 54,00
- Resultado do trimestre: 313,33 - 1.000,00 + 54,00 = -632,67

## 5. Fluxo de caixa que atravessa hoje

**De 01/11/2026 a 31/12/2026.** Saldo inicial: o das contas em 31/10/2026.

- Saldo inicial das contas que já existiam: 10.000,00 + 500,00 = 10.500,00
- Outubro (nº 1, 2 e 3): 400,00 + 333,33 - 420,00 = 313,33
- **Saldo inicial do período:** 10.500,00 + 313,33 = 10.813,33

| Dia | Tipo | Conta nova | Entradas | Saídas | Saldo | De onde vem |
|---|---|---|---|---|---|---|
| 05/11/2026 | realizado | 0,00 | 0,00 | 1.200,00 | 9.613,33 | nº 4 |
| 10/11/2026 | realizado | 0,00 | 850,00 | 0,00 | 10.463,33 | nº 5 |
| 16/11/2026 | realizado | 2.000,00 | 0,00 | 0,00 | 12.463,33 | saldo inicial do Banco Novo |
| 18/11/2026 | realizado | 0,00 | 0,00 | 700,00 | 11.763,33 | nº 6 |
| 20/11/2026 | realizado | 0,00 | 200,00 | 0,00 | 11.963,33 | nº 7 |
| 25/11/2026 | realizado | 0,00 | 0,00 | 150,00 | 11.813,33 | nº 8 |
| 01/12/2026 | realizado | 0,00 | 700,00 | 0,00 | 12.513,33 | nº 9, estorno de um pagamento |
| 03/12/2026 | realizado | 0,00 | 0,00 | 850,00 | 11.663,33 | nº 10, estorno de um recebimento |
| 05/12/2026 | realizado | 0,00 | 140,00 | 0,00 | 11.803,33 | nº 11 |
| 07/12/2026 | realizado | 0,00 | 0,00 | 1.236,00 | 10.567,33 | nº 12 |
| 15/12/2026, hoje | realizado | 0,00 | 1.300,00 | 0,00 | 11.867,33 | nº 13 |
| 15/12/2026, hoje | previsto | 0,00 | 500,00 | 0,00 | 12.367,33 | saldo do D |
| Vencido a pagar | previsto | 0,00 | 0,00 | 545,50 | 11.821,83 | J2 e L |
| 20/12/2026 | previsto | 0,00 | 333,34 | 0,00 | 12.155,17 | B3 |
| 22/12/2026 | previsto | 0,00 | 0,00 | 180,00 | 11.975,17 | M |

- Vencido a pagar (J2 e L): 450,00 + 95,50 = 545,50
- Hoje, com o realizado e o previsto juntos: entradas de 1.300,00 + 500,00 = 1.800,00
- **Saldo de hoje, só o realizado:** 11.867,33
- **Saldo previsto, em 31/12/2026:** 11.975,17
- Vencido a receber (C), fora do saldo: 900,00
- **Saldo se os atrasados pagarem:** 11.975,17 + 900,00 = 12.875,17

A conta inteira: 10.813,33 + 2.000,00 - 1.000,00 + 54,00 + 500,00 - 545,50 + 333,34 - 180,00 = 11.975,17. O -1.000,00 e o 54,00 são os resultados de novembro e de dezembro no DRE por caixa.

E e H vencem em janeiro e ficam fora.

## 6. Fluxo de caixa só no passado

**De 01/10/2026 a 30/11/2026.** Saldo inicial, em 30/09/2026: 10.000,00 + 500,00 = 10.500,00. Não há previsto nem vencido, e o saldo final é um só.

| Dia | Tipo | Conta nova | Entradas | Saídas | Saldo | De onde vem |
|---|---|---|---|---|---|---|
| 15/10/2026 | realizado | 0,00 | 400,00 | 0,00 | 10.900,00 | nº 1 |
| 20/10/2026 | realizado | 0,00 | 333,33 | 0,00 | 11.233,33 | nº 2 |
| 30/10/2026 | realizado | 0,00 | 0,00 | 420,00 | 10.813,33 | nº 3 |
| 05/11/2026 | realizado | 0,00 | 0,00 | 1.200,00 | 9.613,33 | nº 4 |
| 10/11/2026 | realizado | 0,00 | 850,00 | 0,00 | 10.463,33 | nº 5 |
| 16/11/2026 | realizado | 2.000,00 | 0,00 | 0,00 | 12.463,33 | saldo inicial do Banco Novo |
| 18/11/2026 | realizado | 0,00 | 0,00 | 700,00 | 11.763,33 | nº 6 |
| 20/11/2026 | realizado | 0,00 | 200,00 | 0,00 | 11.963,33 | nº 7 |
| 25/11/2026 | realizado | 0,00 | 0,00 | 150,00 | 11.813,33 | nº 8 |

- Entradas: 400,00 + 333,33 + 850,00 + 200,00 = 1.783,33
- Saídas: 420,00 + 1.200,00 + 700,00 + 150,00 = 2.470,00
- **Saldo final, em 30/11/2026:** 10.500,00 + 2.000,00 + 1.783,33 - 2.470,00 = 11.813,33

## 7. Fluxo de caixa só no futuro

**De 01/01/2027 a 31/01/2027.** O saldo inicial é o de hoje, menos o vencido a pagar, mais o previsto de hoje até a véspera, 31/12/2026.

- Vencido a pagar (J2 e L), já descontado do saldo inicial: 545,50
- Previsto de hoje a 31/12 (D, B3 e M): 500,00 + 333,34 - 180,00 = 653,34
- **Saldo inicial do período:** 11.867,33 - 545,50 + 653,34 = 11.975,17. É o saldo previsto da seção 5, como tem de ser.

| Dia | Tipo | Conta nova | Entradas | Saídas | Saldo | De onde vem |
|---|---|---|---|---|---|---|
| 05/01/2027 | previsto | 0,00 | 0,00 | 1.200,00 | 10.775,17 | H |
| 08/01/2027 | previsto | 0,00 | 600,00 | 0,00 | 11.375,17 | E |

- **Saldo previsto, em 31/01/2027:** 11.975,17 - 1.200,00 + 600,00 = 11.375,17
- Vencido a receber (C), fora do saldo: 900,00
- **Saldo se os atrasados pagarem:** 11.375,17 + 900,00 = 12.275,17

## 8. Painel de dezembro de 2026

### Os números do mês

| Número | Valor | Conta |
|---|---|---|
| Recebido | 590,00 | nº 10, 11 e 13: -850,00 + 140,00 + 1.300,00 = 590,00 |
| Pago | 536,00 | nº 9 e 12: -700,00 + 1.236,00 = 536,00 |
| Resultado | 54,00 | 590,00 - 536,00 = 54,00, o mesmo do DRE por caixa |
| A receber no período | 833,34 | D e B3: 500,00 + 333,34 = 833,34 |
| A pagar no período | 275,50 | L e M: 95,50 + 180,00 = 275,50 |
| Vencido a receber | 900,00 | C, que venceu em 10/11/2026 |
| Vencido a pagar | 545,50 | J2 e L: 450,00 + 95,50 = 545,50 |

Os 95,50 do L estão em "a pagar no período" e em "vencido a pagar": ele vence em dezembro e já passou do dia.

### Saldo por conta, hoje

| Conta | Saldo | Conta feita |
|---|---|---|
| Banco Exemplo | 7.877,33 | 10.000,00 + 400,00 + 333,33 - 420,00 - 1.200,00 + 850,00 - 1.000,00 - 700,00 + 700,00 + 1.000,00 - 850,00 - 1.236,00 = 7.877,33 |
| Banco Novo | 3.300,00 | 2.000,00 + 1.300,00 = 3.300,00 |
| Caixa | 690,00 | 500,00 + 1.000,00 + 200,00 - 150,00 - 1.000,00 + 140,00 = 690,00 |
| **Total** | 11.867,33 | 7.877,33 + 3.300,00 + 690,00 = 11.867,33 |

### Receitas e despesas por grupo

São as linhas de grupo do DRE por caixa de dezembro: só o principal.

| Natureza | Grupo | Valor |
|---|---|---|
| Receita | Receita operacional | 533,33 |
| Despesa | Despesas fixas | 1.200,00 |
| Despesa | Despesas variáveis | -700,00 |

Os grupos não somam o recebido e o pago, porque os juros, as multas e os descontos ficam fora deles:

- Recebido: 533,33 + 6,67 de juros e multas + 50,00 de desconto estornado = 590,00
- Pago: 1.200,00 - 700,00 + 36,00 de juros e multas = 536,00

### Clientes, pelo que pagaram em dezembro

| Cliente | Recebido | De onde vem |
|---|---|---|
| Cliente Cedro | 1.300,00 | nº 13 |
| Cliente Aurora | 140,00 | nº 11 |
| Cliente Bromélia | -850,00 | nº 10, o estorno |

A soma é o recebido do mês: 1.300,00 + 140,00 - 850,00 = 590,00.

### Os doze meses até dezembro

| Mês | Recebido | Pago | Resultado |
|---|---|---|---|
| 01/2026 a 09/2026, cada um | 0,00 | 0,00 | 0,00 |
| 10/2026 | 733,33 | 420,00 | 313,33 |
| 11/2026 | 1.050,00 | 2.050,00 | -1.000,00 |
| 12/2026 | 590,00 | 536,00 | 54,00 |

- Recebido, outubro (nº 1 e 2): 400,00 + 333,33 = 733,33
- Recebido, novembro (nº 5 e 7): 850,00 + 200,00 = 1.050,00
- Pago, novembro (nº 4, 6 e 8): 1.200,00 + 700,00 + 150,00 = 2.050,00

## 9. As três provas

**1. O resultado do DRE por caixa é a soma dos movimentos de liquidação e estorno.**

| Mês | Movimentos | Resultado do DRE |
|---|---|---|
| 10/2026 | 400,00 + 333,33 - 420,00 = 313,33 | 313,33 |
| 11/2026 | -1.200,00 + 850,00 - 700,00 + 200,00 - 150,00 = -1.000,00 | -1.000,00 |
| 12/2026 | 700,00 - 850,00 + 140,00 - 1.236,00 + 1.300,00 = 54,00 | 54,00 |

**2. O saldo final do fluxo realizado até hoje é a soma dos saldos das contas.** Na seção 5, o saldo realizado de hoje é 11.867,33. Na seção 8, os saldos somam 11.867,33. Por outro caminho, o dos saldos iniciais mais o resultado do trimestre: 10.500,00 + 2.000,00 - 632,67 = 11.867,33.

**3. A soma das linhas de um grupo é o total do grupo.** No trimestre:

| Grupo | Por competência | Por caixa |
|---|---|---|
| Outras receitas | 600,00 = 600,00 | sem linha |
| Receita operacional | 2.800,00 + 900,00 = 3.700,00 | 2.366,66 + 0,00 = 2.366,66 |
| Despesas fixas | 3.600,00 + 150,00 = 3.750,00 | 2.400,00 + 150,00 = 2.550,00 |
| Despesas variáveis | 900,00 + 275,50 = 1.175,50 | 450,00 = 450,00 |

## 10. O que o exemplo não cobre

- Mais de seis grupos, que juntariam os menores em "Demais", e mais de oito clientes.
- Uma conta do plano que muda de grupo.
- Uma empresa sem nenhum lançamento.

## Conferência do dono

- [x] As regras de leitura da seção 2 estão certas: aceitas em 29/12/2026.
- [ ] Conferi linha por linha, em ___/___/______. Até lá, os números têm só o recálculo feito à parte em 29/12/2026, a partir dos fatos da seção 1, que bateu.
