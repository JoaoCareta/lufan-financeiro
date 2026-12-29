import { randomUUID } from "node:crypto";
import type { components } from "@finance/shared/api/schema";
import { minorUnits } from "@finance/shared/format/money";
import { expect, test, type APIRequestContext } from "@playwright/test";
import { ACCOUNTS, signIn } from "../e2e/demo";
import { database, expectOnTime, LIMIT_MILLIS } from "./environment";

type Schemas = components["schemas"];

/** Uma empresa só destes testes: os livros dela são os da carga, e os de titles.spec.ts continuam curtos. */
const COMPANY = "anual";
const SETTLED = 30_000;
/** Uma em cada 25 liquidações foi estornada. */
const REVERSED = SETTLED / 25;
const OPEN = 3000;
const OVERDUE = 2000;
const CANCELLED = 500;
const TRANSFERS = 1000;
/** A soma dos saldos iniciais das quatro contas. */
const OPENINGS = minorUnits("1000000.00");

/** O dia corrente da empresa. */
const TODAY = new Intl.DateTimeFormat("sv-SE", { timeZone: "America/Sao_Paulo" }).format();
const DAY = 86_400_000;
const text = (millis: number) => new Date(millis).toISOString().slice(0, 10);
/** O primeiro dia do mês que está a [offset] meses do corrente. */
const monthStart = (offset: number) => text(Date.UTC(+TODAY.slice(0, 4), +TODAY.slice(5, 7) - 1 + offset, 1));
/** Os doze meses que terminam no corrente, os mesmos do painel. */
const FROM = monthStart(-11);
const UNTIL = text(Date.parse(monthStart(1)) - DAY);

/** O id de um registro da carga, pelo tipo, um dígito, e pelo número dele. */
const id = (type: string, number: string) => `concat('${type}0000000-0000-4000-8000-', lpad(${number}, 12, '0'))`;
const titleId = (number: number) => `50000000-0000-4000-8000-${String(number).padStart(12, "0")}`;
const kindOf = (number: number) => (number % 2 ? "receivables" : "payables");

test.describe.configure({ mode: "serial", timeout: LIMIT_MILLIS });

// Por SQL, como em titles.spec.ts. O ímpar é a receber, e o par, a pagar. Das liquidações, umas têm juros, multa e desconto, umas são
// de metade do título e umas foram estornadas, quase todas noutro mês. Um título em cada três tem a competência no mês anterior
// ao do vencimento.
test.beforeAll(async () => {
  const amount = "(10 + seq % 9973 / 100)";
  const principal = `if(seq % 40 = 1, round(${amount} / 2, 2), ${amount})`;
  const [interest, fine, discount] = ["if(seq % 5, 0, 1.23)", "if(seq % 10, 0, 2)", "if(seq % 7, 0, 0.5)"];
  const cash = `if(seq % 2, 1, -1) * (${principal} + ${interest} + ${fine} - ${discount})`;
  const settledOn = `date_add('${FROM}', interval seq % ${(Date.parse(TODAY) - Date.parse(FROM)) / DAY + 1} day)`;
  const reversedOn = `least('${TODAY}', date_add(${settledOn}, interval 35 day))`;
  const titles = (first: number, count: number, due: string, balance = amount, cancelled = "null") => `insert into title
      (company_id, id, plan_id, installment, installments, kind, party_id, account_id, description, competence, due_date,
      amount, balance, cancellation_reason, revision)
    select '${COMPANY}', ${id("5", "seq")}, ${id("5", "seq")}, 1, 1, if(seq % 2, 'receivable', 'payable'),
      ${id("3", "1 + seq div 2 % 400")}, ${id("2", "1 + seq div 2 % 8 + if(seq % 2, 0, 8) + seq % 3 * 16")}, 'Carga',
      date_format(date_sub(${due}, interval if(seq % 3, 0, 1) month), '%Y-%m-01'), ${due}, ${amount}, ${balance}, ${cancelled}, 1
    from seq_${first}_to_${first + count - 1}`;
  const movements = (columns: string, rows: string) =>
    `insert into cash_movement (company_id, id, account_id, occurred_on, amount, description${columns})
    select '${COMPANY}', ${rows}`;
  const reversals = `from seq_1_to_${SETTLED} where seq % 25 = 0`;
  const transferDay = `date_add('${FROM}', interval seq % 300 day)`;
  const statements = [
    `insert into company (id, group_id, name) values ('${COMPANY}', 'grupo-demo', 'Empresa de um ano cheio')`,
    `insert into user_policy (company_id, account_id, group_id, administrator)
      values ('${COMPANY}', '00000000-0000-4000-8000-000000000001', 'grupo-demo', true)`,
    `insert into chart_group (company_id, id, nature, name, active, revision, request_id)
      select '${COMPANY}', ${id("1", "seq")}, if(seq <= 8, 'revenue', 'expense'), concat('Grupo ', seq), true, 1, uuid()
      from seq_1_to_16`,
    `insert into chart_account (company_id, id, group_id, code, name, active, revision, request_id)
      select '${COMPANY}', ${id("2", "seq")}, ${id("1", "1 + (seq - 1) % 16")}, seq, concat('Conta ', seq), true, 1, uuid()
      from seq_1_to_48`,
    `insert into party (company_id, id, name, active, revision, request_id)
      select '${COMPANY}', ${id("3", "seq")}, concat('Parceiro ', seq), true, 1, uuid() from seq_1_to_400`,
    `insert into party_role (company_id, party_id, role)
      select company_id, id, role from party join (select 'customer' role union select 'supplier') roles
      where company_id = '${COMPANY}'`,
    // A quarta conta abre no meio do ano: o saldo inicial dela não é entrada.
    `insert into financial_account (company_id, id, name, kind, bank, opened_on, opening, active, revision, request_id)
      select '${COMPANY}', ${id("4", "seq")}, concat('Banco ', seq), 'bank', 'Banco Modelo',
        if(seq = 4, '${monthStart(-5)}', '${text(Date.parse(FROM) - DAY)}'), seq * 100000, true, 1, uuid()
      from seq_1_to_4`,
    titles(
      1,
      SETTLED,
      `date_sub(${settledOn}, interval seq % 20 day)`,
      `if(seq % 25, ${amount} - ${principal}, ${amount})`,
    ),
    titles(SETTLED + 1, OPEN, `date_add('${TODAY}', interval seq % 200 day)`),
    titles(SETTLED + OPEN + 1, OVERDUE, `date_sub('${TODAY}', interval 1 + seq % 300 day)`),
    titles(SETTLED + OPEN + OVERDUE + 1, CANCELLED, settledOn, amount, "'Carga'"),
    movements(
      "",
      `${id("6", "seq")}, ${id("4", "1 + seq % 3")}, ${settledOn}, ${cash}, 'Carga' from seq_1_to_${SETTLED}`,
    ),
    `insert into title_settlement
        (company_id, id, title_id, settled_on, principal, interest, fine, discount, account_id, method, request_id)
      select '${COMPANY}', ${id("6", "seq")}, ${id("5", "seq")}, ${settledOn}, ${principal}, ${interest}, ${fine}, ${discount},
        ${id("4", "1 + seq % 3")}, 'pix', uuid()
      from seq_1_to_${SETTLED}`,
    movements(
      ", reverses_id",
      `${id("7", "seq")}, ${id("4", "1 + seq % 3")}, ${reversedOn}, -${cash}, 'Carga', ${id("6", "seq")} ${reversals}`,
    ),
    `insert into title_settlement_reversal (company_id, id, settlement_id, reversed_on, reason, request_id)
      select '${COMPANY}', ${id("7", "seq")}, ${id("6", "seq")}, ${reversedOn}, 'Carga', uuid() ${reversals}`,
    `insert into treasury_transfer
        (company_id, id, from_account_id, to_account_id, occurred_on, amount, description, request_id)
      select '${COMPANY}', ${id("8", "seq")}, ${id("4", "1")}, ${id("4", "2")}, ${transferDay}, 5, 'Carga', uuid()
      from seq_1_to_${TRANSFERS}`,
    ...[
      ["9", "1", "-5"],
      ["a", "2", "5"],
    ].map(([type, account, signed]) =>
      movements(
        ", transfer_id",
        `${id(type, "seq")}, ${id("4", account)}, ${transferDay}, ${signed}, 'Carga', ${id("8", "seq")} from seq_1_to_${TRANSFERS}`,
      ),
    ),
  ];
  await database(`mariadb -u root finance -e "start transaction; ${statements.join("; ")}; commit"`);
});

/** As linhas que [sql] devolve, cada uma com as colunas em texto. */
const rows = async (sql: string) =>
  (await database(`mariadb -u root -N finance -e "${sql}"`))
    .trim()
    .split("\n")
    .map((line) => line.split("\t"));

const sum = (values: string[]) => values.reduce((total, value) => total + minorUnits(value), 0n);

/** Um cliente da API: o que ele leu, o que liquidou e quanto esperou, em ms. */
class Client {
  readonly times = {
    painel: [] as number[],
    "DRE por competência": [] as number[],
    "DRE por caixa": [] as number[],
    "fluxo de caixa": [] as number[],
    "liquidação e estorno": [] as number[],
  };
  settled = 0;
  reversed = 0;

  constructor(
    private readonly request: APIRequestContext,
    private readonly authorization: string,
  ) {}

  /** O corpo da resposta certa: qualquer outra é uma falha. Com [data], envia um comando. */
  async call<T>(path: string, times?: number[], data?: object): Promise<T> {
    const options = { headers: { authorization: this.authorization }, data };
    const start = performance.now();
    const response = await this.request[data ? "post" : "get"](`/api/companies/${COMPANY}/${path}`, options);
    times?.push(performance.now() - start);
    await expect(response).toBeOK();
    return response.json();
  }

  /** O clique duplo: o mesmo comando, duas vezes ao mesmo tempo. */
  private async twice(path: string, data: object) {
    const send = () => this.call<Schemas["TitleRecord"]>(path, this.times["liquidação e estorno"], data);
    return (await Promise.all([send(), send()]))[0];
  }

  /** Liquida uma parte do título [number], que estava em aberto, e com [reversing] a estorna. */
  async settle(number: number, reversing: boolean) {
    const path = `${kindOf(number)}/${titleId(number)}/settlements`;
    const draft: Schemas["CreateSettlement"] = {
      ...{ requestId: randomUUID(), date: TODAY, principal: "1.00", interest: "0.07", fine: "0.02", discount: "0.05" },
      ...{ accountId: `40000000-0000-4000-8000-00000000000${1 + (number % 4)}`, method: "pix" },
    };
    const { settlements } = await this.twice(path, draft);
    this.settled++;
    if (!reversing) return;
    const reversal: Schemas["CreateSettlementReversal"] = { requestId: randomUUID(), date: TODAY, reason: "Operação" };
    await this.twice(`${path}/${settlements[0].id}/reversal`, reversal);
    this.reversed++;
  }

  /** Os quatro relatórios de um ano, como as telas os pedem. */
  async reports() {
    const months = `from=${FROM.slice(0, 7)}&until=${UNTIL.slice(0, 7)}`;
    const statement = (regime: string, times: number[]) =>
      this.call<Schemas["IncomeStatement"]>(`reports/income-statement?regime=${regime}&${months}`, times);
    const dashboard = await this.call<Schemas["Dashboard"]>("reports/dashboard", this.times.painel);
    const accrual = await statement("accrual", this.times["DRE por competência"]);
    const cash = await statement("cash", this.times["DRE por caixa"]);
    const flow = await this.call<Schemas["CashFlowReport"]>(
      `reports/cash-flow?from=${FROM}&until=${UNTIL}`,
      this.times["fluxo de caixa"],
    );
    // O saldo sai do caixa, e o resultado, das liquidações: no meio delas, só um painel de um instante só tem os dois na mesma conta.
    const results = sum(dashboard.evolution.map(({ result }) => result));
    expect(minorUnits(dashboard.balances?.total ?? "0") - results).toBe(OPENINGS);
    // As linhas do fluxo levam do saldo inicial ao final.
    const moved = flow.days.map(
      ({ opened, inflow, outflow }) => minorUnits(opened) + minorUnits(inflow) - minorUnits(outflow),
    );
    const end = moved.reduce((total, day) => total + day, minorUnits(flow.opening));
    expect(end - minorUnits(flow.overduePayable)).toBe(minorUnits(flow.closing));
    return { dashboard, accrual, cash, flow };
  }

  /** Os livros batem entre si, e cada relatório, com eles. Os livros vêm direto das tabelas, e não das contas do servidor. */
  async expectReportsToAgree() {
    const ours = `company_id = '${COMPANY}'`;
    const year = `between '${FROM}' and '${UNTIL}'`;
    const month = `due_date between '${monthStart(0)}' and '${UNTIL}'`;

    // As liquidações confirmadas estão todas aqui, e o que falta em cada título é o valor menos o principal das de pé.
    const [[settled, reversed, wrong]] = await rows(`select
      (select count(*) from title_settlement where ${ours}), (select count(*) from title_settlement_reversal where ${ours}),
      (select count(*) from title t left join (
        select s.title_id, sum(s.principal) principal from title_settlement s
        left join title_settlement_reversal r on r.company_id = s.company_id and r.settlement_id = s.id
        where s.company_id = '${COMPANY}' and r.id is null group by s.title_id) standing on standing.title_id = t.id
        where t.company_id = '${COMPANY}' and t.balance <> t.amount - coalesce(standing.principal, 0))`);
    expect([settled, reversed, wrong].map(Number)).toEqual([SETTLED + this.settled, REVERSED + this.reversed, 0]);

    const { dashboard, accrual, cash, flow } = await this.reports();
    // O que não é transferência é liquidação ou estorno: o resultado por caixa do ano, e o de cada mês.
    const movements = await rows(`select date_format(occurred_on, '%Y-%m') month, sum(amount) from cash_movement
      where ${ours} and transfer_id is null and occurred_on ${year} group by month order by month`);
    expect(movements).toHaveLength(12);
    expect(dashboard.evolution.map(({ month: name, result }) => [name, result])).toEqual(movements);
    expect(cash.result).toEqual(movements.map(([, amount]) => amount));
    expect(minorUnits(cash.total)).toBe(sum(movements.map(([, amount]) => amount)));

    // Por competência, os títulos não cancelados, mais os juros, as multas e os descontos pela data do caixa.
    const accrued =
      await rows(`select date_format(day, '%Y-%m') month, sum(if(kind = 'receivable', 1, -1) * value) from (
      select competence day, kind, amount value from title where ${ours} and cancellation_reason is null
      union all select e.day, t.kind, e.sign * (s.interest + s.fine - s.discount) from (
        select id, settled_on day, 1 sign from title_settlement where ${ours}
        union all select settlement_id, reversed_on, -1 from title_settlement_reversal where ${ours}) e
        join title_settlement s on s.company_id = '${COMPANY}' and s.id = e.id
        join title t on t.company_id = s.company_id and t.id = s.title_id) facts
      where day ${year} group by month order by month`);
    expect(accrual.result).toEqual(accrued.map(([, amount]) => amount));
    expect(minorUnits(accrual.total)).toBe(sum(accrual.result));

    const due =
      await rows(`select kind, sum(if(${month}, balance, 0)), sum(if(due_date < '${TODAY}', balance, 0)) from title
      where ${ours} and cancellation_reason is null group by kind order by kind desc`);
    expect(due).toEqual([
      ["receivable", dashboard.receivable, dashboard.overdueReceivable],
      ["payable", dashboard.payable, dashboard.overduePayable],
    ]);
    expect([flow.overdueReceivable, flow.overduePayable]).toEqual(due.map(([, , overdue]) => overdue));

    // O saldo realizado de hoje é o inicial de cada conta mais os movimentos dela.
    const [[balance]] = await rows(`select (select sum(opening) from financial_account where ${ours})
      + (select sum(amount) from cash_movement where ${ours})`);
    const accounts = await this.call<Schemas["FinancialAccounts"]>("treasury/accounts");
    const realized = flow.days.filter(({ forecast }) => !forecast).at(-1)?.balance;
    expect([accounts.total, dashboard.balances?.total, realized]).toEqual([balance, balance, balance]);
  }
}

test("com um ano de 30.000 liquidações e 5.000 títulos em aberto, os relatórios respondem no prazo enquanto outros liquidam, e batem com os livros", async ({
  page,
}) => {
  const client = new Client(page.request, await signIn(page, ACCOUNTS.admin));
  await client.expectReportsToAgree();
  for (const times of Object.values(client.times)) times.length = 0;

  let writing = true;
  let next = SETTLED;
  const writer = async () => {
    for (let round = 0; round < 40; round++) await client.settle(++next, round % 4 === 0);
  };
  const reader = async () => {
    while (writing) await client.reports();
  };
  // A mesma carga dos outros testes: 16 comandos e 4 leituras ao mesmo tempo.
  const writers = Promise.all(Array.from({ length: 8 }, writer)).finally(() => (writing = false));
  await Promise.all([writers, ...Array.from({ length: 4 }, reader)]);

  expectOnTime(client.times);
  await client.expectReportsToAgree();
});
