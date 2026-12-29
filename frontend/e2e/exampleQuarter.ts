import { randomUUID } from "node:crypto";
import { expect, type Page } from "@playwright/test";
import type { components } from "../packages/shared/src/api/schema";
import { checkNotNull } from "../tests/support/checkNotNull";
import { exampleTables } from "../tests/support/example";

type Schemas = components["schemas"];
type Row = Record<string, string>;

/** `1.234,50` do exemplo como a API o recebe. */
const amount = (text: string) => text.replaceAll(".", "").replace(",", ".");
/** `15/12/2026` ou `12/2026`, do exemplo, na ordem da API. */
const civil = (text: string) => text.split("/").reverse().join("-");
const named = (keys: string[], rows: string[][]): Row[] =>
  rows.map((cells) => Object.fromEntries(keys.map((key, at) => [key, cells[at]])));

/** O que a seção 1 de `docs/qa/fase-2-exemplo.md` conta, tabela por tabela. */
function facts() {
  const [accounts, chart, titles, settlements, transfers] = exampleTables("O que aconteceu");
  return {
    accounts: named(["name", "opening", "openedOn"], accounts),
    chart: named(["nature", "group", "account"], chart),
    titles: named(["key", "nature", "party", "code", "competence", "due", "amount", "left", "situation"], titles),
    settlements: named(
      ["number", "date", "title", "what", "principal", "interest", "fine", "discount", "cash", "account"],
      settlements,
    ),
    transfers: named(["date", "from", "to", "amount"], transfers),
  };
}

/**
 * Lança o trimestre do exemplo pela API, na empresa [company] da demonstração. O que ela já tem vira parte dele: os títulos são
 * cancelados, e a conta financeira e as do plano ficam com os nomes do exemplo. Vale uma vez em cada banco.
 */
export async function recordExample(page: Page, authorization: string, company: string) {
  const { accounts, chart, titles, settlements, transfers } = facts();
  const send = async <T>(method: "get" | "post" | "put", path: string, data?: object): Promise<T> => {
    const answer = await page.request[method](`/api/companies/${company}/${path}`, {
      headers: { authorization },
      data,
    });
    expect(answer.ok(), `${method} ${path}: ${answer.status()} ${await answer.text()}`).toBe(true);
    return (await answer.json()) as T;
  };
  const post = <T>(path: string, data: object) => send<T>("post", path, { requestId: randomUUID(), ...data });
  const listOf = (nature: string) => (nature === "A receber" ? "receivables" : "payables");

  for (const list of ["receivables", "payables"])
    for (const { id, revision } of (await send<Schemas["TitlePage"]>("get", list)).items)
      await send("post", `${list}/${id}/cancellation`, { reason: "Fora do exemplo", revision });

  const bankAccounts = new Map<string, string>();
  const [existing] = (await send<Schemas["FinancialAccounts"]>("get", "treasury/accounts")).items;
  for (const [at, { name, opening, openedOn }] of accounts.entries()) {
    const values = { name, opening: amount(opening), openedOn: civil(openedOn), overdrawn: false };
    const { id } =
      at === 0
        ? await send<Schemas["FinancialAccount"]>("put", `treasury/accounts/${existing.id}`, { ...existing, ...values })
        : await post<Schemas["FinancialAccount"]>("treasury/accounts", {
            ...values,
            kind: "bank",
            bank: "Banco Modelo",
          });
    bankAccounts.set(name, id);
  }

  const groups = new Map<string, string>();
  const chartAccounts = new Map<string, Schemas["ChartAccount"]>();
  for (const branch of (await send<Schemas["Chart"]>("get", "chart")).groups)
    for (const account of branch.accounts)
      await send("put", `chart/accounts/${account.id}`, { ...account, code: null, name: "Fora do exemplo" });
  for (const { nature, group, account } of chart) {
    const kind = nature === "Receita" ? "revenue" : "expense";
    if (!groups.has(group))
      groups.set(group, (await post<Schemas["ChartGroup"]>("chart/groups", { nature: kind, name: group })).id);
    const [, code, name] = checkNotNull(/^(\S+) (.+)$/.exec(account), account);
    const values = { groupId: groups.get(group), code, name };
    chartAccounts.set(code, await post<Schemas["ChartAccount"]>("chart/accounts", values));
  }

  const parties = new Map<string, string>();
  for (const { party, nature } of titles)
    if (party !== "nenhum" && !parties.has(party)) {
      const roles = [nature === "A receber" ? "customer" : "supplier"];
      parties.set(party, (await post<Schemas["Party"]>("parties", { name: party, roles })).id);
    }

  // As parcelas de uma venda têm a mesma letra: B1, B2 e B3 são um lançamento só.
  const issued = new Map<string, { path: string; id: string }>();
  for (const first of titles.filter(({ key }) => /^[A-Z]1?$/.test(key))) {
    const plan = titles.filter(({ key }) => key[0] === first.key[0]);
    const cents = plan.reduce((sum, line) => sum + Number(amount(line.amount).replace(".", "")), 0);
    const { installments } = await post<Schemas["TitleRecord"]>(listOf(first.nature), {
      installments: plan.length,
      partyId: parties.get(first.party) ?? null,
      accountId: checkNotNull(chartAccounts.get(first.code), first.code).id,
      description: "Título " + first.key[0],
      competence: civil(first.competence),
      dueDate: civil(first.due),
      amount: (cents / 100).toFixed(2),
    });
    expect(installments.map((line) => [line.dueDate, line.amount])).toEqual(
      plan.map((line) => [civil(line.due), amount(line.amount)]),
    );
    plan.forEach(({ key }, at) => issued.set(key, { path: listOf(first.nature), id: installments[at].id }));
  }

  const settled = new Map<string, string>();
  for (const line of settlements) {
    const { path, id } = checkNotNull(issued.get(line.title), line.title);
    const date = civil(line.date);
    const [, reversed] = /^estorno da (\d+)$/.exec(line.what) ?? [];
    if (reversed) {
      await post(`${path}/${id}/settlements/${settled.get(reversed)}/reversal`, { date, reason: "Exemplo" });
      continue;
    }
    const { settlements: all } = await post<Schemas["TitleRecord"]>(`${path}/${id}/settlements`, {
      date,
      principal: amount(line.principal),
      interest: amount(line.interest),
      fine: amount(line.fine),
      discount: amount(line.discount),
      accountId: bankAccounts.get(line.account),
      method: "pix",
    });
    settled.set(
      line.number,
      checkNotNull(
        all.find((entry) => entry.date === date),
        line.number,
      ).id,
    );
  }

  for (const { key } of titles.filter(({ situation }) => situation.startsWith("Cancelado"))) {
    const { path, id } = checkNotNull(issued.get(key), key);
    const { title } = await send<Schemas["TitleRecord"]>("get", `${path}/${id}`);
    await send("post", `${path}/${id}/cancellation`, { reason: "Lançado em dobro", revision: title.revision });
  }
  // A internet é inativada depois de lançada, e continua nos relatórios.
  const internet = checkNotNull(chartAccounts.get("2.02"), "2.02");
  await send("put", `chart/accounts/${internet.id}`, { ...internet, active: false });

  const [transfer, back] = transfers;
  const { id } = await post<Schemas["Transfer"]>("treasury/transfers", {
    fromAccountId: bankAccounts.get(transfer.from),
    toAccountId: bankAccounts.get(transfer.to),
    date: civil(transfer.date),
    amount: amount(transfer.amount),
    description: "Exemplo",
  });
  await post(`treasury/transfers/${id}/reversal`, { date: civil(back.date) });
}
