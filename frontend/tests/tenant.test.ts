import { act, screen } from "@testing-library/react";
import { afterEach, beforeEach, expect, test, vi } from "vitest";
import { loadTenant } from "../packages/shared/src/api/http";
import { brokenStorage } from "./support/brokenStorage";

const tenant = {
  name: "Cliente Demonstração",
  realm: "demonstracao",
  authUrl: "https://login.demonstracao.test/auth",
  clientId: "financeiro-web",
};

const reply = (status: number, body?: unknown) =>
  vi.fn(async () => new Response(body === undefined ? null : JSON.stringify(body), { status }));

/** O Keycloak que a página criaria: guarda o que recebeu e entra na hora, a não ser que o teste diga outra coisa. */
const identity = {
  token: "jwt" as string | undefined,
  created: vi.fn(),
  init: vi.fn(() => Promise.resolve(true)),
  updateToken: vi.fn(() => Promise.resolve(true)),
  logout: vi.fn(() => Promise.resolve()),
};

/** Abre a página como o navegador: `#root` no documento e o `main.tsx` lido do zero. */
async function openPage(get: typeof fetch) {
  vi.stubGlobal("fetch", get);
  document.body.innerHTML = '<div id="root"></div>';
  await act(async () => {
    await import("../packages/app/src/main");
  });
}

beforeEach(() => {
  vi.resetModules();
  vi.clearAllMocks();
  identity.token = "jwt";
  vi.doMock("keycloak-js", () => ({
    default: function (options: object) {
      identity.created(options);
      return identity;
    },
  }));
});

afterEach(() => {
  vi.doUnmock("keycloak-js");
  vi.restoreAllMocks();
  document.body.innerHTML = "";
});

test("o endereço leva ao cliente e ao login dele", async () => {
  const get = reply(200, tenant);
  const { signal } = new AbortController();
  await expect(loadTenant(signal, get)).resolves.toEqual(tenant);
  expect(get).toHaveBeenCalledWith("/api/tenant", { signal, headers: { Accept: "application/json" } });
});

test("endereço sem cliente não inicia login, e falha da API não vira cliente", async () => {
  await expect(loadTenant(undefined, reply(404))).resolves.toBeNull();
  await expect(loadTenant(undefined, reply(503))).rejects.toThrow("Cliente indisponível.");
});

test("o login abre no endereço que o cliente informa, e não no da página", async () => {
  const context = { accountId: "a", companies: [] };
  await openPage(
    vi.fn(async (path) => Response.json(path === "/api/tenant" ? tenant : context)) as unknown as typeof fetch,
  );
  expect(identity.created).toHaveBeenCalledWith({
    url: tenant.authUrl,
    realm: "demonstracao",
    clientId: "financeiro-web",
  });
  expect(identity.init).toHaveBeenCalledWith({
    onLoad: "login-required",
    pkceMethod: "S256",
    checkLoginIframe: false,
    redirectUri: window.location.origin + "/",
  });
  expect(await screen.findByRole("heading", { name: "Nenhuma empresa liberada" })).toBeTruthy();
  expect(identity.updateToken).toHaveBeenCalledWith(15);
});

const opened = (path: unknown) => Response.json(path === "/api/tenant" ? tenant : { accountId: "a", companies: [] });

test("sair esquece os comandos guardados e volta ao endereço da página", async () => {
  sessionStorage.setItem("finance.command.x", "1");
  await openPage(vi.fn(async (path) => opened(path)) as unknown as typeof fetch);
  (await screen.findByRole("button", { name: "Sair" })).click();
  expect(identity.logout).toHaveBeenCalledWith({ redirectUri: window.location.origin + "/" });
  expect(sessionStorage.getItem("finance.command.x")).toBeNull();
});

test.each(brokenStorage)(
  "com o armazenamento do navegador %s, sair ainda encerra a sessão",
  async (_, breakStorage) => {
    breakStorage();
    await openPage(vi.fn(async (path) => opened(path)) as unknown as typeof fetch);
    (await screen.findByRole("button", { name: "Sair" })).click();
    expect(identity.logout).toHaveBeenCalledTimes(1);
  },
);

test("a sessão sem token pede para entrar de novo, sem mostrar empresa nenhuma", async () => {
  identity.token = undefined;
  await openPage(vi.fn(async (path) => opened(path)) as unknown as typeof fetch);
  expect(await screen.findByRole("heading", { name: "Sua sessão terminou" })).toBeTruthy();
});

test("o endereço sem cliente avisa e não abre login nenhum", async () => {
  await openPage(reply(404));
  expect((await screen.findByRole("alert")).textContent).toContain("Confira o endereço digitado");
  expect(screen.getByRole("heading", { level: 1, name: "Empresa não encontrada" })).toBeTruthy();
  expect(screen.getByRole("banner").textContent).toBe("Lufan Financeiro");
  expect(screen.queryByRole("link")).toBeNull();
  expect(identity.created).not.toHaveBeenCalled();
});

/** A API retida: só termina quando a leitura desiste dela. */
const held = (_: unknown, init?: RequestInit) =>
  new Promise<Response>((_, reject) => init?.signal?.addEventListener("abort", () => reject(init.signal?.reason)));

test.each([
  ["responde com erro", () => Promise.resolve(new Response(null, { status: 503 })), 0],
  ["não responde em 10 s", held, 10_000],
])("quando o servidor %s, a página avisa e abre sozinha quando ele volta", async (_, failing, limit) => {
  vi.useFakeTimers();
  // O relógio do teste não move o `AbortSignal.timeout` do navegador.
  vi.spyOn(AbortSignal, "timeout").mockImplementation((ms) => {
    const expiring = new AbortController();
    setTimeout(() => expiring.abort(new DOMException("tempo esgotado", "TimeoutError")), ms);
    return expiring.signal;
  });
  const wait = (ms: number) => act(async () => void (await vi.advanceTimersByTimeAsync(ms)));
  // Quem volta do login traz o código dele no fragmento. Até o servidor voltar, o código já venceu.
  window.history.replaceState(null, "", "/?page=access#state=x&code=y");
  let answer: (path: unknown, init?: RequestInit) => Promise<Response> = failing;
  await openPage(vi.fn((path, init) => answer(path, init)) as unknown as typeof fetch);
  if (limit > 0) {
    expect(screen.getByRole("heading", { level: 1, name: "Carregando…" })).toBeTruthy();
    expect(screen.getByRole("banner").textContent).toBe("Lufan Financeiro");
    await wait(limit);
  }
  expect(screen.getByRole("alert").textContent).toContain("A tela volta sozinha quando ele responder.");
  expect(screen.getByRole("heading", { level: 1, name: "Sem conexão com o servidor" })).toBeTruthy();
  expect(identity.created).not.toHaveBeenCalled();
  answer = async (path) => opened(path);
  let address = "";
  identity.init.mockImplementationOnce(() => {
    address = window.location.href.replace(window.location.origin, "");
    return Promise.resolve(true);
  });
  await wait(10_000);
  expect(identity.created).toHaveBeenCalledTimes(1);
  expect(address).toBe("/?page=access");
  expect(screen.getByRole("heading", { level: 1, name: "Nenhuma empresa liberada" })).toBeTruthy();
});

test("quando o login não abre, a página avisa que ele está indisponível", async () => {
  window.history.replaceState(null, "", "/?page=access#state=x");
  identity.init.mockRejectedValueOnce(Error("sem rede"));
  await openPage(reply(200, tenant));
  expect(await screen.findByRole("alert")).toBeTruthy();
  expect(screen.getByRole("heading", { level: 1, name: "Login indisponível" })).toBeTruthy();
  expect(screen.getByRole("banner").textContent).toBe("Lufan Financeiro");
  // Sem o fragmento, que é do retorno do login: com ele, o navegador só rolaria a página em vez de carregá-la de novo.
  expect(screen.getByRole("link", { name: "Tentar novamente" }).getAttribute("href")).toBe("/?page=access");
});

/** O Keycloak apaga o token quando o login recusa a renovação; na falha de rede, o token continua lá. */
test.each([
  ["sem rede, a tela avisa que volta sozinha", "jwt", "Sem conexão com o servidor"],
  ["sessão encerrada, a tela pede para entrar de novo", undefined, "Sua sessão terminou"],
])("a renovação falhou: %s", async (_, left, heading) => {
  identity.updateToken.mockImplementationOnce(() => {
    identity.token = left;
    return Promise.reject(undefined as unknown as Error);
  });
  await openPage(vi.fn(async (path) => opened(path)) as unknown as typeof fetch);
  expect(await screen.findByRole("heading", { name: heading })).toBeTruthy();
});
