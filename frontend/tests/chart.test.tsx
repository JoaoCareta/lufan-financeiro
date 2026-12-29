import { act, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { describe, expect, test, vi } from "vitest";
import { AppShell } from "../packages/app/src/AppShell";
import { useAccountOptions } from "../packages/chart/src";
import { ApiError } from "../packages/shared/src/api/http";
import { checkNotNull } from "./support/checkNotNull";
import { renderWithCompany } from "./support/renderWithCompany";

const revenue = { id: "g1", nature: "revenue", name: "Receita operacional", active: true, revision: 1 };
const fixed = { ...revenue, id: "g2", nature: "expense", name: "Despesas fixas", revision: 3 };
const variable = { ...fixed, id: "g3", name: "Despesas variáveis" };
const old = { ...fixed, id: "g4", name: "Despesas antigas", active: false };
const sales = { id: "a1", groupId: "g1", code: "1.01" as string | null, name: "Vendas", active: true, revision: 1 };
const rent = { ...sales, id: "a2", groupId: "g2", code: "2.02", name: "Aluguel", revision: 3 };
const closed = { ...sales, id: "a3", groupId: "g2", code: null, name: "Conta Antiga", active: false };
const freight = { ...sales, id: "a4", groupId: "g4", code: "9.01", name: "Frete" };
type Group = typeof revenue;
type Account = typeof sales;

const READS = ["chart.open"];
const WRITES = ["chart.open", "chart.write"];
const CHART = "?page=chart";

type Call = { path: string; method: string; body?: Record<string, unknown> };
type Answer = (call: Call) => unknown;

const refuse = (status: number, error?: string) =>
  error === undefined ? new Response(null, { status }) : Response.json({ error }, { status });

/** O plano da resposta, montado como o servidor o monta. */
const tree = (groups: Group[], accounts: Account[]) => ({
  groups: groups.map((group) => ({ group, accounts: accounts.filter(({ groupId }) => groupId === group.id) })),
});
const demo = tree([revenue, old, fixed, variable], [sales, rent, closed, freight]);

/**
 * O sistema aberto em [address] para quem pode [actions], com o plano acima. [answer] responde antes; o que ele não responde, o
 * servidor grava e devolve.
 */
async function open(address = CHART, answer: Answer = () => undefined, actions = WRITES) {
  window.history.replaceState(null, "", "/" + address);
  const calls: Call[] = [];
  const groups = new Map([revenue, old, fixed, variable].map((group) => [group.id, group]));
  const accounts = new Map([sales, rent, closed, freight].map((account) => [account.id, account]));
  /** O corpo entra sobre o que havia, na revisão seguinte. */
  function save<T extends { revision: number }>(records: Map<string, T>, sample: T, { method, path, body }: Call) {
    const id = method === "POST" ? "novo" : path.split("/")[2];
    const before = records.get(id);
    const saved = { ...(before ?? sample), ...body, id, revision: before ? before.revision + 1 : 1 };
    records.set(id, saved);
    return saved;
  }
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
      if (call.method === "GET") return Response.json(tree([...groups.values()], [...accounts.values()]));
      return Response.json(
        call.path.startsWith("chart/groups") ? save(groups, revenue, call) : save(accounts, sales, call),
      );
    }),
  );
  render(<AppShell token={async () => "jwt"} logout={() => undefined} />);
  await screen.findByRole("heading", { level: 1, name: "Plano de contas" });
  const sent = (method: string) => calls.filter((call) => call.method === method);
  return { sent };
}

/** O servidor grava a primeira edição, mas a resposta se perde; o reenvio recebe o que ficou gravado. */
function lostAnswer(): Answer {
  let saved: Account | undefined;
  return ({ method, body }) => {
    if (method === "GET") return saved && tree([fixed], [saved]);
    if (saved) return saved;
    saved = { ...rent, ...body, revision: 4 };
    throw new TypeError("Failed to fetch");
  };
}

/** Espera fora do `act`: dentro dele, a resposta que põe o botão na tela só seria desenhada depois da espera. */
const click = async (name: string, inside = "") => {
  const target = await (inside ? within(await screen.findByRole("group", { name: inside })) : screen).findByRole(
    "button",
    { name },
  );
  await act(async () => void fireEvent.click(target));
};
const confirm = async (name: string, inside: string) => {
  await click(name, inside);
  await act(async () => void fireEvent.click(within(screen.getByRole("dialog")).getByRole("button", { name })));
};
const field = (label: string) => screen.findByLabelText<HTMLInputElement>(label, { exact: false });
const type = async (label: string, value: string) => fireEvent.change(await field(label), { target: { value } });
const showInactive = async () =>
  void fireEvent.click(await screen.findByRole("checkbox", { name: "Mostrar inativos" }));
/** O que a tela lista: cada natureza e cada grupo pelo título, e cada conta pela linha dela. */
const shown = () =>
  within(screen.getByRole("main"))
    .getAllByRole("heading")
    .slice(1)
    .map((heading) => {
      const list = heading.tagName === "H3" ? heading.closest("section")?.querySelector("ul") : null;
      const rows = [...(list?.children ?? [])].map((row) => row.firstElementChild?.textContent);
      return [heading.textContent, ...rows];
    });
const loaded = () => screen.findByRole("heading", { level: 2, name: "Receitas" });

describe("lista", () => {
  test("separa receitas e despesas, com as contas dentro de cada grupo", async () => {
    await open();
    await loaded();
    expect(shown()).toEqual([
      ["Receitas"],
      ["Receita operacional", "1.01 · Vendas"],
      ["Despesas"],
      ["Despesas fixas", "2.02 · Aluguel"],
      ["Despesas variáveis"],
    ]);
    expect(screen.getByText("Nenhuma conta cadastrada.")).toBeTruthy();
  });

  test("esconde os inativos até a pessoa pedir", async () => {
    await open();
    await loaded();
    expect(screen.queryByText(/Antiga|antigas/)).toBeNull();
    await showInactive();
    expect(shown().slice(2)).toEqual([
      ["Despesas"],
      ["Despesas antigas", "9.01 · Frete"],
      ["Despesas fixas", "2.02 · Aluguel", "Conta Antiga · Inativa"],
      ["Despesas variáveis"],
    ]);
    expect(screen.getByText("Grupo inativo: as contas dele não são oferecidas em novos registros.")).toBeTruthy();
    // Quem volta do formulário encontra a lista como a deixou.
    await click("Editar grupo", "Despesas antigas");
    await click("Cancelar");
    await loaded();
    expect(screen.getByRole<HTMLInputElement>("checkbox", { name: "Mostrar inativos" }).checked).toBe(true);
    expect(screen.getByText("Conta Antiga · Inativa")).toBeTruthy();
  });

  test("a natureza sem grupo e o grupo só com inativos dizem o que falta", async () => {
    await open(CHART, () => tree([{ ...fixed, active: false }, variable], [{ ...closed, groupId: "g3" }]));
    await loaded();
    expect(screen.getByText("Nenhum grupo cadastrado.")).toBeTruthy();
    expect(screen.getByText("Só há contas inativas.")).toBeTruthy();
  });

  test("a natureza só com grupos inativos diz isso", async () => {
    await open(CHART, () => tree([revenue, old], []));
    await loaded();
    expect(screen.getByText("Só há grupos inativos.")).toBeTruthy();
  });

  test.each([
    [WRITES, "Nenhum grupo cadastrado. Use “Cadastrar grupo” para criar o primeiro."],
    [READS, "Nenhum grupo cadastrado."],
  ])("sem nenhum grupo, convida a criar o primeiro: para quem pode %o", async (actions, text) => {
    let empty = false;
    await open(CHART, () => (empty ? tree([], []) : refuse(500)), actions);
    await screen.findByRole("alert");
    // A região já está na tela quando o texto muda: é assim que o leitor de tela o anuncia.
    const region = within(screen.getByRole("main")).getByRole("status");
    empty = true;
    await click("Tentar novamente");
    expect(await within(region).findByText(text)).toBeTruthy();
    expect(screen.queryByRole("heading", { level: 2 })).toBeNull();
    expect(screen.queryByRole("checkbox")).toBeNull();
  });

  test("a leitura que falha avisa e tenta de novo", async () => {
    let up = false;
    await open(CHART, () => (up ? undefined : refuse(500)));
    expect((await screen.findByRole("alert")).textContent).toContain("Plano de contas indisponível.");
    up = true;
    await click("Tentar novamente");
    expect(await loaded()).toBeTruthy();
    // O botão saiu da tela com o foco: ele fica no plano, e não no começo da página.
    expect(document.activeElement?.contains(screen.getByRole("heading", { level: 2, name: "Receitas" }))).toBe(true);
    expect(document.activeElement).not.toBe(document.body);
  });

  test("sem grupo ativo, não oferece cadastrar conta", async () => {
    await open(CHART, () => tree([old], [freight]));
    expect(await screen.findByRole("button", { name: "Cadastrar grupo" })).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Cadastrar conta" })).toBeNull();
  });
});

test.each(["&form=group", "&form=account", "&form=group&id=g2", "&form=account&id=a2"])(
  "quem só consulta não vê botão de gravar nem abre o formulário pelo endereço: %s",
  async (form) => {
    await open(CHART + form, undefined, READS);
    await loaded();
    expect(within(screen.getByRole("main")).queryAllByRole("button")).toEqual([]);
    expect(screen.queryByRole("textbox")).toBeNull();
    await showInactive();
    expect(within(screen.getByRole("main")).queryAllByRole("button")).toEqual([]);
  },
);

describe("cadastro", () => {
  test("dois cliques em Salvar mandam um pedido só; o grupo novo aparece, com o aviso", async () => {
    let save: () => void = () => undefined;
    const { sent } = await open(CHART, ({ method }) =>
      method === "POST" ? new Promise((done) => (save = () => done(undefined))) : undefined,
    );
    await click("Cadastrar grupo");
    expect(window.location.search).toBe("?page=chart&form=group");
    await type("Natureza", "expense");
    await type("Nome", "Despesas novas");
    const button = await screen.findByRole("button", { name: "Salvar grupo" });
    await act(async () => {
      fireEvent.click(button);
      fireEvent.click(button);
    });
    await act(async () => save());
    expect(await screen.findByRole("heading", { level: 3, name: "Despesas novas" })).toBeTruthy();
    expect(document.activeElement).toBe(screen.getByText("Grupo cadastrado."));
    expect(sent("POST")).toEqual([
      {
        path: "chart/groups",
        method: "POST",
        body: { requestId: expect.stringMatching(/^[a-f0-9-]{36}$/), nature: "expense", name: "Despesas novas" },
      },
    ]);
    expect(window.location.search).toBe(CHART);
    await click("Cadastrar conta");
    expect(screen.queryByText("Grupo cadastrado.")).toBeNull();
  });

  test("a conta entra num grupo ativo, e o código em branco vai nulo", async () => {
    const { sent } = await open();
    await click("Cadastrar conta");
    const groups = [...(await field("Grupo")).querySelectorAll("option")].map((option) => option.textContent);
    expect(groups).toEqual([
      "Selecione",
      "Receitas · Receita operacional",
      "Despesas · Despesas fixas",
      "Despesas · Despesas variáveis",
    ]);
    await type("Grupo", "g3");
    await type("Código", " ");
    await type("Nome", "Comissões");
    await click("Salvar conta");
    expect(document.activeElement).toBe(await screen.findByText("Conta cadastrada."));
    expect(await screen.findByText("Comissões")).toBeTruthy();
    expect(sent("POST").map(({ path, body }) => [path, body])).toEqual([
      ["chart/accounts", { requestId: expect.any(String), groupId: "g3", code: null, name: "Comissões" }],
    ]);
  });

  test.each([
    ["Informe um nome de até 160 caracteres.", "Nome"],
    ["Já existe um grupo com este nome.", "Nome"],
  ])('a recusa "%s" ao gravar um grupo aparece no campo %s', async (message, label) => {
    await open(CHART + "&form=group", ({ method }) => (method === "POST" ? refuse(409, message) : undefined));
    await type("Natureza", "expense");
    await type("Nome", "Despesas fixas");
    await click("Salvar grupo");
    await refusedAt(label, message);
    expect((await field("Nome")).value).toBe("Despesas fixas");
  });

  test.each([
    ["Informe um nome de até 160 caracteres.", "Nome"],
    ["Já existe uma conta com este nome neste grupo.", "Nome"],
    ["Informe um código de até 20 letras, números, pontos ou hífens.", "Código"],
    ["Já existe uma conta com este código.", "Código"],
    ["Escolha um grupo ativo.", "Grupo"],
    ["A conta só muda para um grupo da mesma natureza.", "Grupo"],
  ])('a recusa "%s" ao gravar uma conta aparece no campo %s', async (message, label) => {
    await open(CHART + "&form=account", ({ method }) => (method === "POST" ? refuse(409, message) : undefined));
    await type("Grupo", "g2");
    await type("Nome", "Aluguel");
    await click("Salvar conta");
    await refusedAt(label, message);
    expect((await field("Nome")).value).toBe("Aluguel");
  });

  async function refusedAt(label: string, message: string) {
    const refused = await field(label);
    expect(document.activeElement).toBe(refused);
    expect(refused.getAttribute("aria-describedby")).toBe(screen.getByText(message).id);
  }

  test("com o login fora do ar, o que foi digitado fica, e o reenvio leva a mesma chave", async () => {
    let up = false;
    const { sent } = await open(CHART + "&form=account", ({ method }) =>
      method === "POST" && !up ? refuse(503, "O login não respondeu. Tente de novo em instantes.") : undefined,
    );
    await type("Grupo", "g2");
    await type("Nome", "Internet");
    await click("Salvar conta");
    expect(await screen.findByText(/Resultado pendente/)).toBeTruthy();
    expect([(await field("Grupo")).value, (await field("Nome")).value]).toEqual(["g2", "Internet"]);
    up = true;
    await click("Reenviar");
    expect(await screen.findByText("Conta cadastrada.")).toBeTruthy();
    const [first, second] = sent("POST").map((call) => call.body);
    expect(second).toEqual(first);
  });
});

describe("edição", () => {
  test("o grupo muda só de nome: a natureza é dita e não vai", async () => {
    const { sent } = await open();
    await click("Editar grupo", "Despesas fixas");
    expect(window.location.search).toBe("?page=chart&form=group&id=g2");
    expect(await screen.findByRole("group", { name: "Editar grupo de despesas" })).toBeTruthy();
    expect(screen.queryByLabelText("Natureza")).toBeNull();
    await type("Nome", "Despesas do mês");
    await click("Salvar alterações");
    expect(document.activeElement).toBe(await screen.findByText("Alterações salvas."));
    expect(await screen.findByRole("heading", { level: 3, name: "Despesas do mês" })).toBeTruthy();
    expect(sent("PUT")).toEqual([
      { path: "chart/groups/g2", method: "PUT", body: { name: "Despesas do mês", active: true, revision: 3 } },
    ]);
  });

  test("a conta manda o cadastro inteiro, com a situação e a revisão lidas, e só muda para grupo da mesma natureza", async () => {
    const { sent } = await open();
    await click("Editar conta", "2.02 · Aluguel");
    expect(window.location.search).toBe("?page=chart&form=account&id=a2");
    const group = await field("Grupo");
    expect([...group.querySelectorAll("option")].map((option) => option.value)).toEqual(["", "g2", "g3"]);
    expect([group.value, (await field("Código")).value, (await field("Nome")).value]).toEqual([
      "g2",
      "2.02",
      "Aluguel",
    ]);
    await type("Grupo", "g3");
    await type("Código", "");
    await click("Salvar alterações");
    expect(await screen.findByText("Alterações salvas.")).toBeTruthy();
    expect(sent("PUT")).toEqual([
      {
        path: "chart/accounts/a2",
        method: "PUT",
        body: { groupId: "g3", code: null, name: "Aluguel", active: true, revision: 3 },
      },
    ]);
  });

  test("a edição sem resposta se confirma no reenvio de quem saiu e voltou, com a revisão lida antes dela", async () => {
    const { sent } = await open(CHART + "&form=account&id=a2", lostAnswer());
    await type("Nome", "Aluguel do galpão");
    await click("Salvar alterações");
    expect(await screen.findByText(/Resultado pendente/)).toBeTruthy();
    await click("Cancelar");
    // A conta já foi gravada e está na revisão 4; o que se reenvia continua sendo a edição da 3.
    await click("Editar conta", "2.02 · Aluguel do galpão");
    expect((await field("Nome")).value).toBe("Aluguel do galpão");
    await click("Reenviar");
    expect(document.activeElement).toBe(await screen.findByText("Alterações salvas."));
    const [first, second] = sent("PUT").map((call) => call.body);
    expect(first).toEqual({ groupId: "g2", code: "2.02", name: "Aluguel do galpão", active: true, revision: 3 });
    expect(second).toEqual(first);
  });

  test("a conta de um grupo inativo é editada sem sair dele", async () => {
    const { sent } = await open(CHART + "&form=account&id=a4");
    expect((await field("Grupo")).value).toBe("g4");
    await type("Nome", "Frete e entrega");
    await click("Salvar alterações");
    expect(await screen.findByText("Alterações salvas.")).toBeTruthy();
    expect(sent("PUT")[0].body).toMatchObject({ groupId: "g4", name: "Frete e entrega" });
  });

  test.each([
    ["group&id=g2", "Despesas do mês", [{ ...fixed, name: "Nome da outra pessoa", revision: 4 }], [rent]],
    ["account&id=a2", "Aluguel do galpão", [fixed], [{ ...rent, name: "Nome da outra pessoa", revision: 4 }]],
  ])(
    "o cadastro que outra pessoa mudou se recarrega, depois de perguntar: %s",
    async (form, typed, groups, accounts) => {
      let changed = false;
      await open(`${CHART}&form=${form}`, ({ method }) => {
        if (method === "PUT") return refuse(409, "Este cadastro mudou; recarregue antes de salvar.");
        return changed ? tree(groups, accounts) : demo;
      });
      await type("Nome", typed);
      await click("Salvar alterações");
      expect(
        await screen.findByText("Operação recusada. Este cadastro mudou; recarregue antes de salvar."),
      ).toBeTruthy();
      expect((await field("Nome")).value).toBe(typed);
      changed = true;
      await click("Recarregar cadastro");
      await click("Recarregar e descartar");
      await waitFor(async () => expect((await field("Nome")).value).toBe("Nome da outra pessoa"));
    },
  );

  test.each([
    ["group", "Grupo não encontrado."],
    ["account", "Conta não encontrada."],
  ])("o endereço de um cadastro que não existe diz isso e leva de volta: %s", async (form, message) => {
    await open(`${CHART}&form=${form}&id=outro`);
    expect((await screen.findByRole("alert")).textContent).toContain(message);
    await act(async () => void fireEvent.click(screen.getByRole("link", { name: "Voltar ao plano de contas" })));
    expect(await loaded()).toBeTruthy();
  });
});

describe("situação", () => {
  test("inativar um grupo diz que as contas dele deixam de ser oferecidas", async () => {
    const { sent } = await open();
    await click("Inativar grupo", "Despesas fixas");
    expect(screen.getByRole("dialog").textContent).toContain(
      "As contas de Despesas fixas deixam de ser oferecidas em novos registros.",
    );
    await act(async () => void fireEvent.click(screen.getByRole("button", { name: "Cancelar" })));
    expect(sent("PUT")).toEqual([]);
    await confirm("Inativar grupo", "Despesas fixas");
    expect(document.activeElement).toBe(await screen.findByText("Grupo inativado."));
    expect(screen.queryByText("Registro confirmado.")).toBeNull();
    await waitFor(() => expect(screen.queryByRole("heading", { name: "Despesas fixas" })).toBeNull());
    await showInactive();
    await confirm("Reativar grupo", "Despesas fixas");
    expect(await screen.findByText("Grupo reativado.")).toBeTruthy();
    expect(await screen.findByRole("group", { name: "Despesas fixas" })).toBeTruthy();
    expect(sent("PUT")).toEqual([
      { path: "chart/groups/g2", method: "PUT", body: { name: "Despesas fixas", active: false, revision: 3 } },
      { path: "chart/groups/g2", method: "PUT", body: { name: "Despesas fixas", active: true, revision: 4 } },
    ]);
  });

  test("inativar e reativar uma conta gravam só a situação, e a tela acompanha", async () => {
    const { sent } = await open();
    await showInactive();
    await confirm("Inativar conta", "2.02 · Aluguel");
    expect(document.activeElement).toBe(await screen.findByText("Conta inativada."));
    expect(await screen.findByText("2.02 · Aluguel · Inativa")).toBeTruthy();
    await click("Reativar conta", "2.02 · Aluguel");
    expect(screen.getByRole("dialog").textContent).toContain(
      "2.02 · Aluguel, do grupo Despesas fixas, volta a ser oferecida em novos registros.",
    );
    await act(
      async () =>
        void fireEvent.click(within(screen.getByRole("dialog")).getByRole("button", { name: "Reativar conta" })),
    );
    expect(await screen.findByText("Conta reativada.")).toBeTruthy();
    const edited = { groupId: "g2", code: "2.02", name: "Aluguel" };
    expect(sent("PUT").map((call) => call.body)).toEqual([
      { ...edited, active: false, revision: 3 },
      { ...edited, active: true, revision: 4 },
    ]);
  });

  test("a inativação sem resposta se confirma no reenvio de quem saiu e voltou", async () => {
    const { sent } = await open(CHART, lostAnswer());
    await showInactive();
    await confirm("Inativar conta", "2.02 · Aluguel");
    expect(await screen.findByText(/Resultado pendente/)).toBeTruthy();
    await click("Cadastrar grupo");
    await click("Cancelar");
    // A lista já mostra a conta inativa; o que se reenvia continua sendo a inativação, com a revisão de antes dela.
    expect(await screen.findByText("2.02 · Aluguel · Inativa")).toBeTruthy();
    await click("Reenviar", "2.02 · Aluguel");
    expect(document.activeElement).toBe(await screen.findByText("Conta inativada."));
    expect(screen.queryByText("Registro confirmado.")).toBeNull();
    const [first, second] = sent("PUT").map((call) => call.body);
    expect(first).toMatchObject({ active: false, revision: 3 });
    expect(second).toEqual(first);
  });

  test("a situação que outra pessoa mudou se recarrega na hora, e o aviso anterior não fica ao lado da recusa", async () => {
    let refused = false;
    await open(CHART, ({ method }) =>
      method === "PUT" && refused ? refuse(409, "Este cadastro mudou; recarregue antes de salvar.") : undefined,
    );
    await confirm("Inativar conta", "1.01 · Vendas");
    expect(await screen.findByText("Conta inativada.")).toBeTruthy();
    refused = true;
    await confirm("Inativar conta", "2.02 · Aluguel");
    expect(await screen.findByText(/Este cadastro mudou/)).toBeTruthy();
    expect(screen.queryByText("Conta inativada.")).toBeNull();
    await click("Recarregar cadastro");
    await loaded();
    expect(screen.queryByText(/Este cadastro mudou/)).toBeNull();
  });

  test("a resposta que chega depois não tira a pessoa do formulário que ela abriu", async () => {
    let arrive: () => void = () => undefined;
    await open(CHART, ({ method }) =>
      method === "PUT" ? new Promise((done) => (arrive = () => done(undefined))) : undefined,
    );
    await confirm("Inativar conta", "2.02 · Aluguel");
    await click("Cadastrar grupo");
    await type("Nome", "Despesas novas");
    await act(async () => arrive());
    expect(window.location.search).toBe("?page=chart&form=group");
    expect((await field("Nome")).value).toBe("Despesas novas");
    expect(screen.queryByText("Conta inativada.")).toBeNull();
  });
});

describe("as opções de conta para outra tela", () => {
  function Options({ all }: Readonly<{ all?: boolean }>) {
    const { reload, ...rest } = useAccountOptions("expense", all);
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
  const options = [{ value: "a2", label: "2.02 · Despesas fixas · Aluguel" }];

  test("a conta de grupo inativo não é oferecida", async () => {
    const api = vi.fn(async () => demo);
    renderWithCompany(<Options />, { api, actions: ["chart.open"] });
    expect(read()).toEqual({ options: null, failed: false });
    await waitFor(() => expect(read()).toEqual({ options, failed: false }));
    expect(api.mock.calls).toEqual([["chart", "GET", undefined, expect.any(AbortSignal)]]);
  });

  test("para um filtro, a inativa e a de grupo inativo também vêm, marcadas", async () => {
    renderWithCompany(<Options all />, { api: async () => demo, actions: ["chart.open"] });
    await waitFor(() => expect(read()).toMatchObject({ failed: false }));
    const labels = (read() as { options: { label: string }[] }).options.map(({ label }) => label);
    expect(labels).toEqual([
      "9.01 · Despesas antigas · Frete (inativa)",
      "2.02 · Despesas fixas · Aluguel",
      "Despesas fixas · Conta Antiga (inativa)",
    ]);
  });

  test("a leitura que falha diz isso, e a nova tentativa traz as opções", async () => {
    let up = false;
    const api = async () => {
      if (!up) throw new ApiError(503);
      return demo;
    };
    renderWithCompany(<Options />, { api, actions: ["chart.open"] });
    await waitFor(() => expect(read()).toEqual({ options: null, failed: true }));
    up = true;
    await click("Tentar novamente");
    await waitFor(() => expect(read()).toEqual({ options, failed: false }));
  });

  test("quem não consulta o Plano de contas não lê nada", async () => {
    const api = vi.fn(async () => demo);
    renderWithCompany(<Options />, { api, actions: ["chart.write"] });
    await act(async () => undefined);
    expect([api.mock.calls, read()]).toEqual([[], { options: null, failed: false }]);
  });
});
