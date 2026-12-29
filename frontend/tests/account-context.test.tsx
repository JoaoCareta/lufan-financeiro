import { act, cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, test, vi } from "vitest";
import { AppShell } from "../packages/app/src/AppShell";
import { ApiError } from "../packages/shared/src/api/http";
import { brokenStorage } from "./support/brokenStorage";
import { december } from "./support/dashboard";
import { said } from "./support/serverTexts";

const company = {
  id: "matriz",
  name: "Matriz",
  groupName: "Grupo Demonstração",
  timeZone: "America/Sao_Paulo",
  actions: ["admin.open"],
};
const directory = { modules: [], profiles: [], items: [], next: null };
const context = (companies: object[]) => Response.json({ accountId: "a", companies });
const focus = () => act(async () => window.dispatchEvent(new Event("focus")));
const shell = () => render(<AppShell token={async () => "jwt"} logout={() => {}} />);

/** Abre o cadastro de uma pessoa e digita o nome: o rascunho que a releitura do contexto não pode apagar à toa. */
async function typeDraft() {
  fireEvent.click(await screen.findByRole("button", { name: "Cadastrar pessoa" }));
  fireEvent.change(screen.getByLabelText("Nome"), { target: { value: "Miguel" } });
}
const draft = () => screen.queryByLabelText<HTMLInputElement>("Nome")?.value;

afterEach(() => vi.restoreAllMocks());

/**
 * Uma releitura do contexto retida no caminho não pode travar as seguintes. Cada releitura expira no intervalo da
 * conferência, e a próxima volta a consultar.
 */
test("a releitura do contexto que não responde expira e a seguinte volta a valer", async () => {
  const timeouts: AbortController[] = [];
  vi.spyOn(AbortSignal, "timeout").mockImplementation(() => {
    const expiring = new AbortController();
    timeouts.push(expiring);
    return expiring.signal;
  });
  let reads = 0;
  vi.stubGlobal(
    "fetch",
    vi.fn((path: string, init: RequestInit) => {
      if (path !== "/api/me/context") return Promise.resolve(Response.json(directory));
      if (++reads > 1) return Promise.resolve(context([company]));
      // A primeira fica retida: só termina quando o pedido é abortado.
      return new Promise((_, reject) => init.signal?.addEventListener("abort", () => reject(init.signal?.reason)));
    }),
  );
  shell();
  await vi.waitFor(() => expect(reads).toBe(1));
  act(() => window.dispatchEvent(new Event("focus")));
  expect(reads).toBe(1);
  // Enquanto carrega, a página só diz isso.
  expect(screen.getByRole("main").children).toHaveLength(1);
  expect(screen.getByRole("heading", { level: 1, name: "Carregando…" })).toBeTruthy();
  expect(screen.queryByRole("alert")).toBeNull();
  expect(document.activeElement).toBe(document.body);
  await act(async () => timeouts[0].abort(new DOMException("tempo esgotado", "TimeoutError")));
  expect(screen.getByRole("heading", { level: 1, name: "Sem conexão com o servidor" })).toBeTruthy();
  await focus();
  expect(await screen.findByRole("button", { name: "Permissões" })).toBeTruthy();
  expect(screen.queryByRole("alert")).toBeNull();
  expect(reads).toBe(2);
});

test("só a mudança das permissões remonta a empresa: a releitura igual mantém o que a pessoa digitou", async () => {
  let current = company;
  vi.stubGlobal(
    "fetch",
    vi.fn(async (path: string) => (path === "/api/me/context" ? context([current]) : Response.json(directory))),
  );
  shell();
  await typeDraft();
  current = { ...company, name: "Matriz nova" };
  await focus();
  expect(screen.getByText("Matriz nova")).toBeTruthy();
  expect(draft()).toBe("Miguel");
  current = { ...company, actions: ["admin.open", "parties.open"] };
  await focus();
  expect(draft()).toBeUndefined();
  expect(await screen.findByRole("button", { name: "Cadastrar pessoa" })).toBeTruthy();
});

/**
 * Sem rede, a releitura do contexto falha com "Failed to fetch". A empresa continua na tela, com o que a pessoa digitou, e
 * quando o servidor volta nada remonta. Sem contexto nenhum, o aviso é em português.
 */
test("sem rede, a empresa continua na tela, e o primeiro acesso avisa em português", async () => {
  let online = true;
  let companies = [company];
  vi.stubGlobal(
    "fetch",
    vi.fn(async (path: string) => {
      if (!online) throw new TypeError("Failed to fetch");
      return path === "/api/me/context" ? context(companies) : Response.json(directory);
    }),
  );
  shell();
  await typeDraft();
  online = false;
  await focus();
  expect(screen.queryByText("Failed to fetch")).toBeNull();
  expect(draft()).toBe("Miguel");
  online = true;
  await focus();
  expect(draft()).toBe("Miguel");
  cleanup();
  online = false;
  shell();
  expect(await screen.findByRole("heading", { name: "Sem conexão com o servidor" })).toBeTruthy();
  expect(screen.getByText("A tela volta sozinha quando ele responder.")).toBeTruthy();
  expect(screen.queryByText("Failed to fetch")).toBeNull();
  // De volta a rede, o aviso sai, mesmo sem empresa para abrir no lugar dele; o novo não tira o foco de quem já está num botão.
  const signOut = screen.getByRole("button", { name: "Sair" });
  signOut.focus();
  online = true;
  companies = [];
  await focus();
  expect(screen.getByRole("heading", { level: 1, name: "Nenhuma empresa liberada" })).toBeTruthy();
  expect(document.activeElement).toBe(signOut);
});

test("o servidor fora do ar na releitura mantém a empresa aberta e o que foi digitado", async () => {
  let down = false;
  vi.stubGlobal(
    "fetch",
    vi.fn(async (path: string) => {
      if (down) return new Response("", { status: 503 });
      return path === "/api/me/context" ? context([company]) : Response.json(directory);
    }),
  );
  shell();
  await typeDraft();
  down = true;
  await focus();
  expect(draft()).toBe("Miguel");
});

test("cada pedido recusado relê o contexto, e não só o primeiro", async () => {
  let reads = 0;
  vi.stubGlobal(
    "fetch",
    vi.fn(async (path: string) => {
      if (path.includes("/history")) return new Response("", { status: 403 });
      if (path !== "/api/me/context") return Response.json(directory);
      reads++;
      return context([company]);
    }),
  );
  shell();
  fireEvent.click(await screen.findByRole("button", { name: "Histórico de acessos" }));
  await vi.waitFor(() => expect(reads).toBe(2));
  fireEvent.click(await screen.findByRole("button", { name: "Tentar novamente" }));
  await vi.waitFor(() => expect(reads).toBe(3));
});

test("fechar a tela cancela a leitura do contexto em andamento e deixa de ouvir o navegador", async () => {
  const heard = ["focus", "visibilitychange", "popstate"];
  const calls = (method: "addEventListener" | "removeEventListener") => {
    const spies = [window, document].map((target) => vi.spyOn(target as EventTarget, method));
    return () => spies.flatMap((spy) => spy.mock.calls.filter(([type]) => heard.includes(type)));
  };
  const [added, removed] = [calls("addEventListener"), calls("removeEventListener")];
  const requests: RequestInit[] = [];
  vi.stubGlobal(
    "fetch",
    vi.fn((_: string, init: RequestInit) => {
      requests.push(init);
      return new Promise(() => undefined);
    }),
  );
  const view = shell();
  await vi.waitFor(() => expect(requests).toHaveLength(1));
  expect([requests[0].method, requests[0].signal?.aborted]).toEqual(["GET", false]);
  expect(added()).toHaveLength(heard.length);
  view.unmount();
  expect(requests[0].signal?.aborted).toBe(true);
  for (const call of added()) expect(removed()).toContainEqual(call);
});

/** A pessoa removida com a tela aberta: o primeiro pedido recusado, de qualquer tela, relê o contexto e fecha a empresa. */
test.each([
  [401, "Sua sessão terminou", "Entre novamente para continuar.", "Entrar novamente"],
  [
    403,
    "Acesso negado",
    "Sua conta não tem acesso ao Financeiro. Fale com o administrador para solicitar acesso.",
    null,
  ],
])(
  "o %i de um pedido relê o contexto, e quem perdeu o acesso perde a tela aberta",
  async (status, title, hint, again) => {
    let removed = false;
    vi.stubGlobal(
      "fetch",
      vi.fn(async (path: string) => {
        if (removed) return new Response("", { status });
        return path === "/api/me/context" ? context([company]) : Response.json(directory);
      }),
    );
    shell();
    await typeDraft();
    removed = true;
    fireEvent.click(screen.getByRole("button", { name: "Cancelar" }));
    fireEvent.click(screen.getByRole("button", { name: "Histórico de acessos" }));
    expect(await screen.findByRole("heading", { level: 1, name: title })).toBeTruthy();
    // O botão que tinha o foco saiu com a tela: o aviso é anunciado e recebe o foco no lugar dele.
    expect(screen.getByRole("alert").textContent).toContain(title);
    expect(document.activeElement).toBe(screen.getByRole("alert"));
    expect(screen.getByText(hint)).toBeTruthy();
    expect(screen.queryByRole("link")?.textContent ?? null).toBe(again);
    expect(screen.queryByRole("button", { name: "Permissões" })).toBeNull();
    expect(screen.queryByText("Matriz")).toBeNull();
  },
);

test("com a aba escondida a conferência espera; ao voltar, ela acontece", async () => {
  vi.useFakeTimers({ toFake: ["setInterval", "clearInterval"] });
  const fetch = vi.fn(async (path: string) =>
    path === "/api/me/context" ? context([company]) : Response.json(directory),
  );
  vi.stubGlobal("fetch", fetch);
  const reads = () => fetch.mock.calls.filter(([path]) => path === "/api/me/context").length;
  const visibility = vi.spyOn(document, "visibilityState", "get").mockReturnValue("hidden");
  const view = shell();
  await screen.findByRole("button", { name: "Permissões" });
  expect(reads()).toBe(1);
  await act(async () => vi.advanceTimersByTime(10_000));
  expect(reads()).toBe(1);
  visibility.mockReturnValue("visible");
  await act(async () => document.dispatchEvent(new Event("visibilitychange")));
  expect(reads()).toBe(2);
  await act(async () => vi.advanceTimersByTime(10_000));
  expect(reads()).toBe(3);
  expect(vi.getTimerCount()).toBe(1);
  view.unmount();
  expect(vi.getTimerCount()).toBe(0);
});

/**
 * A renovação do token passa pelo login, que pode estar fora do ar com o servidor de pé. Isso não diz nada sobre a sessão:
 * só o login que encerrou a sessão (401) fecha a empresa.
 */
test("a renovação do token que falha pela rede mantém a empresa e o que foi digitado; a sessão encerrada fecha", async () => {
  vi.stubGlobal(
    "fetch",
    vi.fn(async (path: string) => (path === "/api/me/context" ? context([company]) : Response.json(directory))),
  );
  const token = vi.fn(async () => "jwt");
  render(<AppShell token={token} logout={() => {}} />);
  await typeDraft();
  token.mockRejectedValue(new Error("Login fora do ar"));
  await focus();
  expect(draft()).toBe("Miguel");
  fireEvent.change(screen.getByLabelText("Login"), { target: { value: "miguel" } });
  fireEvent.submit(screen.getByLabelText("Nome"));
  expect((await screen.findByRole("alert")).textContent).toContain("O servidor não confirmou a operação.");
  expect(draft()).toBe("Miguel");
  token.mockRejectedValue(new ApiError(401));
  await focus();
  expect(await screen.findByRole("heading", { level: 1, name: "Sua sessão terminou" })).toBeTruthy();
  expect(draft()).toBeUndefined();
});

test("trocar a empresa em outra aba do navegador não troca a desta nem apaga o que foi digitado", async () => {
  const other = { ...company, id: "filial", name: "Filial" };
  vi.stubGlobal(
    "fetch",
    vi.fn(async (path: string) => (path === "/api/me/context" ? context([company, other]) : Response.json(directory))),
  );
  localStorage.setItem("finance.company.a", "matriz");
  shell();
  await typeDraft();
  localStorage.setItem("finance.company.a", "filial");
  await focus();
  expect(screen.getByLabelText<HTMLSelectElement>("Empresa").value).toBe("matriz");
  expect(draft()).toBe("Miguel");
});

test("recarregar a aba mantém a empresa dela, e só a aba nova abre a última escolhida no navegador", async () => {
  let companies = [company];
  const other = { ...company, id: "filial", name: "Filial" };
  vi.stubGlobal(
    "fetch",
    vi.fn(async (path: string) => (path === "/api/me/context" ? context(companies) : Response.json(directory))),
  );
  const opened = async () => {
    await screen.findByRole("button", { name: "Cadastrar pessoa" });
    return screen.getByLabelText<HTMLSelectElement>("Empresa").value;
  };
  const reload = () => {
    cleanup();
    shell();
  };
  // A única liberada abre sem escolha, e é a desta aba também quando outra passa a existir.
  shell();
  await screen.findByRole("button", { name: "Cadastrar pessoa" });
  companies = [company, other];
  localStorage.setItem("finance.company.a", "filial");
  reload();
  expect(await opened()).toBe("matriz");
  // A aba nova não tem empresa própria; aberta com a última escolhida, ela também a mantém.
  sessionStorage.clear();
  reload();
  expect(await opened()).toBe("filial");
  localStorage.setItem("finance.company.a", "matriz");
  reload();
  expect(await opened()).toBe("filial");
  // A empresa da aba deixou de estar liberada: vale a última escolhida.
  companies = [company, { ...other, id: "nova" }];
  reload();
  expect(await opened()).toBe("matriz");
});

test("a empresa escolhida nesta aba passa a ser a das abas novas", async () => {
  const other = { ...company, id: "filial", name: "Filial" };
  vi.stubGlobal(
    "fetch",
    vi.fn(async (path: string) => (path === "/api/me/context" ? context([company, other]) : Response.json(directory))),
  );
  localStorage.setItem("finance.company.a", "matriz");
  shell();
  await screen.findByRole("button", { name: "Cadastrar pessoa" });
  fireEvent.change(screen.getByLabelText("Empresa"), { target: { value: "filial" } });
  expect(await screen.findByRole("button", { name: "Cadastrar pessoa" })).toBeTruthy();
  expect([localStorage, sessionStorage].map((storage) => storage.getItem("finance.company.a"))).toEqual([
    "filial",
    "filial",
  ]);
});

test.each([
  ["de quem consulta os relatórios", ["reports.open", "parties.open", "admin.open"], "Painel", "?page=dashboard"],
  ["de quem não consulta", ["parties.open", "admin.open"], "Parceiros", "?page=parties"],
])("escolher ou trocar de empresa abre a primeira tela %s", async (_, actions, title, address) => {
  const [first, other] = ["matriz", "filial"].map((id) => ({ ...company, id, name: id, actions }));
  vi.stubGlobal(
    "fetch",
    vi.fn(async (path: string) => {
      if (path === "/api/me/context") return context([first, other]);
      return Response.json(path.includes("/reports/") ? december : directory);
    }),
  );
  shell();
  for (const id of ["matriz", "filial"]) {
    fireEvent.change(await screen.findByLabelText("Empresa"), { target: { value: id } });
    expect(await screen.findByRole("heading", { level: 1, name: title })).toBeTruthy();
    expect(window.location.search).toBe(address);
    // A troca parte de outra tela, e não da que ela abre.
    await act(async () => screen.getByRole("button", { name: "Permissões" }).click());
    expect(window.location.search).toBe("?page=access");
  }
});

/**
 * O navegador pode bloquear o armazenamento (qualquer uso lança) ou estar sem espaço (só a gravação lança). A pessoa perde a
 * lembrança entre recargas, e nada mais: a empresa escolhida continua aberta, releitura após releitura, e Sair funciona.
 */
test.each(brokenStorage)(
  "com o armazenamento do navegador %s, a empresa escolhida abre e continua aberta",
  async (_, breakStorage) => {
    breakStorage();
    const other = { ...company, id: "filial", name: "Filial" };
    let reads = 0;
    vi.stubGlobal(
      "fetch",
      vi.fn(async (path: string) => {
        if (path !== "/api/me/context") return Response.json(directory);
        reads++;
        return context([company, other]);
      }),
    );
    shell();
    expect(await screen.findByRole("heading", { level: 1, name: "Escolha uma empresa" })).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Empresa"), { target: { value: "filial" } });
    await typeDraft();
    await focus();
    expect(reads).toBe(2);
    expect(screen.getByLabelText<HTMLSelectElement>("Empresa").value).toBe("filial");
    expect(draft()).toBe("Miguel");
  },
);

describe("o aviso do envio recusado depois de sair do formulário", () => {
  const writes = ["parties.open", "parties.write"];
  const click = (name: string) => act(async () => screen.getByRole("button", { name }).click());
  const choose = (id: string) =>
    act(async () => void fireEvent.change(screen.getByLabelText("Empresa"), { target: { value: id } }));

  /** Na matriz, envia um parceiro e sai para Permissões. A resposta é a de [answer], e [server] diz o que cada empresa libera. */
  async function sendAndLeave() {
    const server = { matriz: ["admin.open", ...writes], filial: writes };
    let answer: (response: Response) => void = () => undefined;
    vi.stubGlobal(
      "fetch",
      vi.fn(async (path: string, init?: RequestInit) => {
        if (path === "/api/me/context")
          return context([
            { ...company, actions: server.matriz },
            { ...company, id: "filial", name: "Filial", actions: server.filial },
          ]);
        return init?.method === "POST" ? new Promise<Response>((done) => (answer = done)) : Response.json(directory);
      }),
    );
    shell();
    await screen.findByLabelText("Empresa");
    await choose("matriz");
    await click("Cadastrar parceiro");
    fireEvent.change(screen.getByLabelText("Nome"), { target: { value: "Cliente Novo" } });
    await click("Salvar parceiro");
    await click("Permissões");
    await click("Sair e descartar");
    return {
      server,
      reply: (status: number, body: string | null) => act(async () => answer(new Response(body, { status }))),
    };
  }
  const refused = JSON.stringify({ error: said("Já existe um parceiro com este documento.") });
  const text = "Novo parceiro: operação recusada. Já existe um parceiro com este documento.";
  const shown = () => screen.queryByRole("alert")?.textContent;

  test("continua na tela quando as permissões mudam", async () => {
    const { server, reply } = await sendAndLeave();
    await reply(409, refused);
    expect(shown()).toContain(text);
    server.matriz = writes;
    await focus();
    expect(screen.queryByRole("button", { name: "Permissões" })).toBeNull();
    expect(shown()).toContain(text);
    await click("Fechar aviso");
    expect(shown()).toBeUndefined();
  });

  test("continua na tela quando o próprio 403 mostra que a permissão foi tirada", async () => {
    const { server, reply } = await sendAndLeave();
    server.matriz = ["admin.open", "parties.open"];
    await reply(403, null);
    await click("Parceiros");
    // A empresa já foi remontada, com a permissão a menos.
    expect(screen.queryByRole("button", { name: "Cadastrar parceiro" })).toBeNull();
    expect(shown()).toContain("Novo parceiro: operação recusada. Confira os dados e a permissão.");
  });

  test("só aparece na empresa dele, também quando a resposta chega com outra aberta", async () => {
    const { reply } = await sendAndLeave();
    await choose("filial");
    await reply(409, refused);
    expect(shown()).toBeUndefined();
    await choose("matriz");
    expect(shown()).toContain(text);
  });
});
