import { act, cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { describe, expect, test, vi } from "vitest";
import { AppShell } from "../packages/app/src/AppShell";
import { todayIn } from "../packages/shared/src/format/dates";
import { checkNotNull } from "./support/checkNotNull";
import { refuse } from "./support/serverTexts";

const today = todayIn("America/Sao_Paulo");
const customer = { id: "p1", name: "Cliente Modelo", active: true };
const sales = { id: "a1", code: "1.1" as string | null, name: "Venda de produtos", usable: true };
const first = {
  id: "t1",
  installment: 1,
  installments: 3,
  party: customer as typeof customer | null,
  account: sales,
  description: "Venda parcelada",
  document: "NF 2001" as string | null,
  note: null as string | null,
  competence: "2026-11",
  dueDate: "2026-11-30",
  amount: "33.33",
  balance: "33.33",
  status: "open",
  overdue: true,
  cancellation: null as string | null,
  revision: 2,
};
type Title = typeof first;
const second = { ...first, id: "t2", installment: 2, dueDate: "2026-12-30", overdue: false };
const third = { ...second, id: "t3", installment: 3, dueDate: "2027-01-30", amount: "33.34", balance: "33.34" };
const lone: Title = {
  ...second,
  id: "t4",
  document: null,
  installment: 1,
  installments: 1,
  party: null,
  description: "Internet",
};
const settlement = {
  id: "s1",
  date: "2026-11-20",
  principal: "20.00",
  interest: "1.00",
  fine: "0.00",
  discount: "0.00",
  cash: "21.00",
  account: { id: "c1", name: "Banco Modelo", active: true },
  method: "pix",
  reversal: null as { date: string; reason: string } | null,
};
type Settlement = typeof settlement;
const page = {
  items: [first, second, lone],
  next: null as string | null,
  totals: { count: 3, amount: "100.00", balance: "80.00" },
};
const record = (title: Title = first, settlements: Settlement[] = []) => ({
  title,
  installments: [first, second, third].map((sibling) => (sibling.id === title.id ? title : sibling)),
  settlements,
});
const partly = record({ ...first, balance: "13.33" }, [settlement]);

const parties = { items: [customer, { ...customer, id: "p2", name: "Cliente Novo" }], next: null as string | null };
const group = { active: true, code: null, revision: 1 };
const account = { active: true, revision: 1 };
const chart = {
  groups: [
    {
      group: { ...group, id: "g1", name: "Receitas", nature: "revenue" },
      accounts: [{ ...account, id: "a1", code: "1.1", name: "Venda de produtos" }],
    },
    {
      group: { ...group, id: "g2", name: "Despesas", nature: "expense" },
      accounts: [{ ...account, id: "a2", code: null, name: "Internet" }],
    },
  ],
};
const banks = { items: [{ id: "c1", name: "Banco Modelo", active: true, balance: null, opening: null }], total: null };

const PAY = "?page=payables";
const RECEIVE = "?page=receivables";
const RECORD = RECEIVE + "&titleId=t1";
const READS = ["payables.open", "receivables.open"];
const OTHERS = ["parties.open", "chart.open", "treasury.open"];
const WRITES = ["payables.write", "receivables.write"];
const ALL = [...READS, ...OTHERS, ...WRITES, "payables.settle", "receivables.settle"];

type Call = { path: string; method: string; body?: Record<string, unknown> };
type Answer = (call: Call) => unknown;

/** O que a demonstração responde a cada caminho. */
function answerOf({ path, method }: Call) {
  if (path.startsWith("parties")) return parties;
  if (path === "chart") return chart;
  if (path === "treasury/accounts") return banks;
  return method === "GET" && /^\w+(\?|$)/.test(path) ? page : record();
}

/** O sistema aberto em [address] para quem pode [actions]. O que [answer] não responde, a demonstração responde. */
async function open(address = PAY, answer: Answer = () => undefined, actions = ALL) {
  window.history.replaceState(null, "", "/" + address);
  const calls: Call[] = [];
  vi.stubGlobal(
    "fetch",
    vi.fn(async (url: string, init?: RequestInit) => {
      const company = { id: "Matriz", name: "Matriz", groupName: "Grupo", timeZone: "America/Sao_Paulo", actions };
      if (url === "/api/me/context") return Response.json({ accountId: "a", companies: [company] });
      const body = init?.body ? (JSON.parse(String(init.body)) as Record<string, unknown>) : undefined;
      const call = { path: url.replace(/^\/api\/companies\/\w+\//, ""), method: init?.method ?? "GET", body };
      calls.push(call);
      const answered = await answer(call);
      if (answered instanceof Response) return answered;
      return Response.json(answered ?? answerOf(call));
    }),
  );
  render(<AppShell token={async () => "jwt"} logout={() => undefined} />);
  const name = address.startsWith(PAY) ? "Contas a pagar" : "Contas a receber";
  await screen.findByRole("heading", { level: 1, name });
  return {
    sent: () => calls.filter(({ method }) => method !== "GET"),
    read: (start: string) => calls.filter(({ method, path }) => method === "GET" && path.startsWith(start)),
  };
}

/** Só os envios: as leituras seguem com a demonstração. */
const onSend =
  (answer: Answer): Answer =>
  (call) =>
    call.method === "GET" ? undefined : answer(call);

/** O servidor grava o primeiro envio, mas a resposta se perde; o reenvio é confirmado. */
function lostAnswer(): Answer {
  let lost = false;
  return onSend(() => {
    if (lost) return undefined;
    lost = true;
    throw new TypeError("Failed to fetch");
  });
}

const click = async (name: string | RegExp) => {
  const target = await screen.findByRole("button", { name });
  await act(async () => void fireEvent.click(target));
};
const confirm = async (name: string) => {
  await click(name);
  const button = within(screen.getByRole("dialog")).getByRole("button", { name });
  await act(async () => {
    fireEvent.click(button);
    fireEvent.click(button);
  });
};
const follow = async (name: string) => {
  const link = await screen.findByRole("link", { name });
  await act(async () => void fireEvent.click(link));
};
/** O campo pelo nome inteiro, com ou sem o parêntese que o segue. */
const field = (label: string) =>
  screen.findByLabelText<HTMLInputElement & HTMLSelectElement>(new RegExp(`^${label}( \\(|$)`));
const type = async (label: string, value: string) => fireEvent.change(await field(label), { target: { value } });
const fill = async (values: Record<string, string>) => {
  for (const [label, value] of Object.entries(values)) await type(label, value);
};
const options = async (label: string) => [...(await field(label)).options].map(({ text }) => text);
const plain = (text: string | null | undefined) => (text ?? "").replace(/\s/g, " ");
const rows = async (name: string) =>
  within(await screen.findByRole("region", { name }))
    .getAllByRole("row")
    .slice(1)
    .map((row) =>
      within(row)
        .getAllByRole("cell")
        .map((cell) => plain(cell.textContent)),
    );
const details = () =>
  Object.fromEntries(
    screen.getAllByRole("term").map((term) => [term.textContent, plain(term.nextElementSibling?.textContent)]),
  );
async function refusedAt(label: string, message: string) {
  await screen.findByText(message);
  const refused = await field(label);
  expect(document.activeElement).toBe(refused);
  expect(refused.getAttribute("aria-describedby")).toContain(screen.getByText(message).id);
}
const KEY = expect.stringMatching(/^[a-f0-9-]{36}$/);

describe("lista", () => {
  test.each([
    [PAY, "payables", "Parceiro"],
    [RECEIVE, "receivables", "Cliente"],
  ])("abre nos títulos em aberto, com os totais do filtro: %s", async (address, path, party) => {
    const { read } = await open(address);
    expect(await rows("Lista de títulos")).toEqual([
      ["30/11/2026", "Venda parceladaNF 2001", "Cliente Modelo", "1 de 3", "Vencido", "R$ 33,33", "R$ 33,33"],
      ["30/12/2026", "Venda parceladaNF 2001", "Cliente Modelo", "2 de 3", "Em aberto", "R$ 33,33", "R$ 33,33"],
      ["30/12/2026", "Internet", "Não informado", "Única", "Em aberto", "R$ 33,33", "R$ 33,33"],
    ]);
    expect(screen.getAllByRole("columnheader")[2].textContent).toBe(party);
    expect(details()).toMatchObject({ Títulos: "3", "Valor total": "R$ 100,00", "Saldo em aberto": "R$ 80,00" });
    expect((await field("Situação")).selectedOptions[0].text).toBe("Em aberto");
    expect(read(path).map((call) => call.path)).toEqual([path + "?status=open"]);
  });

  test("o cancelado continua com o valor, mas sem saldo", async () => {
    const gone = { ...first, status: "cancelled", overdue: false, cancellation: "Lançado em dobro" };
    await open(PAY, ({ path }) => (path.startsWith("payables") ? { ...page, items: [gone] } : undefined));
    expect((await rows("Lista de títulos"))[0].slice(-3)).toEqual(["Cancelado", "R$ 33,33", "Nenhum"]);
  });

  test("o vencido é dito por texto, e não só pela cor", async () => {
    await open();
    const cells = (await rows("Lista de títulos")).map((row) => row[4]);
    expect(cells).toEqual(["Vencido", "Em aberto", "Em aberto"]);
    expect(screen.getByRole("cell", { name: "Vencido" }).className).toContain("overdue");
  });

  test("os filtros vão ao servidor e continuam quando se volta da ficha", async () => {
    const { read } = await open(RECEIVE);
    await rows("Lista de títulos");
    await screen.findByRole("option", { name: "Cliente Novo" });
    await screen.findByRole("option", { name: "1.1 · Receitas · Venda de produtos" });
    await fill({
      "Buscar por descrição ou documento": "nf",
      Situação: "overdue",
      "Vence de": "2026-11-01",
      "Vence até": "2026-11-30",
      Cliente: "p2",
      "Conta do plano": "a1",
    });
    const asked = "receivables?search=nf&status=open&overdue=true&from=2026-11-01&until=2026-11-30&party=p2&account=a1";
    await waitFor(() => expect(read("receivables").at(-1)?.path).toBe(asked));
    await act(async () => void fireEvent.click((await screen.findAllByRole("link", { name: "Venda parcelada" }))[0]));
    await follow("Voltar à lista");
    expect((await field("Situação")).value).toBe("overdue");
    await waitFor(async () => expect((await field("Cliente")).selectedOptions[0].text).toBe("Cliente Novo"));
    expect(read("receivables").at(-1)?.path).toBe(asked);
  });

  test("quem não está entre os primeiros parceiros é achado pela busca do filtro, e o escolhido não some", async () => {
    const found = { items: [{ ...customer, id: "p9", name: "Cliente Raro" }], next: null };
    const { read } = await open(RECEIVE, ({ path }) => {
      if (!path.startsWith("parties")) return undefined;
      return path.includes("search=raro") ? found : { ...parties, next: "x" };
    });
    await type("Buscar cliente", "raro");
    await screen.findByRole("option", { name: "Cliente Raro" });
    await type("Cliente", "p9");
    await type("Buscar cliente", "");
    await screen.findByRole("option", { name: "Cliente Modelo" });
    expect((await field("Cliente")).selectedOptions[0].text).toBe("Cliente Raro");
    await waitFor(() => expect(read("receivables").at(-1)?.path).toBe("receivables?status=open&party=p9"));
  });

  test("a busca de parceiro recusada diz o motivo junto dela", async () => {
    await open(RECEIVE, ({ path }) => {
      if (!path.startsWith("parties")) return undefined;
      return path.includes("search=") ? refuse(400, "Busque com até 100 caracteres.") : { ...parties, next: "x" };
    });
    await type("Buscar cliente", "longa");
    expect(await screen.findByText("Busque com até 100 caracteres.")).toBeTruthy();
    expect((await screen.findByLabelText(/^Buscar cliente/)).getAttribute("aria-invalid")).toBe("true");
  });

  test("sem consultar Parceiros nem o Plano de contas, a lista fica sem os filtros deles", async () => {
    const { read } = await open(PAY, undefined, READS);
    await rows("Lista de títulos");
    expect(screen.queryByLabelText("Parceiro")).toBeNull();
    expect(screen.queryByLabelText("Conta do plano")).toBeNull();
    expect([...read("parties"), ...read("chart")]).toEqual([]);
  });

  test("com filtro que não acha nada, limpar volta aos títulos em aberto", async () => {
    const empty = { items: [], next: null, totals: { count: 0, amount: "0.00", balance: "0.00" } };
    const { read } = await open(PAY, ({ path }) => (path === "payables?status=settled" ? empty : undefined));
    await rows("Lista de títulos");
    await type("Situação", "settled");
    expect(await screen.findByText("Nenhum título encontrado com estes filtros.")).toBeTruthy();
    expect(screen.queryByText("Valor total")).toBeNull();
    await click("Limpar filtros");
    expect(await rows("Lista de títulos")).toHaveLength(3);
    expect((await field("Situação")).selectedOptions[0].text).toBe("Em aberto");
    expect(document.activeElement).toBe(await field("Buscar por descrição ou documento"));
    expect(read("payables").at(-1)?.path).toBe("payables?status=open");
  });

  test.each([
    [PAY, ALL, "Nenhuma conta a pagar em aberto. Use “Lançar conta a pagar” para incluir uma."],
    [RECEIVE, ALL, "Nenhuma conta a receber em aberto. Use “Lançar conta a receber” para incluir uma."],
    [RECEIVE, READS, "Nenhuma conta a receber em aberto."],
  ])("sem nenhum título em aberto, a tela diz isso: %s", async (address, actions, text) => {
    const empty = { items: [], next: null, totals: { count: 0, amount: "0.00", balance: "0.00" } };
    await open(address, ({ path }) => (/^(pay|receiv)ables/.test(path) ? empty : undefined), actions);
    await waitFor(() => expect(screen.getByRole("status").textContent).toBe(text));
  });

  test("a leitura que falha diz isso, sem total nenhum, e tenta de novo", async () => {
    let up = false;
    await open(PAY, ({ path }) => (path.startsWith("payables") && !up ? refuse(500) : undefined));
    expect((await screen.findByRole("alert")).textContent).toContain("Lista de títulos indisponível.");
    expect(screen.queryByText("Valor total")).toBeNull();
    up = true;
    await click("Tentar novamente");
    expect(await rows("Lista de títulos")).toHaveLength(3);
  });

  test("a segunda página continua as linhas, e os totais são os de todo o filtro", async () => {
    const { read } = await open(PAY, ({ path }) => {
      if (path === "payables?status=open") return { ...page, items: [first, second], next: "c1" };
      return path === "payables?status=open&after=c1" ? { ...page, items: [lone] } : undefined;
    });
    expect(await rows("Lista de títulos")).toHaveLength(2);
    const totals = { Títulos: "3", "Valor total": "R$ 100,00", "Saldo em aberto": "R$ 80,00" };
    expect(details()).toMatchObject(totals);
    await click("Mostrar mais");
    await screen.findByRole("link", { name: "Internet" });
    expect((await rows("Lista de títulos")).map(([, description]) => description)).toEqual([
      "Venda parceladaNF 2001",
      "Venda parceladaNF 2001",
      "Internet",
    ]);
    expect(details()).toMatchObject(totals);
    expect(screen.queryByRole("button", { name: "Mostrar mais" })).toBeNull();
    expect(read("payables").map(({ path }) => path)).toEqual(["payables?status=open", "payables?status=open&after=c1"]);
  });

  /** Lê de novo o filtro que diz [message]. */
  const retry = async (message: string) => {
    const alert = checkNotNull((await screen.findByText(message)).closest<HTMLElement>("[role=alert]"), message);
    await act(async () => void fireEvent.click(within(alert).getByRole("button", { name: "Tentar novamente" })));
    await waitFor(() => expect(screen.queryByText(message)).toBeNull());
    expect(document.activeElement).toBe(await field("Buscar por descrição ou documento"));
  };

  test("os filtros de parceiro e de conta que não carregam dizem isso, cada um com nova tentativa", async () => {
    let up = false;
    await open(RECEIVE, ({ path }) => (/^(parties|chart)/.test(path) && !up ? refuse(503) : undefined));
    expect(await rows("Lista de títulos")).toHaveLength(3);
    await screen.findByText("Plano de contas indisponível.");
    up = true;
    await retry("Lista de parceiros indisponível.");
    expect(await options("Cliente")).toContain("Cliente Modelo");
    await retry("Plano de contas indisponível.");
    expect(await options("Conta do plano")).toContain("1.1 · Receitas · Venda de produtos");
  });

  test("o parceiro e a conta escolhidos continuam à vista quando a leitura falha, e depois de tentar de novo", async () => {
    let up = true;
    const { read } = await open(RECEIVE, ({ path }) =>
      /^(parties|chart)/.test(path) && !up ? refuse(503) : undefined,
    );
    const chosen = async (label: string) => (await field(label)).selectedOptions[0].text;
    const asked = () => read("receivables?").at(-1)?.path;
    await screen.findByRole("option", { name: "Cliente Modelo" });
    await screen.findByRole("option", { name: "1.1 · Receitas · Venda de produtos" });
    await fill({ Cliente: "p1", "Conta do plano": "a1" });
    await waitFor(() => expect(asked()).toBe("receivables?status=open&party=p1&account=a1"));
    up = false;
    await follow("Internet");
    await follow("Voltar à lista");
    await screen.findByText("Plano de contas indisponível.");
    expect(await chosen("Cliente")).toBe("Cliente Modelo");
    expect(await chosen("Conta do plano")).toBe("1.1 · Receitas · Venda de produtos");
    up = true;
    await retry("Plano de contas indisponível.");
    expect(await chosen("Conta do plano")).toBe("1.1 · Receitas · Venda de produtos");
    expect(asked()).toBe("receivables?status=open&party=p1&account=a1");
    // Desfaz com os parceiros ainda fora do ar.
    await type("Cliente", "");
    await waitFor(() => expect(asked()).toBe("receivables?status=open&account=a1"));
    expect(await chosen("Cliente")).toBe("Todos");
  });

  test("os filtros oferecem também o parceiro e a conta inativos, marcados; o lançamento, não", async () => {
    const gone = { ...customer, id: "p3", name: "Cliente Antigo", active: false };
    const [revenue, expense] = chart.groups;
    const closed = { ...account, id: "a3", code: null, name: "Venda antiga", active: false };
    const groups = [{ ...revenue, accounts: [...revenue.accounts, closed] }, expense];
    const { read } = await open(RECEIVE, ({ path }) => {
      if (path === "chart") return { groups };
      if (!path.startsWith("parties")) return undefined;
      return path.includes("active=true") ? undefined : { ...parties, items: [...parties.items, gone] };
    });
    await screen.findByRole("option", { name: "Cliente Antigo (inativo)" });
    await screen.findByRole("option", { name: "Receitas · Venda antiga (inativa)" });
    await fill({ Cliente: "p3", "Conta do plano": "a3" });
    await waitFor(() => expect(read("receivables").at(-1)?.path).toBe("receivables?status=open&party=p3&account=a3"));
    await click("Lançar conta a receber");
    await screen.findByRole("option", { name: "Cliente Modelo" });
    await screen.findByRole("option", { name: "1.1 · Receitas · Venda de produtos" });
    expect(screen.queryByRole("option", { name: /inativ/ })).toBeNull();
  });

  test.each([
    "A data inicial não pode ser posterior à data final.",
    "Informe um vencimento entre 2000 e 2100.",
    // O ano de cinco dígitos, que o navegador aceita e o servidor não lê como data.
    "Dados inválidos.",
  ])("o período recusado marca as datas, e não a busca: %s", async (text) => {
    await open(PAY, ({ path }) => (path.includes("from=") ? refuse(400, text) : undefined));
    await rows("Lista de títulos");
    await type("Vence de", "2026-12-31");
    expect(await screen.findByText(text)).toBeTruthy();
    expect((await field("Vence de")).getAttribute("aria-invalid")).toBe("true");
    expect((await field("Vence até")).getAttribute("aria-invalid")).toBe("true");
    expect((await field("Buscar por descrição ou documento")).getAttribute("aria-invalid")).toBe("false");
    expect(screen.queryByText("Nenhum título encontrado com estes filtros.")).toBeNull();
  });

  test("a busca recusada marca a busca, e não as datas", async () => {
    const text = "Busque com até 100 caracteres.";
    await open(PAY, ({ path }) => (path.startsWith("payables?search=") ? refuse(400, text) : undefined));
    await rows("Lista de títulos");
    await type("Buscar por descrição ou documento", "longa");
    expect(await screen.findByText(text)).toBeTruthy();
    expect((await field("Buscar por descrição ou documento")).getAttribute("aria-invalid")).toBe("true");
    expect((await field("Vence de")).getAttribute("aria-invalid")).toBe("false");
  });
});

describe("lançamento", () => {
  const plan = {
    Descrição: "Venda nova",
    Valor: "100,00",
    "Primeiro vencimento": "2027-01-31",
    Parcelas: "3",
    "Conta do plano": "a1",
  };
  /** As opções chegam depois do formulário: espera as duas listas. */
  const ready = async () => {
    await screen.findByRole("option", { name: "Cliente Modelo" });
    await waitFor(async () => expect((await options("Conta do plano")).length).toBeGreaterThan(1));
  };

  test("a prévia mostra cada parcela com a data e o valor", async () => {
    await open(RECEIVE + "&form=title");
    await ready();
    await fill(plan);
    expect(await rows("Prévia das parcelas")).toEqual([
      ["1 de 3", "31/01/2027", "R$ 33,33"],
      ["2 de 3", "28/02/2027", "R$ 33,33"],
      ["3 de 3", "31/03/2027", "R$ 33,34"],
    ]);
    await type("Parcelas", "1");
    expect(screen.queryByRole("region", { name: "Prévia das parcelas" })).toBeNull();
  });

  test("dois cliques lançam uma vez, e a tela vai para a ficha da primeira parcela", async () => {
    const { sent } = await open(RECEIVE);
    await click("Lançar conta a receber");
    expect(window.location.search).toBe(RECEIVE + "&form=title");
    expect(screen.getByText("Nova conta a receber")).toBeTruthy();
    await ready();
    expect((await field("Competência")).value).toBe(today.slice(0, 7));
    expect((await field("Parcelas")).value).toBe("1");
    await fill({ ...plan, Cliente: "p1", Documento: " ", Competência: "2027-01" });
    const button = screen.getByRole("button", { name: "Lançar" });
    await act(async () => {
      fireEvent.click(button);
      fireEvent.click(button);
    });
    expect(document.activeElement).toBe(await screen.findByText("3 parcelas lançadas."));
    expect(window.location.search).toBe(RECORD);
    expect(sent()).toEqual([
      {
        path: "receivables",
        method: "POST",
        body: {
          requestId: KEY,
          installments: 3,
          partyId: "p1",
          accountId: "a1",
          description: "Venda nova",
          document: null,
          note: null,
          competence: "2027-01",
          dueDate: "2027-01-31",
          amount: "100.00",
        },
      },
    ]);
    await follow("Voltar à lista");
    expect(screen.queryByText("3 parcelas lançadas.")).toBeNull();
  });

  test("a pagar aceita sem parceiro, e a receber exige um cliente", async () => {
    const paid = await open(PAY + "&form=title");
    await ready();
    expect(await options("Conta do plano")).toEqual(["Selecione", "Despesas · Internet"]);
    await fill({ ...plan, "Conta do plano": "a2" });
    await click("Lançar");
    await screen.findByText("3 parcelas lançadas.");
    expect(paid.sent()[0].body?.partyId).toBeNull();
    expect(paid.read("parties").map(({ path }) => new URLSearchParams(path.split("?")[1]).get("role"))).toEqual([
      "supplier",
      "employee",
    ]);
  });

  test("a receber não vai sem cliente", async () => {
    const { sent, read } = await open(RECEIVE + "&form=title");
    await ready();
    await fill(plan);
    await click("Lançar");
    await refusedAt("Cliente", "Cliente: escolha uma opção.");
    expect(sent()).toEqual([]);
    expect(read("parties").map(({ path }) => path)).toEqual(["parties?role=customer&active=true"]);
  });

  test("quem não está entre os primeiros 100 é achado pela busca, e o que já foi digitado continua", async () => {
    const found = { items: [{ ...customer, id: "p9", name: "Cliente Raro" }], next: null };
    const { sent } = await open(RECEIVE + "&form=title", ({ path }) => {
      if (!path.startsWith("parties")) return undefined;
      return path.includes("search=raro") ? found : { ...parties, next: "x" };
    });
    await ready();
    expect(screen.getByText("Há mais além destes. Busque pelo nome.")).toBeTruthy();
    await fill(plan);
    await type("Buscar cliente", "raro");
    await screen.findByRole("option", { name: "Cliente Raro" });
    await type("Cliente", "p9");
    await click("Lançar");
    await screen.findByText("3 parcelas lançadas.");
    expect(sent()[0].body).toMatchObject({ partyId: "p9", description: "Venda nova" });
  });

  test("a busca recusada diz o motivo junto dela, sem oferecer tentar de novo, e o formulário continua", async () => {
    await open(RECEIVE + "&form=title", ({ path }) =>
      path.includes("search=") ? refuse(400, "Busque com até 100 caracteres.") : undefined,
    );
    await ready();
    await fill(plan);
    await type("Buscar cliente", "longa");
    expect(await screen.findByText("Busque com até 100 caracteres.")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Tentar novamente" })).toBeNull();
    expect((await field("Descrição")).value).toBe("Venda nova");
  });

  test("os cadastros fora do ar são ditos, e tentar de novo não apaga o que foi digitado", async () => {
    let up = false;
    await open(RECEIVE + "&form=title", ({ path }) => (up || path.includes("ables") ? undefined : refuse(500)));
    await fill({ Descrição: "Venda nova" });
    expect(await screen.findByText("Lista de parceiros indisponível.")).toBeTruthy();
    expect(await screen.findByText("Plano de contas indisponível.")).toBeTruthy();
    up = true;
    for (const button of screen.getAllByRole("button", { name: "Tentar novamente" }))
      await act(async () => void fireEvent.click(button));
    await ready();
    expect(screen.queryByText(/indisponível/)).toBeNull();
    expect((await field("Descrição")).value).toBe("Venda nova");
  });

  test("sem conta da natureza no plano, o formulário diz o que falta", async () => {
    await open(RECEIVE + "&form=title", ({ path }) => (path === "chart" ? { groups: [] } : undefined));
    expect(await screen.findByText("Não há conta de receita ativa no Plano de contas.")).toBeTruthy();
  });

  test.each([
    ["Parceiros", ["chart.open"]],
    ["o Plano de contas", ["parties.open"]],
    ["Parceiros e o Plano de contas", []],
  ])(
    "sem consultar Parceiros ou o Plano de contas, a tela diz o que pedir ao administrador: %s",
    async (names, has) => {
      await open(PAY + "&form=title", undefined, [...READS, ...WRITES, ...has]);
      const text = `Para lançar, você precisa consultar também ${names}. Fale com o administrador.`;
      expect(await screen.findByText(text)).toBeTruthy();
      expect(document.querySelector(".entry-form")).toBeNull();
      await click("Voltar");
      expect(window.location.search).toBe(PAY);
    },
  );

  test.each([
    ["Informe uma descrição de até 160 caracteres.", "Descrição"],
    ["Informe um documento de até 60 caracteres.", "Documento"],
    ["Informe uma observação de até 500 caracteres.", "Observação"],
    ["Informe um valor maior que zero, com até duas casas decimais.", "Valor"],
    ["O valor não alcança um centavo por parcela.", "Valor"],
    ["Informe de 1 a 60 parcelas.", "Parcelas"],
    ["Informe ao menos uma parcela.", "Parcelas"],
    ["Uma parcela não vence antes da primeira.", "Parcelas"],
    ["Informe uma competência entre 2000 e 2100.", "Competência"],
    ["Informe um vencimento entre 2000 e 2100.", "Primeiro vencimento"],
    ["Escolha um cliente.", "Cliente"],
    ["Escolha um parceiro ativo.", "Cliente"],
    ["Escolha uma conta ativa do plano.", "Conta do plano"],
    ["Escolha uma conta de receita.", "Conta do plano"],
  ])('a recusa "%s" aparece no campo %s', async (message, label) => {
    await open(
      RECEIVE + "&form=title",
      onSend(() => refuse(400, message)),
    );
    await ready();
    await fill({ ...plan, Cliente: "p1" });
    await click("Lançar");
    await refusedAt(label, message);
    expect((await field("Valor")).value).toBe("100,00");
  });

  test("a resposta perdida se confirma no reenvio, também depois de sair e voltar", async () => {
    const { sent } = await open(RECEIVE + "&form=title", lostAnswer());
    await ready();
    await fill({ ...plan, Cliente: "p1" });
    await click("Lançar");
    expect(await screen.findByText(/Resultado pendente/)).toBeTruthy();
    await click("Cancelar");
    await rows("Lista de títulos");
    await click("Lançar conta a receber");
    expect((await field("Descrição")).value).toBe("Venda nova");
    await click("Reenviar");
    expect(await screen.findByText("3 parcelas lançadas.")).toBeTruthy();
    const [before, after] = sent();
    expect(after).toEqual(before);
  });
});

describe("lançamento já gravado", () => {
  test("o reenvio que encontra um título já mudado leva à lista para conferir, e não a lançar de novo", async () => {
    let posts = 0;
    const { sent, read } = await open(
      PAY + "&form=title",
      onSend(() => {
        if (++posts === 1) throw new TypeError("Failed to fetch");
        return refuse(409, "Este cadastro mudou; recarregue antes de salvar.");
      }),
    );
    await waitFor(async () => expect(await options("Conta do plano")).toHaveLength(2));
    await fill({
      Descrição: "Compra nova",
      Valor: "10,00",
      "Primeiro vencimento": "2027-01-31",
      "Conta do plano": "a2",
    });
    await click("Lançar");
    await screen.findByText(/Resultado pendente/);
    await click("Reenviar");
    const notice = await screen.findByText(/^Este lançamento já tinha sido gravado/);
    expect(notice.textContent).toBe(
      "Este lançamento já tinha sido gravado, e algum título dele mudou depois. " +
        "Confira na lista, que agora mostra também os cancelados, antes de lançar de novo.",
    );
    expect(document.activeElement).toBe(notice);
    expect(notice.getAttribute("role")).toBe("alert");
    expect(screen.queryByText(/recarregue|Operação recusada/)).toBeNull();
    expect(window.location.search).toBe(PAY);
    // Todas as situações: o título pode ter sido cancelado.
    expect((await field("Situação")).selectedOptions[0].text).toBe("Todos");
    await waitFor(() => expect(read("payables").at(-1)?.path).toBe("payables"));
    const [before, after] = sent();
    expect(after).toEqual(before);
    // O envio terminou: o formulário aberto de novo começa vazio.
    await click("Lançar conta a pagar");
    expect((await field("Descrição")).value).toBe("");
    expect(screen.queryByText(/já tinha sido gravado/)).toBeNull();
  });
});

describe("ficha", () => {
  test("mostra as parcelas irmãs e leva a cada uma", async () => {
    const { read } = await open(RECORD, ({ path }) => (path === "receivables/t2" ? record(second) : undefined));
    expect(await screen.findByRole("heading", { name: "Venda parcelada" })).toBeTruthy();
    expect(details()).toMatchObject({
      Situação: "Vencido",
      Vencimento: "30/11/2026",
      Valor: "R$ 33,33",
      Saldo: "R$ 33,33",
      Cliente: "Cliente Modelo",
      "Conta do plano": "1.1 · Venda de produtos",
      Parcela: "1 de 3",
      Competência: "11/2026",
      Documento: "NF 2001",
    });
    expect(await rows("Parcelas")).toEqual([
      ["1 de 3 (esta)", "30/11/2026", "Vencido", "R$ 33,33", "R$ 33,33"],
      ["2 de 3", "30/12/2026", "Em aberto", "R$ 33,33", "R$ 33,33"],
      ["3 de 3", "30/01/2027", "Em aberto", "R$ 33,34", "R$ 33,34"],
    ]);
    await follow("2 de 3");
    expect(window.location.search).toBe(RECEIVE + "&titleId=t2");
    await waitFor(() => expect(details()).toMatchObject({ Parcela: "2 de 3", Vencimento: "30/12/2026" }));
    expect(read("receivables/").map(({ path }) => path)).toEqual(["receivables/t1", "receivables/t2"]);
  });

  test("o título único não tem lista de parcelas", async () => {
    await open(PAY + "&titleId=t4", ({ path }) => (path === "payables/t4" ? { ...record(lone) } : undefined));
    await screen.findByRole("heading", { name: "Internet" });
    expect(screen.queryByRole("region")).toBeNull();
    expect(details()).toMatchObject({ Parcela: "Única", Parceiro: "Não informado" });
  });

  test("a conta e o parceiro inativos continuam escolhidos na edição", async () => {
    const stale: Title = {
      ...first,
      party: { id: "p0", name: "Cliente Antigo", active: false },
      account: { id: "a0", code: null, name: "Conta Antiga", usable: false },
    };
    const { sent } = await open(RECORD, ({ path, method }) =>
      path === "receivables/t1" && method === "GET" ? record(stale) : undefined,
    );
    await click("Editar título");
    expect(window.location.search).toBe(RECORD + "&form=title");
    await screen.findByRole("option", { name: "Cliente Modelo" });
    expect((await field("Cliente")).selectedOptions[0].text).toBe("Cliente Antigo (inativo)");
    expect((await field("Conta do plano")).selectedOptions[0].text).toBe("Conta Antiga (inativa)");
    expect(screen.queryByLabelText("Parcelas")).toBeNull();
    await fill({ Descrição: "Venda corrigida", Vencimento: "2026-12-05" });
    await click("Salvar alterações");
    expect(document.activeElement).toBe(await screen.findByText("Alterações salvas."));
    expect(window.location.search).toBe(RECORD);
    expect(sent()).toEqual([
      {
        path: "receivables/t1",
        method: "PUT",
        body: {
          partyId: "p0",
          accountId: "a0",
          description: "Venda corrigida",
          document: "NF 2001",
          note: null,
          competence: "2026-11",
          dueDate: "2026-12-05",
          amount: "33.33",
          revision: 2,
        },
      },
    ]);
  });

  test("o valor não se edita com liquidação de pé, e a tela diz por quê", async () => {
    const { sent } = await open(RECORD, ({ path }) => (path === "receivables/t1" ? partly : undefined));
    expect(
      await screen.findByText("Para mudar o valor ou cancelar o título, estorne antes as liquidações."),
    ).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Cancelar título" })).toBeNull();
    await click("Editar título");
    const why = await screen.findByText(/não muda enquanto houver liquidação/);
    expect(plain(why.textContent)).toBe(
      "O valor, R$ 33,33, não muda enquanto houver liquidação. Para mudá-lo, estorne antes as liquidações.",
    );
    expect(screen.queryByLabelText("Valor")).toBeNull();
    await screen.findByRole("option", { name: "Cliente Modelo" });
    await type("Descrição", "Outra");
    await click("Salvar alterações");
    await screen.findByText("Alterações salvas.");
    expect(sent()[0].body).toMatchObject({ amount: "33.33", description: "Outra" });
  });

  test("a edição de quem leu outra revisão oferece recarregar", async () => {
    let changed = false;
    await open(RECORD + "&form=title", ({ path, method }) => {
      if (method !== "GET") return refuse(409, "Este cadastro mudou; recarregue antes de salvar.");
      return path === "receivables/t1" && changed ? record({ ...first, description: "Já mudado" }) : undefined;
    });
    await screen.findByRole("option", { name: "Cliente Modelo" });
    await screen.findByRole("option", { name: /Venda de produtos$/ });
    await type("Descrição", "Minha");
    await click("Salvar alterações");
    await screen.findByText(/Este cadastro mudou/);
    changed = true;
    await click("Recarregar cadastro");
    await click("Recarregar e descartar");
    await waitFor(async () => expect((await field("Descrição")).value).toBe("Já mudado"));
  });

  test("cancelar pede o motivo e diz o efeito", async () => {
    let cancelled = false;
    const gone = record({ ...first, status: "cancelled", overdue: false, cancellation: "Lançado em dobro" });
    const { sent } = await open(RECORD, ({ path, method }) => {
      if (method === "POST") cancelled = true;
      return path.startsWith("receivables/t1") && cancelled ? gone : undefined;
    });
    await click("Cancelar título");
    expect(window.location.search).toBe(RECORD + "&form=cancellation");
    expect(await screen.findByRole("button", { name: "Voltar" })).toBeTruthy();
    await type("Motivo", "Lançado em dobro");
    await click("Cancelar título");
    const dialog = screen.getByRole("dialog");
    expect(dialog.textContent).toContain("As outras parcelas não mudam. O cancelamento não se desfaz.");
    await act(async () => void fireEvent.click(within(dialog).getByRole("button", { name: "Cancelar título" })));
    expect(document.activeElement).toBe(await screen.findByText("Título cancelado."));
    expect(sent()).toEqual([
      { path: "receivables/t1/cancellation", method: "POST", body: { reason: "Lançado em dobro", revision: 2 } },
    ]);
    await waitFor(() =>
      expect(details()).toMatchObject({
        Situação: "Cancelado",
        Saldo: "Nenhum",
        "Motivo do cancelamento": "Lançado em dobro",
      }),
    );
    expect((await rows("Parcelas"))[0]).toEqual(["1 de 3 (esta)", "30/11/2026", "Cancelado", "R$ 33,33", "Nenhum"]);
    expect(screen.queryByRole("button", { name: /Editar|Liquidar|Cancelar/ })).toBeNull();
  });

  test("a liquidação sem resposta é reenviada mesmo depois de o título ser cancelado, e a nova não sugere o saldo", async () => {
    const lost = await open(RECORD + "&form=settlement", lostAnswer());
    await waitFor(async () => expect((await options("Conta")).length).toBeGreaterThan(1));
    await fill({ Conta: "c1", "Meio de pagamento": "pix" });
    await click("Liquidar");
    await screen.findByText(/Resultado pendente/);
    // Enquanto isso, outra pessoa a estornou e cancelou o título.
    const gone = record({ ...first, status: "cancelled", overdue: false, cancellation: "Lançado em dobro" });
    const cancelled: Answer = ({ path }) => (path.startsWith("receivables/t1") ? gone : undefined);
    cleanup();
    const again = await open(RECORD + "&form=settlement", cancelled);
    await click("Reenviar");
    expect(await screen.findByText("Liquidação registrada.")).toBeTruthy();
    expect(again.sent()).toEqual(lost.sent());
    cleanup();
    await open(RECORD + "&form=settlement", cancelled);
    expect((await field("Principal")).value).toBe("");
    expect(screen.queryByText(/^Saldo do título/)).toBeNull();
  });

  test("o endereço da edição de um título cancelado mostra a ficha", async () => {
    const gone = record({ ...first, status: "cancelled", overdue: false, cancellation: "Lançado em dobro" });
    await open(RECORD + "&form=title", ({ path }) => (path === "receivables/t1" ? gone : undefined));
    expect(await screen.findByRole("heading", { name: "Venda parcelada" })).toBeTruthy();
    expect(document.querySelector(".entry-form")).toBeNull();
  });

  test("quem só consulta vê a ficha sem comando, e o endereço do formulário não o abre", async () => {
    for (const form of [
      "",
      "&form=title",
      "&form=settlement",
      "&form=cancellation",
      "&form=reversal&settlementId=s1",
    ]) {
      await open(RECORD + form, ({ path }) => (path === "receivables/t1" ? partly : undefined), READS);
      await screen.findAllByRole("heading", { name: "Venda parcelada" });
      expect(document.querySelector(".entry-form")).toBeNull();
      expect(within(screen.getAllByRole("main")[0]).queryByRole("button")).toBeNull();
      document.body.replaceChildren();
    }
  });

  test("o título que não existe diz isso e volta à lista; o que falhou tenta de novo", async () => {
    let status = 404;
    await open(RECORD, ({ path }) => {
      if (path !== "receivables/t1" || status === 200) return undefined;
      return status === 404 ? refuse(404, "Título não encontrado.") : refuse(status);
    });
    expect((await screen.findByRole("alert")).textContent).toContain("Título não encontrado.");
    status = 500;
    await click("Tentar novamente");
    await waitFor(() => expect(screen.getByRole("alert").textContent).toContain("Título indisponível."));
    status = 200;
    await click("Tentar novamente");
    expect(await screen.findByRole("heading", { name: "Venda parcelada" })).toBeTruthy();
    await follow("Voltar à lista");
    expect(window.location.search).toBe(RECEIVE);
  });
});

describe("liquidação", () => {
  const address = RECORD + "&form=settlement";
  const ready = () => screen.findByRole("option", { name: "Banco Modelo" });

  test("o principal começa com o saldo, e a prévia mostra o que passa pelo caixa", async () => {
    let settled = false;
    const { sent } = await open(RECORD, ({ path, method }) => {
      if (method === "POST") settled = true;
      return path.startsWith("receivables/t1") && settled ? partly : undefined;
    });
    await click("Liquidar");
    expect(window.location.search).toBe(address);
    await ready();
    expect((await field("Principal")).value).toBe("33,33");
    expect((await field("Data")).value).toBe(today);
    expect(await options("Meio de pagamento")).toHaveLength(6);
    const cash = () => plain(screen.getByText(/^Entra no caixa/).textContent);
    expect(cash()).toBe("Entra no caixa: R$ 33,33");
    await fill({ Data: "2026-11-20", Conta: "c1", "Meio de pagamento": "pix", Principal: "20,00", Juros: "1,00" });
    expect(cash()).toBe("Entra no caixa: R$ 21,00");
    await type("Desconto", "2,50");
    expect(cash()).toBe("Entra no caixa: R$ 18,50");
    await type("Desconto", "");
    const button = screen.getByRole("button", { name: "Liquidar" });
    await act(async () => {
      fireEvent.click(button);
      fireEvent.click(button);
    });
    expect(document.activeElement).toBe(await screen.findByText("Liquidação registrada."));
    expect(window.location.search).toBe(RECORD);
    expect(sent()).toEqual([
      {
        path: "receivables/t1/settlements",
        method: "POST",
        body: {
          requestId: KEY,
          date: "2026-11-20",
          principal: "20.00",
          interest: "1.00",
          fine: "0",
          discount: "0",
          accountId: "c1",
          method: "pix",
        },
      },
    ]);
    await waitFor(() => expect(details()).toMatchObject({ Saldo: "R$ 13,33" }));
    expect(await rows("Liquidações")).toEqual([
      [
        "20/11/2026",
        "Banco Modelo",
        "Pix",
        "R$ 20,00",
        "R$ 1,00",
        "R$ 0,00",
        "R$ 0,00",
        "R$ 21,00",
        "Liquidada",
        "Estornar",
      ],
    ]);
  });

  test("o que se paga sai do caixa", async () => {
    await open(PAY + "&titleId=t1&form=settlement");
    expect(plain((await screen.findByText(/no caixa|do caixa/)).textContent)).toBe("Sai do caixa: R$ 33,33");
  });

  test.each([
    ["A data é anterior ao saldo inicial da conta Banco Modelo.", "Data"],
    ["Informe uma data entre 01/01/2000 e hoje.", "Data"],
    ["A conta Banco Modelo está inativa.", "Conta"],
    ["Escolha uma conta da empresa.", "Conta"],
    ["Informe o principal de até R$ 33,33.", "Principal"],
    ["Informe juros, multa e desconto com até duas casas decimais.", "Juros"],
    ["O desconto precisa ser menor que a soma do principal, dos juros e da multa.", "Desconto"],
    ["Meio de pagamento desconhecido.", "Meio de pagamento"],
  ])('a recusa "%s" aparece no campo %s', async (message, label) => {
    await open(
      address,
      onSend(() => refuse(400, message)),
    );
    await ready();
    await fill({ Conta: "c1", "Meio de pagamento": "pix" });
    await click("Liquidar");
    await refusedAt(label, message);
  });

  test("quem chega depois de o título ser liquidado vê a ficha de agora e o aviso, e não um formulário sem saída", async () => {
    let sentOnce = false;
    const settled = record({ ...first, balance: "0.00", status: "settled", overdue: false }, [settlement]);
    const { sent } = await open(address, ({ path, method }) => {
      if (method === "POST") {
        sentOnce = true;
        return refuse(400, "Informe o principal de até R$ 0,00.");
      }
      return path === "receivables/t1" && sentOnce ? settled : undefined;
    });
    await ready();
    await fill({ Conta: "c1", "Meio de pagamento": "pix" });
    await click("Liquidar");
    const notice = await screen.findByText("Este título já está liquidado. A sua liquidação não foi registrada.");
    expect(document.activeElement).toBe(notice);
    expect(notice.getAttribute("role")).toBe("alert");
    expect(window.location.search).toBe(RECORD);
    await waitFor(() => expect(details()).toMatchObject({ Situação: "Liquidado", Saldo: "R$ 0,00" }));
    expect(screen.queryByRole("button", { name: /Liquidar|Reenviar/ })).toBeNull();
    expect(sent()).toHaveLength(1);
  });

  test("o título cancelado com o formulário aberto não mostra mais saldo, e o que foi digitado continua", async () => {
    let sentOnce = false;
    const gone = record({ ...first, status: "cancelled", overdue: false, cancellation: "Lançado em dobro" });
    await open(address, ({ path, method }) => {
      if (method === "GET") return path === "receivables/t1" && sentOnce ? gone : undefined;
      sentOnce = true;
      return refuse(409, "Este título foi cancelado.");
    });
    await ready();
    await fill({ Conta: "c1", "Meio de pagamento": "pix", Principal: "20,00" });
    await click("Liquidar");
    expect(await screen.findByText("Operação recusada. Este título foi cancelado.")).toBeTruthy();
    expect(screen.queryByText(/^Saldo do título/)).toBeNull();
    expect((await field("Principal")).value).toBe("20,00");
    expect(screen.getByRole("button", { name: "Recarregar cadastro" })).toBeTruthy();
  });

  test("quem saiu antes da resposta também fica sabendo que a liquidação não foi registrada", async () => {
    let answer: (response: Response) => void = () => undefined;
    const settled = record({ ...first, balance: "0.00", status: "settled", overdue: false }, [settlement]);
    let sentOnce = false;
    await open(address, ({ path, method }) => {
      if (method === "GET") return path === "receivables/t1" && sentOnce ? settled : undefined;
      sentOnce = true;
      return new Promise<Response>((resolve) => (answer = resolve));
    });
    await ready();
    await fill({ Conta: "c1", "Meio de pagamento": "pix" });
    await click("Liquidar");
    await click("Contas a pagar");
    await click("Sair e descartar");
    await screen.findByRole("heading", { level: 1, name: "Contas a pagar" });
    await act(async () => answer(refuse(400, "Informe o principal de até R$ 0,00.")));
    expect(await screen.findByText(/operação recusada\. Informe o principal de até R\$ 0,00\./)).toBeTruthy();
    expect(window.location.search).toBe(PAY);
  });

  test.each([
    ["mostra o saldo de agora", partly, "R$ 13,33"],
    ["sem a leitura, mantém o saldo lido", refuse(500), "R$ 33,33"],
  ])("o principal acima do saldo é recusado no campo, e a tela %s", async (_case, answer, balance) => {
    let sentOnce = false;
    const message = "Informe o principal de até R$ 13,33.";
    await open(address, ({ path, method }) => {
      if (method === "POST") {
        sentOnce = true;
        return refuse(400, message);
      }
      return path === "receivables/t1" && sentOnce ? answer : undefined;
    });
    await ready();
    const shown = () => plain(screen.getByText(/^Saldo do título/).textContent);
    expect(shown()).toBe("Saldo do título: R$ 33,33");
    await fill({ Conta: "c1", "Meio de pagamento": "pix", Principal: "30,00" });
    await click("Liquidar");
    await refusedAt("Principal", message);
    expect(shown()).toBe("Saldo do título: " + balance);
    // O que a pessoa digitou continua.
    expect([(await field("Principal")).value, (await field("Conta")).value]).toEqual(["30,00", "c1"]);
  });

  test("depois de liquidar, a Tesouraria lê de novo os saldos e o extrato", async () => {
    let settled = false;
    await open(
      RECORD,
      ({ path, method }) => {
        if (method === "POST") settled = true;
        const balance = settled ? "120.00" : "100.00";
        const line = { id: "s1", date: today, flow: "inflow", amount: "20.00", description: "Venda parcelada" };
        const links = { transferId: null, reversesId: null, reversedById: null };
        if (path === "treasury/accounts") {
          const bank = { ...banks.items[0], kind: "cash", balance, opening: "100.00", revision: 1 };
          return { items: [bank], total: balance };
        }
        if (!path.includes("/statement")) return undefined;
        const items = settled ? [{ ...line, ...links, balance }] : [];
        const period = { from: today, until: today };
        return { account: banks.items[0], ...period, previous: "100.00", items, next: null, closing: balance };
      },
      [...ALL, "treasury.data.balances"],
    );
    const back = async (search: string) =>
      act(async () => {
        window.history.pushState(null, "", "/" + search);
        window.dispatchEvent(new PopStateEvent("popstate"));
      });
    await click("Tesouraria");
    expect((await screen.findByRole("row", { name: /Banco Modelo/ })).textContent).toContain("100,00");
    await follow("Banco Modelo");
    await waitFor(() => expect(details()).toMatchObject({ "Saldo final": "R$ 100,00" }));
    await back(address);
    await ready();
    await fill({ Conta: "c1", "Meio de pagamento": "pix", Principal: "20,00" });
    await click("Liquidar");
    await screen.findByText("Liquidação registrada.");
    await click("Tesouraria");
    expect((await screen.findByRole("row", { name: /Banco Modelo/ })).textContent).toContain("120,00");
    await follow("Banco Modelo");
    await waitFor(() => expect(details()).toMatchObject({ "Saldo final": "R$ 120,00" }));
    expect(await rows("Movimentos")).toHaveLength(1);
  });

  test("sem consultar a Tesouraria, a tela diz o que pedir ao administrador", async () => {
    await open(
      address,
      undefined,
      ALL.filter((key) => key !== "treasury.open"),
    );
    expect(
      await screen.findByText("Para liquidar, você precisa consultar também a Tesouraria. Fale com o administrador."),
    ).toBeTruthy();
    await click("Voltar");
    expect(window.location.search).toBe(RECORD);
  });

  test("sem conta ativa, ou com a Tesouraria fora do ar, o formulário diz isso", async () => {
    let answer: unknown = refuse(500);
    await open(address, ({ path }) => (path === "treasury/accounts" ? answer : undefined));
    expect(await screen.findByText("Contas da Tesouraria indisponíveis.")).toBeTruthy();
    answer = { items: [], total: null };
    await click("Tentar novamente");
    expect(await screen.findByText("Não há conta ativa na Tesouraria.")).toBeTruthy();
  });

  test("sem resposta, o reenvio leva a mesma chave, mesmo com o título já liquidado", async () => {
    let posts = 0;
    const settled = record({ ...first, balance: "0.00", status: "settled", overdue: false }, [settlement]);
    const { sent } = await open(address, ({ path, method }) => {
      if (method === "POST" && ++posts === 1) throw new TypeError("Failed to fetch");
      return path.startsWith("receivables/t1") && posts > 0 ? settled : undefined;
    });
    await ready();
    await fill({ Conta: "c1", "Meio de pagamento": "pix" });
    await click("Liquidar");
    await screen.findByText(/Resultado pendente/);
    await click("Cancelar");
    await waitFor(() => expect(details()).toMatchObject({ Situação: "Liquidado" }));
    expect(screen.queryByRole("button", { name: "Liquidar" })).toBeNull();
    // O endereço de antes ainda abre o envio pendente.
    await act(async () => {
      window.history.pushState(null, "", "/" + address);
      window.dispatchEvent(new PopStateEvent("popstate"));
    });
    expect((await field("Principal")).value).toBe("33,33");
    await click("Reenviar");
    expect(await screen.findByText("Liquidação registrada.")).toBeTruthy();
    const [before, after] = sent();
    expect(after).toEqual(before);
  });

  test("quem não liquida não vê os botões", async () => {
    await open(RECORD, ({ path }) => (path === "receivables/t1" ? partly : undefined), [
      ...READS,
      ...OTHERS,
      ...WRITES,
    ]);
    expect(await rows("Liquidações")).toHaveLength(1);
    expect(screen.getByRole("button", { name: "Editar título" })).toBeTruthy();
    expect(screen.queryByRole("button", { name: /Liquidar|Estornar/ })).toBeNull();
    expect(screen.queryByRole("columnheader", { name: "Ações" })).toBeNull();
  });

  test("estornar pede data e motivo, e a liquidação continua no histórico, marcada", async () => {
    let reversed = false;
    const undone = record(first, [{ ...settlement, reversal: { date: "2026-11-21", reason: "Conta errada" } }]);
    const { sent } = await open(RECORD, ({ path, method }) => {
      if (method === "POST") reversed = true;
      if (!path.startsWith("receivables/t1")) return undefined;
      return reversed ? undone : partly;
    });
    await click(/^Estornar a liquidação de R\$\s21,00 em 20\/11\/2026$/);
    expect(window.location.search).toBe(RECORD + "&form=reversal&settlementId=s1");
    expect(plain((await screen.findByText(/^Liquidação de/)).textContent)).toBe(
      "Liquidação de R$ 21,00 em 20/11/2026, por Pix, na conta Banco Modelo",
    );
    const date = await field("Data do estorno");
    expect([date.value, date.min]).toEqual([today, "2026-11-20"]);
    await fill({ "Data do estorno": "2026-11-21", Motivo: "Conta errada" });
    await confirm("Estornar liquidação");
    expect(document.activeElement).toBe(await screen.findByText("Liquidação estornada."));
    expect(sent()).toEqual([
      {
        path: "receivables/t1/settlements/s1/reversal",
        method: "POST",
        body: { requestId: KEY, date: "2026-11-21", reason: "Conta errada" },
      },
    ]);
    await waitFor(async () =>
      expect((await rows("Liquidações"))[0].slice(-2)).toEqual(["Estornada em 21/11/2026: Conta errada", ""]),
    );
    expect(details()).toMatchObject({ Saldo: "R$ 33,33" });
    expect(screen.getByRole("button", { name: "Cancelar título" })).toBeTruthy();
  });

  test.each([
    ["O estorno não pode ser anterior à liquidação.", "Data do estorno"],
    ["Informe uma data entre 01/01/2000 e hoje.", "Data do estorno"],
    ["Informe o motivo com até 500 caracteres.", "Motivo"],
  ])('no estorno, a recusa "%s" aparece no campo %s', async (message, label) => {
    await open(RECORD + "&form=reversal&settlementId=s1", ({ path, method }) => {
      if (method === "POST") return refuse(400, message);
      return path === "receivables/t1" ? partly : undefined;
    });
    await type("Motivo", "Conta errada");
    await confirm("Estornar liquidação");
    await refusedAt(label, message);
  });

  test("a liquidação que o endereço cita e não existe mostra a ficha", async () => {
    await open(RECORD + "&form=reversal&settlementId=outra", ({ path }) =>
      path === "receivables/t1" ? partly : undefined,
    );
    expect(await rows("Liquidações")).toHaveLength(1);
  });
});
