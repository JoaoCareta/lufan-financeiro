import { act, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { describe, expect, test, vi } from "vitest";
import { AppShell } from "../packages/app/src/AppShell";
import { ApiError } from "../packages/shared/src/api/http";
import { todayIn } from "../packages/shared/src/format/dates";
import { useFinancialAccountOptions } from "../packages/treasury/src";
import { checkNotNull } from "./support/checkNotNull";
import { renderWithCompany } from "./support/renderWithCompany";
import { refuse } from "./support/serverTexts";

const bank = {
  id: "c1",
  name: "Banco Modelo",
  kind: "bank",
  bank: "Banco do Exemplo" as string | null,
  branch: "0001" as string | null,
  accountNumber: "12345-6" as string | null,
  openedOn: "2026-10-01",
  opening: "5000.00" as string | null,
  balance: "4500.00" as string | null,
  active: true,
  revision: 3,
};
const noBank = { bank: null, branch: null, accountNumber: null };
const cash = { ...bank, ...noBank, id: "c2", name: "Caixa", kind: "cash", opening: "-24.62", balance: "-10.00" };
const closed = { ...bank, id: "c3", name: "Conta Encerrada", balance: "0.00", active: false };
const returned = { ...closed, id: "c4", name: "Conta Devolvida", balance: "25.00" };
type Account = typeof bank;
const demo = { items: [bank, cash, returned, closed], total: "4515.00" };

const sent500 = {
  id: "m1",
  date: "2026-11-10",
  flow: "outflow",
  amount: "500.00",
  description: "Reforço do caixa",
  balance: "4500.00",
  transferId: "t1" as string | null,
  reversesId: null as string | null,
  reversedById: null as string | null,
};
const received = { ...sent500, id: "m2", date: "2026-11-12", flow: "inflow", amount: "100.00", balance: "4600.00" };
const statement = {
  account: { id: "c1", name: "Banco Modelo", active: true },
  from: "2026-11-01",
  until: "2026-11-30",
  previous: "5000.00",
  items: [sent500],
  next: null as string | null,
  closing: "4500.00",
};

const LIST = "?page=treasury";
const NAMES = ["treasury.open"];
const READS = [...NAMES, "treasury.data.balances"];
const ALL = [...READS, "treasury.write", "treasury.transfer"];
const REVERSAL = LIST + "&accountId=c1&form=reversal&transferId=t1";

type Call = { path: string; method: string; body?: Record<string, unknown> };
type Answer = (call: Call) => unknown;

/** O que o servidor grava com o corpo da edição ou do cadastro: o saldo inicial leva o sinal, e o saldo não muda aqui. */
function stored({ path, body }: Call): Account {
  const { overdrawn, opening, ...rest } = { ...body };
  const before = demo.items.find(({ id }) => path.endsWith("/" + id));
  const amount = (overdrawn ? "-" : "") + String(opening);
  return { ...(before ?? bank), id: before?.id ?? "novo", ...rest, opening: amount, revision: before ? 4 : 1 };
}

/** O sistema aberto em [address] para quem pode [actions]. O que [answer] não responde, a demonstração responde. */
async function open(address = LIST, answer: Answer = () => undefined, actions = ALL) {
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
      if (answered !== undefined) return Response.json(answered);
      if (call.path.includes("/statement")) return Response.json(statement);
      if (call.path.startsWith("treasury/transfers")) return Response.json({ id: "t9", ...call.body });
      return Response.json(call.method === "GET" ? demo : stored(call));
    }),
  );
  render(<AppShell token={async () => "jwt"} logout={() => undefined} />);
  await screen.findByRole("heading", { level: 1, name: "Tesouraria" });
  return {
    sent: (method: string) => calls.filter((call) => call.method === method),
    read: () => calls.filter(({ method }) => method === "GET").map(({ path }) => path),
  };
}

/** O servidor grava o primeiro envio, mas a resposta se perde; o reenvio recebe o que ficou gravado. */
function lostAnswer(accounts = false): Answer {
  let saved: Account | undefined;
  return (call) => {
    if (call.method === "GET") return saved && accounts ? { ...demo, items: [saved] } : undefined;
    if (saved) return undefined;
    saved = stored(call);
    throw new TypeError("Failed to fetch");
  };
}

const click = async (name: string, inside = "") => {
  const target = await (inside ? within(await screen.findByRole("group", { name: inside })) : screen).findByRole(
    "button",
    { name },
  );
  await act(async () => void fireEvent.click(target));
};
const confirm = async (name: string, inside = "") => {
  await click(name, inside);
  await act(async () => void fireEvent.click(within(screen.getByRole("dialog")).getByRole("button", { name })));
};
const follow = async (name: string) => {
  const link = await screen.findByRole("link", { name });
  await act(async () => void fireEvent.click(link));
};
/** O campo pelo nome inteiro, com ou sem o parêntese que o segue: "Saldo inicial" também está em outros nomes. */
const field = (label: string) =>
  screen.findByLabelText<HTMLInputElement & HTMLSelectElement>(new RegExp(`^${label}( \\(|$)`));
const type = async (label: string, value: string) => fireEvent.change(await field(label), { target: { value } });
const plain = (text: string | null | undefined) => (text ?? "").replace(/\s/g, " ");
/** As linhas da tabela, célula por célula, sem as que só têm botões. */
const rows = async (name: string) =>
  within(await screen.findByRole("region", { name }))
    .getAllByRole("row")
    .slice(1)
    .map((row) =>
      within(row)
        .getAllByRole("cell")
        .filter((cell) => !cell.querySelector("button"))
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
  expect(refused.getAttribute("aria-describedby")).toBe(screen.getByText(message).id);
}

describe("contas", () => {
  test("mostra o saldo de cada conta e o total", async () => {
    await open();
    expect(await rows("Contas")).toEqual([
      ["Banco Modelo", "R$ 4.500,00", "Banco do Exemplo · agência 0001 · conta 12345-6", "Ativa"],
      ["Caixa", "-R$ 10,00", "Dinheiro em caixa", "Ativa"],
      ["Conta Devolvida", "R$ 25,00", "Banco do Exemplo · agência 0001 · conta 12345-6", "Inativa"],
    ]);
    expect(plain(screen.getByText(/Saldo total/).textContent)).toBe("Saldo total: R$ 4.515,00");
  });

  test("o saldo negativo tem o sinal, e não só a cor", async () => {
    await open(LIST, () => ({ items: [cash], total: "-10.00" }));
    expect((await rows("Contas"))[0][1]).toBe("-R$ 10,00");
    expect(plain(screen.getByText(/Saldo total/).textContent)).toBe("Saldo total: -R$ 10,00");
  });

  test("a conta inativa com saldo aparece mesmo com os inativos escondidos, e a zerada, só quando a pessoa pede", async () => {
    await open();
    const names = async () => (await rows("Contas")).map(([name]) => name);
    expect(await names()).toEqual(["Banco Modelo", "Caixa", "Conta Devolvida"]);
    await act(async () => void fireEvent.click(screen.getByRole("checkbox", { name: "Mostrar inativas" })));
    expect(await names()).toEqual(["Banco Modelo", "Caixa", "Conta Devolvida", "Conta Encerrada"]);
    // A escolha continua para quem vai ao extrato e volta.
    await follow("Banco Modelo");
    await follow("Voltar às contas");
    expect(await names()).toHaveLength(4);
  });

  test("sem ver os saldos, a lista diz que falta a permissão e não abre o extrato", async () => {
    const hidden = demo.items.map((account) => ({ ...account, opening: null, balance: null }));
    const { read } = await open(LIST + "&accountId=c1", () => ({ items: hidden, total: null }), NAMES);
    expect((await rows("Contas"))[0]).toEqual([
      "Banco Modelo",
      "Banco do Exemplo · agência 0001 · conta 12345-6",
      "Ativa",
    ]);
    expect(screen.getByText("Sem permissão para ver saldos e extratos.")).toBeTruthy();
    expect(screen.queryByText(/Saldo total/)).toBeNull();
    expect(within(screen.getByRole("main")).queryByRole("link")).toBeNull();
    expect(within(screen.getByRole("main")).queryByRole("button")).toBeNull();
    expect(read()).toEqual(["treasury/accounts"]);
  });

  test("com a permissão dos saldos retirada antes de a tela saber, nenhuma coluna troca de lugar", async () => {
    const hidden = demo.items.map((account) => ({ ...account, opening: null, balance: null }));
    await open(LIST, () => ({ items: hidden, total: null }), READS);
    expect((await rows("Contas"))[0]).toHaveLength(3);
    const headers = screen.getAllByRole("columnheader").map((header) => header.textContent);
    expect(headers).toEqual(["Nome", "Onde está", "Situação"]);
  });

  test.each(["account", "account&accountId=c1", "transfer", "reversal&accountId=c1&transferId=t1"])(
    "quem só consulta não vê comando nem abre o formulário pelo endereço: %s",
    async (form) => {
      await open(`${LIST}&form=${form}`, undefined, READS);
      await screen.findByRole("region");
      expect(document.querySelector(".entry-form")).toBeNull();
      expect(screen.queryByRole("button", { name: /Cadastrar|Transferir|Editar|Inativar|Estornar/ })).toBeNull();
    },
  );

  test.each(["account", "transfer", "reversal&accountId=c1&transferId=t1"])(
    "quem grava mas teve os saldos negados não abre formulário nem vê comando: %s",
    async (form) => {
      const blind = [...NAMES, "treasury.write", "treasury.transfer"];
      const hidden = demo.items.map((account) => ({ ...account, opening: null, balance: null }));
      await open(`${LIST}&form=${form}`, () => ({ items: hidden, total: null }), blind);
      expect((await rows("Contas"))[0][0]).toBe("Banco Modelo");
      expect(document.querySelector(".entry-form")).toBeNull();
      expect(within(screen.getByRole("main")).queryByRole("button")).toBeNull();
    },
  );

  test.each([
    [["treasury.write"], ["Cadastrar conta"]],
    [["treasury.transfer"], ["Transferir"]],
  ])("cada permissão mostra só os comandos dela: %s", async (more, expected) => {
    await open(LIST, undefined, [...READS, ...more]);
    await rows("Contas");
    const top = ["Cadastrar conta", "Transferir"].filter((name) => screen.queryByRole("button", { name }));
    expect(top).toEqual(expected);
    expect(screen.queryAllByRole("button", { name: "Editar conta" })).toHaveLength(
      more.includes("treasury.write") ? 3 : 0,
    );
  });

  test("com menos de duas contas ativas não há o que transferir", async () => {
    await open(LIST, () => ({ items: [bank, returned], total: "4525.00" }));
    await rows("Contas");
    expect(screen.queryByRole("button", { name: "Transferir" })).toBeNull();
  });

  test.each([
    [ALL, "Nenhuma conta cadastrada. Use “Cadastrar conta” para criar a primeira."],
    [READS, "Nenhuma conta cadastrada."],
  ])("sem nenhuma conta, a tela diz isso: %o", async (actions, text) => {
    await open(LIST, () => ({ items: [], total: "0.00" }), actions);
    await waitFor(() => expect(screen.getByRole("status").textContent).toBe(text));
    expect(screen.queryByText(/Saldo total/)).toBeNull();
  });

  test("só com inativas zeradas, a lista diz por que está vazia", async () => {
    await open(LIST, () => ({ items: [closed], total: "0.00" }));
    expect(await screen.findByText("Só há contas inativas.")).toBeTruthy();
  });

  test("a leitura que falha não mostra saldo nenhum e tenta de novo", async () => {
    let up = false;
    await open(LIST, () => (up ? undefined : refuse(500)));
    expect((await screen.findByRole("alert")).textContent).toContain("Contas indisponíveis.");
    up = true;
    await click("Tentar novamente");
    expect(await rows("Contas")).toHaveLength(3);
    expect(document.activeElement).not.toBe(document.body);
  });
});

describe("cadastro de conta", () => {
  const fill = async (values: Record<string, string>) => {
    for (const [label, value] of Object.entries(values)) await type(label, value);
  };
  const newBank = {
    Nome: "Banco Novo",
    Tipo: "bank",
    Banco: "Banco do Exemplo",
    Agência: " ",
    "Data do saldo inicial": "2026-11-01",
    "Saldo inicial": "1.024,62",
    "Situação do saldo inicial": "true",
  };

  test("o saldo inicial negativo vai com overdrawn, e dois cliques mandam um pedido só", async () => {
    const { sent } = await open();
    await click("Cadastrar conta");
    expect(window.location.search).toBe("?page=treasury&form=account");
    expect((await field("Situação do saldo inicial")).selectedOptions[0].text).toBe("Positivo ou zero");
    expect(screen.getByText("Banco").textContent).toBe("Banco (só na conta em banco)");
    await fill(newBank);
    const save = await screen.findByRole("button", { name: "Salvar conta" });
    await act(async () => {
      fireEvent.click(save);
      fireEvent.click(save);
    });
    expect(document.activeElement).toBe(await screen.findByText("Conta cadastrada."));
    expect(window.location.search).toBe(LIST);
    expect(sent("POST")).toEqual([
      {
        path: "treasury/accounts",
        method: "POST",
        body: {
          requestId: expect.stringMatching(/^[a-f0-9-]{36}$/),
          name: "Banco Novo",
          kind: "bank",
          bank: "Banco do Exemplo",
          branch: null,
          accountNumber: null,
          openedOn: "2026-11-01",
          opening: "1024.62",
          overdrawn: true,
        },
      },
    ]);
    await follow("Banco Modelo");
    expect(screen.queryByText("Conta cadastrada.")).toBeNull();
  });

  test.each([
    ["Informe um nome de até 160 caracteres.", "Nome"],
    ["Já existe uma conta com este nome.", "Nome"],
    ["Informe o banco com até 80 caracteres.", "Banco"],
    ["Dados bancários são só de conta em banco.", "Banco"],
    ["Informe agência e conta com até 20 caracteres.", "Agência"],
    ["Informe uma data entre 01/01/2000 e hoje.", "Data do saldo inicial"],
    ["O saldo inicial não pode ser depois do primeiro movimento.", "Data do saldo inicial"],
    ["Informe o saldo inicial com até duas casas decimais.", "Saldo inicial"],
    ["Zere o saldo antes de inativar a conta.", "Saldo inicial"],
  ])('a recusa "%s" aparece no campo %s', async (message, label) => {
    await open(LIST + "&accountId=c1&form=account", ({ method }) =>
      method === "PUT" ? refuse(409, message) : undefined,
    );
    await type("Nome", "Banco Outro");
    await click("Salvar alterações");
    await refusedAt(label, message);
    expect((await field("Nome")).value).toBe("Banco Outro");
  });

  test("a edição começa com o que está gravado e manda o cadastro inteiro, com a situação e a revisão lidas", async () => {
    const { sent } = await open();
    await click("Editar conta", "Caixa");
    expect(window.location.search).toBe("?page=treasury&form=account&accountId=c2");
    expect((await field("Saldo inicial")).value).toBe("24,62");
    expect((await field("Situação do saldo inicial")).value).toBe("true");
    await type("Nome", "Caixa da loja");
    await click("Salvar alterações");
    expect(document.activeElement).toBe(await screen.findByText("Alterações salvas."));
    expect(sent("PUT")).toEqual([
      {
        path: "treasury/accounts/c2",
        method: "PUT",
        body: {
          ...noBank,
          name: "Caixa da loja",
          kind: "cash",
          openedOn: "2026-10-01",
          opening: "24.62",
          overdrawn: true,
          active: true,
          revision: 3,
        },
      },
    ]);
  });

  test("a edição sem resposta se confirma no reenvio de quem saiu e voltou, com a revisão lida antes dela", async () => {
    const { sent } = await open(LIST + "&accountId=c1&form=account", lostAnswer(true));
    await type("Nome", "Banco Renomeado");
    await click("Salvar alterações");
    expect(await screen.findByText(/Resultado pendente/)).toBeTruthy();
    await click("Cancelar");
    await click("Editar conta", "Banco Renomeado");
    await click("Reenviar");
    expect(await screen.findByText("Alterações salvas.")).toBeTruthy();
    const [first, second] = sent("PUT").map((call) => call.body);
    expect(first).toMatchObject({ name: "Banco Renomeado", revision: 3 });
    expect(second).toEqual(first);
  });

  test("o cadastro que outra pessoa mudou se recarrega, depois de perguntar", async () => {
    let name = "Banco Modelo";
    await open(LIST + "&accountId=c1&form=account", ({ method }) =>
      method === "PUT"
        ? refuse(409, "Este cadastro mudou; recarregue antes de salvar.")
        : { ...demo, items: [{ ...bank, name }] },
    );
    await type("Nome", "Outro nome");
    await click("Salvar alterações");
    expect(await screen.findByText(/Este cadastro mudou/)).toBeTruthy();
    name = "Nome da outra pessoa";
    await click("Recarregar cadastro");
    await click("Recarregar e descartar");
    await waitFor(async () => expect((await field("Nome")).value).toBe("Nome da outra pessoa"));
  });

  test("o endereço de uma conta que não existe diz isso e leva de volta", async () => {
    await open(LIST + "&accountId=outra&form=account");
    expect((await screen.findByRole("alert")).textContent).toContain("Conta não encontrada.");
    await follow("Voltar às contas");
    expect(await rows("Contas")).toHaveLength(3);
  });

  test("a conta com saldo não se inativa, e a zerada pergunta antes e se reativa", async () => {
    let zeroed = false;
    const { sent } = await open(LIST, ({ method }) =>
      method === "PUT" && !zeroed ? refuse(409, "Zere o saldo antes de inativar a conta.") : undefined,
    );
    await confirm("Inativar conta", "Banco Modelo");
    expect(await screen.findByText("Operação recusada. Zere o saldo antes de inativar a conta.")).toBeTruthy();
    zeroed = true;
    await click("Inativar conta", "Caixa");
    expect(screen.getByRole("dialog").textContent).toContain("Caixa deixa de ser oferecida em novos lançamentos.");
    await click("Cancelar");
    await confirm("Inativar conta", "Caixa");
    expect(document.activeElement).toBe(await screen.findByText("Conta inativada."));
    await confirm("Reativar conta", "Conta Devolvida");
    expect(await screen.findByText("Conta reativada.")).toBeTruthy();
    expect(sent("PUT").map(({ body }) => [body?.name, body?.active, body?.opening, body?.overdrawn])).toEqual([
      ["Banco Modelo", false, "5000.00", false],
      ["Caixa", false, "24.62", true],
      ["Conta Devolvida", true, "5000.00", false],
    ]);
  });
});

describe("extrato", () => {
  test("mostra saldo anterior, corrente e final, e a página seguinte continua a conta", async () => {
    const { read } = await open(LIST, ({ path }) => {
      if (!path.includes("/statement")) return undefined;
      return path.includes("after=")
        ? { ...statement, previous: "4500.00", items: [received], closing: "4600.00" }
        : { ...statement, next: "2026-11-10,7", closing: "4600.00" };
    });
    await follow("Banco Modelo");
    expect(await rows("Movimentos")).toEqual([
      ["10/11/2026", "Reforço do caixa · Transferência", "-R$ 500,00", "R$ 4.500,00"],
    ]);
    const summary = {
      Período: "01/11/2026 a 30/11/2026",
      "Saldo anterior": "R$ 5.000,00",
      "Saldo final": "R$ 4.600,00",
    };
    expect(screen.getByRole("heading", { level: 2 }).textContent).toBe("Extrato de Banco Modelo");
    expect(details()).toMatchObject(summary);
    await click("Mostrar mais");
    expect(await screen.findByText("Fim da lista.")).toBeTruthy();
    expect((await rows("Movimentos")).map((row) => row.slice(2))).toEqual([
      ["-R$ 500,00", "R$ 4.500,00"],
      ["R$ 100,00", "R$ 4.600,00"],
    ]);
    expect(details()).toMatchObject(summary);
    expect(read()).toEqual([
      "treasury/accounts",
      "treasury/accounts/c1/statement",
      "treasury/accounts/c1/statement?after=2026-11-10%2C7",
    ]);
  });

  test("o movimento gravado entre duas páginas faz o extrato recomeçar da primeira, e a tela diz isso", async () => {
    // Outra pessoa grava uma entrada de 50,00 com data anterior, depois da primeira página.
    const late = { ...received, id: "m0", date: "2026-11-05", amount: "50.00", balance: "5050.00", transferId: null };
    let recorded = false;
    let arrive: () => void = () => undefined;
    const { read } = await open(LIST + "&accountId=c1", async ({ path }) => {
      if (recorded && !path.includes("after=")) await new Promise<void>((done) => (arrive = done));
      const [before, after] = recorded ? ["4550.00", "4650.00"] : ["4500.00", "4600.00"];
      if (path.includes("after="))
        return { ...statement, previous: before, items: [{ ...received, balance: after }], closing: after };
      const items = [...(recorded ? [late] : []), { ...sent500, balance: before }];
      return { ...statement, items, next: "c", closing: after };
    });
    await rows("Movimentos");
    recorded = true;
    const more = screen.getByRole("button", { name: "Mostrar mais" });
    more.focus();
    await click("Mostrar mais");
    const path = "treasury/accounts/c1/statement";
    await waitFor(() => expect(read()).toEqual([path, path + "?after=c", path]));
    // Até a primeira página chegar, ficam as linhas de antes, sem a que não se encaixou, e sem o aviso.
    const updated = "A lista mudou e recomeçou do início.";
    expect((await rows("Movimentos")).map((row) => row[3])).toEqual(["R$ 4.500,00"]);
    expect(screen.queryByText(updated)).toBeNull();
    await act(async () => arrive());
    expect((await screen.findByText(updated)).getAttribute("aria-live")).toBe("polite");
    expect((await rows("Movimentos")).map((row) => row[3])).toEqual(["R$ 5.050,00", "R$ 4.550,00"]);
    // O botão nunca saiu da tela, e quem o apertou continua nele.
    expect(document.activeElement).toBe(more);
    await click("Mostrar mais");
    expect(await screen.findByText("Fim da lista.")).toBeTruthy();
    expect((await rows("Movimentos")).at(-1)?.[3]).toBe("R$ 4.650,00");
    expect(details()).toMatchObject({ "Saldo anterior": "R$ 5.000,00", "Saldo final": "R$ 4.650,00" });
    expect(read()).toHaveLength(4);
    expect(screen.queryByText(updated)).toBeNull();
  });

  test("o período escolhido vai no endereço e na leitura; os campos começam com o que valeu", async () => {
    const { read } = await open(LIST + "&accountId=c1");
    await screen.findByRole("region", { name: "Movimentos" });
    expect([(await field("De")).value, (await field("Até")).value]).toEqual(["2026-11-01", "2026-11-30"]);
    await type("De", "2026-10-01");
    expect(read()).toHaveLength(1);
    await click("Mostrar período");
    expect(window.location.search).toBe(LIST + "&accountId=c1&from=2026-10-01&until=2026-11-30");
    await waitFor(() => expect(read().at(-1)).toBe("treasury/accounts/c1/statement?from=2026-10-01&until=2026-11-30"));
  });

  test.each([
    ["De", "until=2026-11-30"],
    ["Até", "from=2026-11-01"],
  ])("a data %s apagada sai do endereço e da leitura: a que falta é o servidor que escolhe", async (name, rest) => {
    const { read } = await open(LIST + "&accountId=c1");
    await screen.findByRole("region", { name: "Movimentos" });
    await type(name, "");
    await click("Mostrar período");
    expect(window.location.search).toBe(LIST + "&accountId=c1&" + rest);
    await waitFor(() => expect(read().at(-1)).toBe("treasury/accounts/c1/statement?" + rest));
  });

  test.each([
    "A data inicial não pode ser posterior à data final.",
    "O período máximo é de 1 ano.",
    "Informe um período entre 2000 e 2100.",
    "O período é anterior ao saldo inicial da conta.",
  ])("o período recusado diz o motivo no filtro: %s", async (message) => {
    await open(LIST + "&accountId=c1", ({ path }) => (path.includes("from=") ? refuse(400, message) : undefined));
    await screen.findByRole("region", { name: "Movimentos" });
    await type("De", "2024-01-01");
    await click("Mostrar período");
    expect((await screen.findByRole("alert")).textContent).toBe(message);
    expect((await field("De")).getAttribute("aria-invalid")).toBe("true");
    expect((await field("De")).value).toBe("2024-01-01");
    expect(screen.getByRole("heading", { level: 2 }).textContent).toBe("Extrato de Banco Modelo");
    expect(screen.queryByRole("region", { name: "Movimentos" })).toBeNull();
    expect(screen.queryByText("Saldo final")).toBeNull();
    expect(screen.queryByText(/Nenhum movimento/)).toBeNull();
  });

  test("mudar o período não é um cadastro por salvar: sair não pergunta nada", async () => {
    await open(LIST + "&accountId=c1");
    await screen.findByRole("region", { name: "Movimentos" });
    await type("De", "2026-10-01");
    await click("Tesouraria");
    expect(screen.queryByRole("dialog")).toBeNull();
    expect(await rows("Contas")).toHaveLength(3);
  });

  test("sem movimento no período, diz isso e mantém os saldos", async () => {
    await open(LIST + "&accountId=c1", () => ({ ...statement, items: [], previous: "7.00", closing: "7.00" }));
    expect(await screen.findByText("Nenhum movimento neste período.")).toBeTruthy();
    expect(details()).toMatchObject({ "Saldo anterior": "R$ 7,00", "Saldo final": "R$ 7,00" });
  });

  test("a leitura que falha não mostra saldo nenhum e tenta de novo", async () => {
    let up = false;
    await open(LIST + "&accountId=c1", () => (up ? undefined : refuse(500)));
    expect((await screen.findByRole("alert")).textContent).toContain("Extrato indisponível.");
    expect(screen.queryByText("Saldo final")).toBeNull();
    up = true;
    await click("Tentar novamente");
    expect(await rows("Movimentos")).toHaveLength(1);
  });
});

describe("transferência", () => {
  const transfer = async (values: Record<string, string> = {}) => {
    const all = { "De qual conta": "c1", "Para qual conta": "c2", Valor: "120,00", Descrição: "Troco", ...values };
    for (const [label, value] of Object.entries(all)) await type(label, value);
    await click("Transferir");
  };

  test("começa com a data de hoje, só oferece as contas ativas e volta à lista com os saldos novos", async () => {
    const { sent, read } = await open();
    await rows("Contas");
    await click("Transferir");
    expect(window.location.search).toBe("?page=treasury&form=transfer");
    const options = [...(await field("De qual conta")).querySelectorAll("option")].map((option) => option.textContent);
    expect(options).toEqual(["Selecione", "Banco Modelo", "Caixa"]);
    await transfer();
    expect(document.activeElement).toBe(await screen.findByText("Transferência registrada."));
    expect(window.location.search).toBe(LIST);
    expect(sent("POST")).toEqual([
      {
        path: "treasury/transfers",
        method: "POST",
        body: {
          requestId: expect.stringMatching(/^[a-f0-9-]{36}$/),
          fromAccountId: "c1",
          toAccountId: "c2",
          date: todayIn("America/Sao_Paulo"),
          amount: "120.00",
          description: "Troco",
        },
      },
    ]);
    await waitFor(() => expect(read().at(-1)).toBe("treasury/accounts"));
  });

  test("para a mesma conta é recusada antes de enviar", async () => {
    const { sent } = await open(LIST + "&form=transfer");
    await transfer({ "Para qual conta": "c1" });
    await refusedAt("Para qual conta", "Escolha duas contas diferentes.");
    expect(sent("POST")).toEqual([]);
    await type("Para qual conta", "c2");
    await click("Transferir");
    expect(await screen.findByText("Transferência registrada.")).toBeTruthy();
  });

  test.each([
    ["A data é anterior ao saldo inicial da conta Escolha do Valor.", "Data"],
    ["Informe uma data entre 01/01/2000 e hoje.", "Data"],
    ["A conta Informe uma data está inativa.", "De qual conta"],
    ["Escolha uma conta da empresa.", "De qual conta"],
    ["Escolha duas contas diferentes.", "Para qual conta"],
    ["Informe um valor maior que zero, com até duas casas decimais.", "Valor"],
    ["Informe uma descrição de até 160 caracteres.", "Descrição"],
  ])('a recusa "%s" aparece no campo %s', async (message, label) => {
    await open(LIST + "&form=transfer", ({ method }) => (method === "POST" ? refuse(400, message) : undefined));
    await transfer();
    await refusedAt(label, message);
    expect((await field("Valor")).value).toBe("120,00");
  });

  test("o valor zero é recusado antes de enviar", async () => {
    const { sent } = await open(LIST + "&form=transfer");
    await transfer({ Valor: "0,00" });
    await refusedAt("Valor", "Valor: informe um valor a partir de 0,01.");
    expect(sent("POST")).toEqual([]);
  });

  test("sem resposta, o reenvio de quem saiu e voltou leva a mesma chave", async () => {
    const { sent } = await open(LIST + "&form=transfer", lostAnswer());
    await transfer();
    expect(await screen.findByText(/Resultado pendente/)).toBeTruthy();
    await click("Cancelar");
    await rows("Contas");
    await click("Transferir");
    expect((await field("Valor")).value).toBe("120,00");
    await click("Reenviar");
    expect(await screen.findByText("Transferência registrada.")).toBeTruthy();
    const [first, second] = sent("POST").map((call) => call.body);
    expect(second).toEqual(first);
  });

  test("a resposta que chega depois não tira a pessoa da tela que ela abriu", async () => {
    let arrive: () => void = () => undefined;
    await open(LIST + "&form=transfer", ({ method }) =>
      method === "POST" ? new Promise((done) => (arrive = () => done(undefined))) : undefined,
    );
    await transfer();
    await click("Tesouraria");
    await click("Recarregar e descartar");
    await follow("Banco Modelo");
    await rows("Movimentos");
    await act(async () => arrive());
    expect(window.location.search).toBe(LIST + "&accountId=c1");
    expect(screen.queryByText("Transferência registrada.")).toBeNull();
  });
});

describe("estorno", () => {
  const address = LIST + "&accountId=c1&from=2026-11-01&until=2026-11-30";

  test("pede a data e diz o efeito, e volta ao extrato do mesmo período com o que mudou", async () => {
    let done = false;
    const { sent } = await open(address, ({ method, path }) => {
      if (method === "POST") done = true;
      return path.includes("/statement") && done
        ? { ...statement, items: [{ ...sent500, reversedById: "m9" }] }
        : undefined;
    });
    await click("Estornar Reforço do caixa");
    expect(window.location.search).toBe(address + "&form=reversal&transferId=t1");
    expect(plain(screen.getByText(/R\$/).textContent)).toBe(
      "Transferência de R$ 500,00 em 10/11/2026: Reforço do caixa",
    );
    const date = await field("Data do estorno");
    expect([date.value, date.min]).toEqual([todayIn("America/Sao_Paulo"), "2026-11-10"]);
    await type("Data do estorno", "2026-11-28");
    await click("Estornar transferência");
    expect(plain(screen.getByRole("dialog").textContent)).toContain(
      "R$ 500,00 voltam para Banco Modelo e saem da outra conta.",
    );
    expect(sent("POST")).toEqual([]);
    const button = within(screen.getByRole("dialog")).getByRole("button", { name: "Estornar transferência" });
    await act(async () => {
      fireEvent.click(button);
      fireEvent.click(button);
    });
    expect(document.activeElement).toBe(await screen.findByText("Transferência estornada."));
    expect(window.location.search).toBe(address);
    expect(sent("POST")).toEqual([
      {
        path: "treasury/transfers/t1/reversal",
        method: "POST",
        body: { requestId: expect.stringMatching(/^[a-f0-9-]{36}$/), date: "2026-11-28" },
      },
    ]);
    await waitFor(async () => expect((await rows("Movimentos"))[0][1]).toBe("Reforço do caixa · Estornada"));
    expect(screen.queryByRole("button", { name: /^Estornar/ })).toBeNull();
  });

  test("a transferência estornada não oferece outro estorno, nem o estorno, nem o que não é transferência", async () => {
    const items = [
      { ...sent500, reversedById: "m2" },
      { ...received, reversesId: "m1", transferId: "t2" },
      { ...received, id: "m3", transferId: null },
    ];
    await open(LIST + "&accountId=c1", () => ({ ...statement, items }));
    expect((await rows("Movimentos")).map((row) => row[1])).toEqual([
      "Reforço do caixa · Estornada",
      "Reforço do caixa · Estorno",
      "Reforço do caixa",
    ]);
    expect(screen.queryByRole("button", { name: /^Estornar/ })).toBeNull();
  });

  test.each(["O estorno não pode ser anterior ao movimento.", "Informe uma data entre 01/01/2000 e hoje."])(
    'a recusa "%s" aparece no campo da data',
    async (message) => {
      await open(REVERSAL, ({ method }) => (method === "POST" ? refuse(400, message) : undefined));
      await screen.findByText(/Reforço do caixa/);
      await confirm("Estornar transferência");
      await refusedAt("Data do estorno", message);
    },
  );

  test.each(["Esta transferência já foi estornada.", "Um estorno não pode ser estornado."])(
    'a recusa "%s" lê de novo o extrato quando a pessoa pede',
    async (message) => {
      const { read } = await open(REVERSAL, ({ method }) => (method === "POST" ? refuse(409, message) : undefined));
      await screen.findByText(/Reforço do caixa/);
      await confirm("Estornar transferência");
      expect(await screen.findByText("Operação recusada. " + message)).toBeTruthy();
      await click("Recarregar cadastro");
      await click("Recarregar e descartar");
      expect(await rows("Movimentos")).toHaveLength(1);
      expect(window.location.search).toBe(LIST + "&accountId=c1");
      expect(read()).toHaveLength(2);
    },
  );

  test("cancelar volta ao extrato sem perder as páginas já lidas", async () => {
    const { read } = await open(LIST + "&accountId=c1", ({ path }) =>
      path.includes("after=")
        ? { ...statement, previous: "4500.00", items: [{ ...received, transferId: "t2" }] }
        : { ...statement, next: "c" },
    );
    await click("Mostrar mais");
    await screen.findByText("Fim da lista.");
    fireEvent.click(screen.getAllByRole("button", { name: "Estornar Reforço do caixa" })[1]);
    expect(plain((await screen.findByText(/R\$/)).textContent)).toContain("R$ 100,00 em 12/11/2026");
    await click("Cancelar");
    expect(await rows("Movimentos")).toHaveLength(2);
    expect(read()).toHaveLength(2);
  });

  test("sem resposta, o reenvio leva a mesma chave; o extrato fora do ar não esconde o formulário", async () => {
    let up = false;
    const { sent } = await open(REVERSAL, ({ method }) => (method === "POST" && up ? undefined : refuse(503)));
    await click("Estornar transferência");
    expect(screen.getByRole("dialog").textContent).toContain("O valor volta para a conta de onde saiu.");
    await act(
      async () => void fireEvent.click(within(screen.getByRole("dialog")).getByRole("button", { name: /^Estornar/ })),
    );
    expect(await screen.findByText(/Resultado pendente/)).toBeTruthy();
    up = true;
    await click("Reenviar");
    expect(await screen.findByText("Transferência estornada.")).toBeTruthy();
    const [first, second] = sent("POST").map((call) => call.body);
    expect(second).toEqual(first);
  });
});

test("quem desiste do estorno sem resposta e o abre de novo reenvia com a mesma chave", async () => {
  const { sent } = await open(LIST + "&accountId=c1", lostAnswer());
  await click("Estornar Reforço do caixa");
  await type("Data do estorno", "2026-11-28");
  await confirm("Estornar transferência");
  expect(await screen.findByText(/Resultado pendente/)).toBeTruthy();
  await click("Cancelar");
  await rows("Movimentos");
  await click("Estornar Reforço do caixa");
  expect((await field("Data do estorno")).value).toBe("2026-11-28");
  await click("Reenviar");
  expect(await screen.findByText("Transferência estornada.")).toBeTruthy();
  const [first, second] = sent("POST").map((call) => call.body);
  expect(first).toMatchObject({ requestId: expect.any(String), date: "2026-11-28" });
  expect(second).toEqual(first);
});

describe("as opções de conta para outra tela", () => {
  function Options() {
    const { reload, ...rest } = useFinancialAccountOptions();
    return (
      <>
        <output>{JSON.stringify(rest)}</output>
        <button type="button" onClick={reload}>
          Tentar novamente
        </button>
      </>
    );
  }
  const read = () => JSON.parse(checkNotNull(screen.getByRole("status").textContent, "opções")) as unknown;

  test("só as ativas são oferecidas, e a leitura que falha tenta de novo", async () => {
    let up = false;
    const api = async () => {
      if (!up) throw new ApiError(503);
      return demo;
    };
    renderWithCompany(<Options />, { api, actions: ["treasury.open"] });
    expect(read()).toEqual({ options: null, failed: false });
    await waitFor(() => expect(read()).toEqual({ options: null, failed: true }));
    up = true;
    await click("Tentar novamente");
    const options = [
      { value: "c1", label: "Banco Modelo" },
      { value: "c2", label: "Caixa" },
    ];
    await waitFor(() => expect(read()).toEqual({ options, failed: false }));
  });

  test("quem não consulta a Tesouraria não lê nada", async () => {
    const api = vi.fn(async () => demo);
    renderWithCompany(<Options />, { api, actions: ["treasury.transfer"] });
    await act(async () => undefined);
    expect([api.mock.calls, read()]).toEqual([[], { options: null, failed: false }]);
  });
});
