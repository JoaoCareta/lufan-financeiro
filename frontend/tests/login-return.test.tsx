import { act, screen } from "@testing-library/react";
import { afterEach, beforeEach, expect, test, vi } from "vitest";
import { brokenStorage } from "./support/brokenStorage";

/** O login de mentira: `init` faz o papel da ida ao Keycloak e da volta, sempre na raiz. */
const identity = { token: "jwt", init: vi.fn(), updateToken: vi.fn(() => Promise.resolve(true)), logout: vi.fn() };
const tenant = {
  name: "Cliente Demonstração",
  realm: "demonstracao",
  authUrl: "https://login.demonstracao.test/auth",
  clientId: "financeiro-web",
};
const ROUTE = "finance.login-route";

/** Abre [address] como o navegador: `#root` no documento e o `main.tsx` lido do zero. */
async function open(address: string) {
  window.history.replaceState(null, "", address);
  document.body.innerHTML = '<div id="root"></div>';
  vi.resetModules();
  await act(async () => {
    await import("../packages/app/src/main");
  });
}

/** Volta do login, na raiz, já com a sessão. */
async function comeBack() {
  identity.init.mockResolvedValueOnce(true);
  await open("/");
  expect(await screen.findByRole("heading", { name: "Nenhuma empresa liberada" })).toBeTruthy();
}

/** Abre [address] sem sessão: a página vai ao login (`init` não termina) e volta dele. */
async function loginFrom(address: string) {
  identity.init.mockReturnValueOnce(new Promise(() => {}));
  await open(address);
  await comeBack();
}

beforeEach(() => {
  sessionStorage.clear();
  identity.init.mockReset();
  vi.doMock("keycloak-js", () => ({
    default: function () {
      return identity;
    },
  }));
  vi.stubGlobal(
    "fetch",
    vi.fn(async (path: string) => Response.json(path === "/api/tenant" ? tenant : { accountId: "a", companies: [] })),
  );
});

afterEach(() => {
  vi.doUnmock("keycloak-js");
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
  document.body.innerHTML = "";
  window.history.replaceState(null, "", "/");
});

test("o link direto volta do login pela raiz e retoma a tela pedida, uma vez só", async () => {
  await loginFrom("/?page=parties&partyId=p-1");
  expect(identity.init).toHaveBeenCalledTimes(2);
  for (const [options] of identity.init.mock.calls)
    expect(options).toMatchObject({ redirectUri: window.location.origin + "/" });
  expect(window.location.search).toBe("?page=parties&partyId=p-1");
  // Já retomada, a tela não volta para a próxima pessoa que entrar nesta aba.
  await comeBack();
  expect(window.location.search).toBe("");
});

test("o endereço sem tela não guarda nada", async () => {
  await loginFrom("/lancamentos");
  expect(sessionStorage.getItem(ROUTE)).toBeNull();
  expect(window.location.search).toBe("");
});

test.each([
  ["https://outro.exemplo/?page=parties", ""],
  ["//outro.exemplo/?page=parties", ""],
  ["javascript:alert(1)", ""],
  ["%", ""],
  ["?page=desconhecida&next=https://outro.exemplo", "?page=dashboard"],
])("do destino guardado só sai uma rota da aplicação: %s", async (stored, search) => {
  sessionStorage.setItem(ROUTE, stored);
  await comeBack();
  expect(window.location.href).toBe(window.location.origin + "/" + search);
  expect(sessionStorage.getItem(ROUTE)).toBeNull();
});

test.each(brokenStorage)(
  "com o armazenamento do navegador %s, o login segue e abre na raiz",
  async (_, breakStorage) => {
    breakStorage();
    await loginFrom("/?page=parties");
    expect(window.location.search).toBe("");
  },
);
