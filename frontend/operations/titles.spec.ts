import { randomUUID } from "node:crypto";
import type { components } from "@finance/shared/api/schema";
import { decimalText, minorUnits } from "@finance/shared/format/money";
import { expect, test, type APIRequestContext, type Page } from "@playwright/test";
import { ACCOUNTS, signIn } from "../e2e/demo";
import {
  compose,
  copyDatabase,
  database,
  expectOnTime,
  LIMIT_MILLIS,
  restoreDatabase,
  snapshot,
  startApi,
} from "./environment";

type Schemas = components["schemas"];
type TitleRecord = Schemas["TitleRecord"];
/** Uma página de qualquer lista da API. */
type Listed<T> = { items: T[]; next: string | null };
type Kind = "payables" | "receivables";

/** Um comando pronto para enviar, e para reenviar com a mesma chave e o mesmo corpo. [confirm] confere a resposta e a anota. */
type Command = { path: string; data: { requestId: string }; confirm: (record: TitleRecord) => void };
/** Uma liquidação que a API confirmou. */
type Settled = { id: string; path: string; draft: Schemas["CreateSettlement"]; reversed: boolean };

const DEMO = "00000000-0000-4000-8000-000000000";
const BANK = DEMO + "401";
const CASH = DEMO + "402";
const PLANS: Record<Kind, { partyId: string; accountId: string }> = {
  payables: { partyId: DEMO + "201", accountId: DEMO + "315" },
  receivables: { partyId: DEMO + "202", accountId: DEMO + "311" },
};
const KINDS = ["payables", "receivables"] as const;
/** O dia de todas as liquidações e estornos daqui: o extrato só dele as traz, e nenhum lançamento da base. */
const SETTLED_ON = "2026-12-01";
/** Os lançamentos da base: 2.500 transferências, cada uma com os dois lados. */
const TRANSFERS = 2500;
/** Os títulos da base, todos a pagar e em aberto: a lista a pagar é a longa, e a a receber, a curta. */
const OPEN_TITLES = 5000;
/** A descrição do que veio da base. */
const SEEDED = "Carga da base";

const cents = (values: string[]) => values.reduce((sum, value) => sum + minorUnits(value), 0n);
const cashOf = ({ principal, interest, fine, discount }: Schemas["CreateSettlement"]) =>
  cents([principal, interest, fine, "-" + discount]);
const later = (date: string, days: number) => new Date(Date.parse(date) + days * 86_400_000).toISOString().slice(0, 10);
const inOrder = <T>(rows: T[]) => rows.map((row) => String(row)).sort();

test.describe.configure({ mode: "serial", timeout: LIMIT_MILLIS });

// Por SQL, e não pela API: são milhares de comandos em fila na trava da empresa. São transferências, e não liquidações, porque cada
// uma se completa em duas tabelas da Tesouraria: nenhum título deixa de bater com o caixa por causa delas. Os títulos da base não têm
// liquidação nenhuma, e por isso o saldo de cada um é o valor: também não mexem no caixa.
test.beforeAll(async () => {
  const transfers = `insert into treasury_transfer
      (company_id, id, from_account_id, to_account_id, occurred_on, amount, description, request_id)
    select 'matriz', uuid(), if(seq % 2, '${BANK}', '${CASH}'), if(seq % 2, '${CASH}', '${BANK}'),
      date_add('2026-10-01', interval seq % 60 day), 1 + seq % 997 / 100, '${SEEDED}', uuid()
    from seq_1_to_${TRANSFERS}`;
  const side = (account: string, sign: string) =>
    `select company_id, uuid(), ${account}, occurred_on, ${sign}amount, description, id
    from treasury_transfer where description = '${SEEDED}'`;
  const movements = `insert into cash_movement (company_id, id, account_id, occurred_on, amount, description, transfer_id)
    ${side("from_account_id", "-")} union all ${side("to_account_id", "")}`;
  const { partyId, accountId } = PLANS.payables;
  const titles = `insert into title
      (company_id, id, plan_id, installment, installments, kind, party_id, account_id, description, competence, due_date,
      amount, balance, revision)
    select 'matriz', uuid(), uuid(), 1, 1, 'payable', '${partyId}', '${accountId}', '${SEEDED}', '2026-10-01',
      date_add('2026-10-01', interval seq % 180 day), 1 + seq % 997 / 100, 1 + seq % 997 / 100, 1
    from seq_1_to_${OPEN_TITLES}`;
  await database(`mariadb -u root finance -e "start transaction; ${transfers}; ${movements}; ${titles}; commit"`);
});

/** A API recusou o comando: diferente do que ficou sem resposta, reenviar não muda nada. */
class Refused extends Error {}

/** Um cliente da API, os títulos que ele lançou e as liquidações que ela confirmou a ele. */
class Books {
  /** As confirmadas, pela chave do pedido. */
  settled = new Map<string, Settled>();
  /** Os comandos confirmados, na ordem. */
  readonly sent: Command[] = [];
  /** Quanto cada pedido da carga esperou a resposta, em ms. */
  readonly times = {
    "liquidação e estorno": [] as number[],
    "lista a pagar": [] as number[],
    "lista a receber": [] as number[],
    extrato: [] as number[],
    saldos: [] as number[],
  };
  private readonly titles: string[] = [];
  private asked = 0;

  constructor(
    private readonly request: APIRequestContext,
    private readonly authorization: string,
  ) {}

  /** Entra e lança 60 títulos de 1.000,00 a pagar e 60 a receber. */
  static async opened(page: Page) {
    const books = new Books(page.request, await signIn(page, ACCOUNTS.admin));
    for (const kind of KINDS) {
      const data: Schemas["CreateTitle"] = {
        ...{ ...PLANS[kind], requestId: randomUUID(), description: "Operação", competence: "2026-12" },
        ...{ dueDate: "2026-12-10", amount: "60000.00", installments: 60 },
      };
      const { installments } = await books.call<TitleRecord>(kind, data);
      books.titles.push(...installments.map(({ id }) => `${kind}/${id}`));
    }
    return books;
  }

  /** O corpo da resposta certa: qualquer outra, ou a falta dela, é uma falha. Com [data], envia um comando. */
  private async call<T>(path: string, data?: object, times?: number[]): Promise<T> {
    const options = { headers: { authorization: this.authorization }, data };
    const start = performance.now();
    const response = await this.request[data ? "post" : "get"]("/api/companies/matriz/" + path, options);
    times?.push(performance.now() - start);
    const status = response.status();
    if (status >= 400 && status < 500) throw new Refused(`${path}: ${status} ${await response.text()}`);
    await expect(response).toBeOK();
    return response.json();
  }

  /** A próxima liquidação: cada uma vai para outro título e, no mesmo título, nenhuma repete o principal, que a identifica. */
  settling(): Command {
    const order = this.asked++;
    const title = this.titles[order % this.titles.length];
    const path = title + "/settlements";
    const draft: Schemas["CreateSettlement"] = {
      requestId: randomUUID(),
      date: SETTLED_ON,
      principal: decimalText(100n + BigInt(Math.floor(order / this.titles.length))),
      ...{ interest: "0.07", fine: "0.02", discount: "0.05" },
      accountId: order % 2 ? BANK : CASH,
      method: "pix",
    };
    const confirm = ({ settlements }: TitleRecord) => {
      const found = settlements.filter(({ principal }) => principal === draft.principal);
      expect(found, `${draft.requestId} aparece uma vez em ${title}`).toHaveLength(1);
      const before = this.settled.get(draft.requestId);
      if (before) expect(found[0].id).toBe(before.id);
      else this.settled.set(draft.requestId, { id: found[0].id, path, draft, reversed: false });
    };
    return { path, data: draft, confirm };
  }

  /** O estorno da liquidação que [command] fez, já confirmada. */
  reversing(command: Command): Command {
    const { requestId } = command.data;
    const { id, path } = this.confirmed(requestId);
    const data: Schemas["CreateSettlementReversal"] = { requestId: randomUUID(), date: SETTLED_ON, reason: "Operação" };
    const confirm = ({ settlements }: TitleRecord) => {
      const reversal = settlements.find((settlement) => settlement.id === id)?.reversal;
      expect(reversal).toEqual({ date: data.date, reason: data.reason });
      this.confirmed(requestId).reversed = true;
    };
    return { path: `${path}/${id}/reversal`, data, confirm };
  }

  private confirmed(requestId: string): Settled {
    const settled = this.settled.get(requestId);
    if (!settled) throw new Error("Liquidação ainda não confirmada: " + requestId);
    return settled;
  }

  /** Envia o comando e só volta com a confirmação dele. */
  async send(command: Command) {
    command.confirm(await this.call(command.path, command.data, this.times["liquidação e estorno"]));
    this.sent.push(command);
  }

  /** O clique duplo: cada comando, duas vezes ao mesmo tempo. */
  async sendTwice(commands: Command[]) {
    for (const command of commands) await Promise.all([this.send(command), this.send(command)]);
  }

  /** Todas as páginas de uma lista. */
  private async pages<T>(path: string, params: Record<string, string>, times?: number[]) {
    const items: T[] = [];
    let after: string | null = null;
    do {
      const query = new URLSearchParams({ ...params, ...(after && { after }) });
      const page: Listed<T> = await this.call(`${path}?${query}`, undefined, times);
      items.push(...page.items);
      after = page.next;
    } while (after);
    return items;
  }

  private statement = (accountId: string, from: string, until: string, times?: number[]) =>
    this.pages<Schemas["StatementLine"]>(`treasury/accounts/${accountId}/statement`, { from, until }, times);

  /** O que uma pessoa lê enquanto as outras liquidam: a lista, os saldos e o extrato, que traz tudo o que já se confirmou. */
  async readAlong() {
    const before = [...this.settled.values()].map(({ id }) => id);
    // Como a tela abre: os títulos em aberto, com os totais.
    await this.call("payables?status=open", undefined, this.times["lista a pagar"]);
    await this.call("receivables?status=open", undefined, this.times["lista a receber"]);
    await this.call("treasury/accounts", undefined, this.times.saldos);
    const lines = [];
    for (const account of [BANK, CASH]) {
      lines.push(...(await this.statement(account, SETTLED_ON, SETTLED_ON, this.times.extrato)));
    }
    expect(lines.map(({ id }) => id)).toEqual(expect.arrayContaining(before));
  }

  /** A ficha de cada um dos [ids] da natureza, oito por vez. */
  private async records(kind: Kind, ids: string[]) {
    const records: (TitleRecord & { kind: Kind })[] = [];
    for (let from = 0; from < ids.length; from += 8) {
      const some = ids.slice(from, from + 8).map((id) => this.call<TitleRecord>(`${kind}/${id}`));
      records.push(...(await Promise.all(some)).map((record) => ({ ...record, kind })));
    }
    return records;
  }

  /** Os títulos daqui, de uma natureza. */
  private ids = (kind: Kind) =>
    this.titles.filter((title) => title.startsWith(kind)).map((title) => title.split("/")[1]);

  /** As liquidações que a API mostra nos títulos daqui: o id, o título, os valores, a conta e se foi estornada. */
  private own(records: TitleRecord[]) {
    const titles = new Set(this.titles.map((title) => title.split("/")[1]));
    return records
      .filter(({ title }) => titles.has(title.id))
      .flatMap(({ title, settlements }) =>
        settlements.map((settlement) => {
          const { id, principal, interest, fine, discount, cash, account, reversal } = settlement;
          return String([id, title.id, principal, interest, fine, discount, cash, account.id, reversal !== null]);
        }),
      );
  }

  private expected = () =>
    [...this.settled.values()].map(({ id, path, draft, reversed }) => {
      const { principal, interest, fine, discount, accountId } = draft;
      const cash = decimalText(cashOf(draft));
      return String([id, path.split("/")[1], principal, interest, fine, discount, cash, accountId, reversed]);
    });

  /** Nada do que se confirmou se perdeu. O que ficou sem resposta pode estar gravado ou não. */
  async expectTheConfirmed() {
    const records = [];
    for (const kind of KINDS) records.push(...(await this.records(kind, this.ids(kind))));
    const found = this.own(records).map((row) => row.split(",")[0]);
    expect(found).toEqual(expect.arrayContaining([...this.settled.values()].map(({ id }) => id)));
  }

  /** Cada confirmada uma vez, e nada mais. Os títulos, as liquidações, o caixa e os saldos da empresa contam a mesma história. */
  async expectBooksToAgree() {
    // Todos os títulos da empresa passam pela conferência. Os da base, que ninguém liquida, pela lista: a ficha de cada um levaria
    // minutos. Uma liquidação perdida num deles mudaria o saldo aqui, ou sobraria no caixa logo abaixo.
    const records = [];
    const seeded = [];
    for (const kind of KINDS) {
      const titles = await this.pages<Schemas["Title"]>(kind, {});
      const touched = titles.filter(({ description }) => description !== SEEDED);
      records.push(
        ...(await this.records(
          kind,
          touched.map(({ id }) => id),
        )),
      );
      seeded.push(...titles.filter(({ description }) => description === SEEDED));
    }
    expect(seeded).toHaveLength(OPEN_TITLES);
    expect(seeded.filter(({ amount, balance }) => amount !== balance)).toEqual([]);
    expect(this.own(records).sort()).toEqual(this.expected().sort());

    // O que falta em cada título é o valor menos o principal das liquidações de pé.
    const standing = ({ settlements }: TitleRecord) => settlements.filter(({ reversal }) => reversal === null);
    expect(records.map(({ title }) => [title.id, minorUnits(title.amount) - minorUnits(title.balance)])).toEqual(
      records.map((record) => [record.title.id, cents(standing(record).map(({ principal }) => principal))]),
    );

    // O caixa que os títulos dizem: cada liquidação é um movimento, e o estorno dela, o contrário.
    const flows = records.flatMap(({ kind, settlements }) => {
      const sign = kind === "payables" ? -1n : 1n;
      return settlements.map((settlement) => ({ ...settlement, signed: sign * minorUnits(settlement.cash) }));
    });
    const { items: accounts } = await this.call<Schemas["FinancialAccounts"]>("treasury/accounts");
    let transfers = 0;
    let transferred = 0n;
    for (const { id, name, openedOn, opening, balance } of accounts) {
      const lines = [];
      // Um extrato tem no máximo um ano.
      for (let from = openedOn; Date.parse(from) <= Date.now(); from = later(from, 365)) {
        lines.push(...(await this.statement(id, from, later(from, 364))));
      }
      const signed = lines.map(({ flow, amount, ...line }) => ({
        ...line,
        cents: flow === "inflow" ? minorUnits(amount) : -minorUnits(amount),
      }));
      const here = flows.filter(({ account }) => account.id === id);
      const entries = here.flatMap((flow) => [
        ["liquidação", flow.id, flow.signed],
        ...(flow.reversal ? [["estorno", flow.id, -flow.signed]] : []),
      ]);
      const settling = signed.filter(({ transferId }) => transferId === null);
      expect(
        inOrder(
          settling.map((line) => [line.reversesId ? "estorno" : "liquidação", line.reversesId ?? line.id, line.cents]),
        ),
        `o caixa das liquidações em ${name}`,
      ).toEqual(inOrder(entries));

      const between = signed.filter(({ transferId }) => transferId !== null);
      const moved = between.reduce((sum, line) => sum + line.cents, 0n);
      const kept = here.filter(({ reversal }) => reversal === null).reduce((sum, flow) => sum + flow.signed, 0n);
      expect(minorUnits(balance ?? ""), `o saldo de ${name}`).toBe(minorUnits(opening ?? "") + kept + moved);
      transfers += between.length;
      transferred += moved;
    }
    // O dinheiro que passa de uma conta para outra não aparece nem some, e a base da carga está toda aqui.
    expect(transferred).toBe(0n);
    expect(transfers).toBeGreaterThanOrEqual(2 * TRANSFERS);
  }
}

test("com 5.000 lançamentos e 5.000 títulos na base, liquidações e leituras simultâneas respondem no prazo, e os livros batem", async ({
  page,
}) => {
  const books = await Books.opened(page);
  let writing = true;
  const writer = async () => {
    for (let round = 0; round < 40; round++) {
      const settling = books.settling();
      await books.sendTwice([settling]);
      if (round % 4 === 0) await books.sendTwice([books.reversing(settling)]);
    }
  };
  const reader = async () => {
    while (writing) await books.readAlong();
  };
  // A mesma carga de parties.spec.ts, 16 comandos e 4 leituras ao mesmo tempo: mais do que as 10 conexões do pool, de propósito. Os
  // comandos de uma empresa esperam a vez na trava dela, cada um com uma conexão, e é essa fila que se mede.
  const writers = Promise.all(Array.from({ length: 8 }, writer)).finally(() => (writing = false));
  await Promise.all([writers, ...Array.from({ length: 4 }, reader)]);

  await books.expectBooksToAgree();
  expectOnTime(books.times);
});

test("a parada forçada da API não perde liquidação confirmada, e o reenvio das que ficaram sem resposta não dobra nenhuma", async ({
  page,
}) => {
  const books = await Books.opened(page);
  const unanswered: Command[] = [];
  let stopping = false;
  const writer = async () => {
    for (let round = 0; ; round++) {
      let command = books.settling();
      try {
        await books.send(command);
        if (round % 4 === 0) await books.send((command = books.reversing(command)));
      } catch (error) {
        if (!stopping || error instanceof Refused) throw error;
        unanswered.push(command);
        return;
      }
    }
  };
  const writers = Promise.all(Array.from({ length: 5 }, writer));
  // Mais liquidações que títulos antes da parada, com todos os pedidos ainda saindo.
  const enough = expect.poll(() => books.settled.size, { timeout: 60_000 }).toBeGreaterThan(150);
  await Promise.race([enough, writers]);
  stopping = true;
  await compose("kill", "api");
  await writers;
  expect(unanswered).toHaveLength(5);

  await startApi(page.request);
  await books.expectTheConfirmed();
  await books.sendTwice([...unanswered, ...books.sent.slice(-5)]);
  await books.expectBooksToAgree();
});

test("o banco refeito com a cópia tirada no meio das liquidações volta com os livros batendo, e o reenvio não dobra nenhuma", async ({
  page,
}) => {
  const copy = test.info().outputPath("copy.sql");
  const books = await Books.opened(page);
  const early = Array.from({ length: 20 }, () => books.settling());
  for (const command of early) await books.send(command);
  await books.send(books.reversing(early[0]));
  const before = await snapshot();
  const known = structuredClone(books.settled);

  const late = [...Array.from({ length: 5 }, () => books.settling()), books.reversing(early[1])];
  await copyDatabase(copy, () => Promise.all(late.map((command) => books.send(command))));
  await compose("stop", "api");
  await restoreDatabase(copy);
  expect(await snapshot()).toEqual(before);

  // O que entrou depois de a cópia começar não está nela, nem no caixa nem no título, e o reenvio o grava.
  books.settled = known;
  await startApi(page.request);
  await books.expectBooksToAgree();
  await books.sendTwice([...early, ...late]);
  await books.expectBooksToAgree();
});
