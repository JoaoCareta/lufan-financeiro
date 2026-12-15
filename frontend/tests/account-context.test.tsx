import { act, cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, expect, test, vi } from "vitest";
import { AppShell } from "../packages/app/src/AppShell";
import { ApiError } from "../packages/shared/src/api/http";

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
  fireEvent.click(await screen.findByRole("button", { name: "Cadastrar usuário" }));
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
  await act(async () => timeouts[0].abort(new DOMException("tempo esgotado", "TimeoutError")));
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
  expect(await screen.findByRole("button", { name: "Cadastrar usuário" })).toBeTruthy();
});

/**
 * Sem rede, a releitura do contexto falha com "Failed to fetch". A empresa continua na tela, com o que a pessoa digitou, e
 * quando a rede volta nada remonta. Sem contexto nenhum, o aviso é em português.
 */
test("sem rede, a empresa continua na tela, e o primeiro acesso avisa em português", async () => {
  let online = true;
  vi.stubGlobal(
    "fetch",
    vi.fn(async (path: string) => {
      if (!online) throw new TypeError("Failed to fetch");
      return path === "/api/me/context" ? context([company]) : Response.json(directory);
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
  expect(
    await screen.findByRole("heading", {
      name: "Sem conexão com o servidor. A tela volta sozinha quando a rede voltar.",
    }),
  ).toBeTruthy();
  expect(screen.queryByText("Failed to fetch")).toBeNull();
});

/** A pessoa removida com a tela aberta: o primeiro pedido recusado, de qualquer tela, relê o contexto e fecha a empresa. */
test.each([401, 403])(
  "o %i de um pedido relê o contexto, e quem perdeu o acesso perde a tela aberta",
  async (status) => {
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
    expect(await screen.findByText(status === 401 ? "Entre novamente." : "Acesso negado.")).toBeTruthy();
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
  view.unmount();
  vi.advanceTimersByTime(20_000);
  expect(reads()).toBe(3);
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
  expect(await screen.findByText("Entre novamente.")).toBeTruthy();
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
  expect(screen.getByLabelText<HTMLSelectElement>("Trocar empresa").value).toBe("matriz");
  expect(draft()).toBe("Miguel");
});
