import { createElement } from "react";
import { render, screen, waitFor } from "@testing-library/react";
import { expect, test, vi } from "vitest";
import { AppShell } from "../packages/app/src/AppShell";
import { fromSearch, toSearch } from "../packages/app/src/navigation";

const admin = {
  id: "matriz",
  name: "Matriz",
  groupName: "Grupo Demonstração",
  timeZone: "America/Sao_Paulo",
  actions: ["admin.open"],
};

function open(address: string, company: object = admin) {
  window.history.replaceState(null, "", address);
  vi.stubGlobal(
    "fetch",
    vi.fn(async (path: string) =>
      path === "/api/me/context"
        ? Response.json({ accountId: "a", companies: [company] })
        : Response.json({ modules: [], profiles: [], items: [], next: null }),
    ),
  );
  render(createElement(AppShell, { token: async () => "jwt", logout: () => undefined }));
}

const address = () => window.location.pathname + window.location.search;

test.each(["/lancamentos", "/login", "/dashboard", "/dashboard?periodo=mes", "/?page=contas"])(
  "o endereço antigo %s abre a primeira tela liberada",
  async (old) => {
    open(old);
    expect(await screen.findByRole("heading", { level: 1, name: "Permissões" })).toBeTruthy();
    await waitFor(() => expect(address()).toBe("/?page=access"));
  },
);

test("quem só tem um módulo sem tela vê que nada está liberado", async () => {
  open("/lancamentos", { ...admin, actions: ["parties.open"] });
  expect(await screen.findByRole("heading", { level: 1, name: "Nenhum módulo liberado" })).toBeTruthy();
  expect(screen.getByText(/Fale com o administrador para solicitar acesso/)).toBeTruthy();
  expect(screen.queryByRole("navigation")).toBeNull();
});

test("o endereço leva só os parâmetros preenchidos da página aberta", () => {
  const reopened = (search: string) => toSearch(fromSearch(search));
  expect(reopened("?page=parties&partyId=p1&outro=1")).toBe("?page=parties&partyId=p1");
  expect(reopened("?page=parties")).toBe("?page=parties");
  expect(reopened("?page=access&partyId=p1")).toBe("?page=access");
});
