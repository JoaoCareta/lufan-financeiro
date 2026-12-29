import { act, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { describe, expect, test, vi } from "vitest";
import { AppShell } from "../packages/app/src/AppShell";
import { allowedRoute, visibleMenu } from "../packages/app/src/menu";
import { ApiError } from "../packages/shared/src/api/http";
import type { Company } from "../packages/shared/src/session/CompanySession";
import { checkNotNull } from "./support/checkNotNull";

const matriz: Company = {
  id: "matriz",
  name: "Matriz",
  groupName: "Grupo Demonstração",
  timeZone: "America/Sao_Paulo",
  actions: ["admin.open"],
};
const filial: Company = { ...matriz, id: "filial", name: "Filial", groupName: "Outro grupo" };

/** Responde ao contexto com as [companies] de agora e à administração com um diretório vazio. */
function serve(companies: () => Company[]) {
  const fetch = vi.fn(async (path: string) =>
    Response.json(
      path === "/api/me/context"
        ? { accountId: "a", companies: companies() }
        : { modules: [], profiles: [], items: [], next: null },
    ),
  );
  vi.stubGlobal("fetch", fetch);
  return fetch;
}

const shell = (logout = () => {}) => render(<AppShell token={async () => "jwt"} logout={logout} />);
const focus = () => act(async () => window.dispatchEvent(new Event("focus")));
const picker = () => screen.getByLabelText<HTMLSelectElement>("Empresa");
const choose = (id: string) => act(async () => fireEvent.change(picker(), { target: { value: id } }));

test("o cabeçalho diz o sistema, o grupo, a empresa e a tela aberta, e o Sair encerra", async () => {
  serve(() => [matriz]);
  const logout = vi.fn();
  shell(logout);
  const banner = () => within(screen.getByRole("banner"));
  expect(banner().getByText("Lufan Financeiro")).toBeTruthy();
  expect(screen.getByRole("heading", { level: 1, name: "Carregando…" })).toBeTruthy();
  const menu = within(await screen.findByRole("navigation", { name: "Menu principal" }));
  expect(menu.getByRole("button", { name: "Permissões", current: "page" })).toBeTruthy();
  expect(screen.getByRole("heading", { level: 1, name: "Permissões" })).toBeTruthy();
  expect(
    banner()
      .getAllByRole("definition")
      .map((dd) => dd.textContent),
  ).toEqual(["Grupo Demonstração", "Matriz"]);
  expect(screen.queryByLabelText("Empresa")).toBeNull();
  fireEvent.click(banner().getByRole("button", { name: "Sair" }));
  expect(logout).toHaveBeenCalledOnce();
});

/** A tela proibida aberta pelo endereço troca o endereço pelo da tela aberta, sem entrada nova no histórico. */
test("a tela proibida aberta pelo endereço troca o endereço pelo da tela que abriu", async () => {
  window.history.replaceState(null, "", "/?page=parties&partyId=p1");
  const entries = window.history.length;
  serve(() => [matriz]);
  shell();
  expect(await screen.findByRole("button", { name: "Permissões", current: "page" })).toBeTruthy();
  await waitFor(() => expect(window.location.search).toBe("?page=access"));
  expect(window.history).toHaveLength(entries);
});

test("quem tem várias empresas escolhe uma, troca pelo cabeçalho, e a escolha volta na próxima vez", async () => {
  let companies = [matriz, filial];
  const fetch = serve(() => companies);
  const groupAtSignOut = () =>
    within(checkNotNull(screen.getByRole("button", { name: "Sair" }).parentElement, "grupo do botão Sair")).getByRole(
      "definition",
    ).textContent;
  const view = shell();
  expect(await screen.findByRole("heading", { level: 1, name: "Escolha uma empresa" })).toBeTruthy();
  // Nenhuma aparece como escolhida antes da hora.
  expect(picker().value).toBe("");
  await choose("matriz");
  expect(groupAtSignOut()).toBe("Grupo Demonstração");
  await choose("filial");
  expect(groupAtSignOut()).toBe("Outro grupo");
  expect(fetch.mock.calls.map(([path]) => path)).toContain("/api/companies/filial/administration");
  view.unmount();
  shell();
  await screen.findByRole("heading", { level: 1, name: "Permissões" });
  expect(picker().value).toBe("filial");
  // A empresa lembrada deixou de estar liberada: a tela volta a perguntar.
  companies = [matriz, { ...filial, id: "nova", name: "Nova" }];
  await focus();
  expect(await screen.findByRole("heading", { level: 1, name: "Escolha uma empresa" })).toBeTruthy();
  companies = [];
  await focus();
  expect(await screen.findByRole("heading", { level: 1, name: "Nenhuma empresa liberada" })).toBeTruthy();
  expect(screen.getByText("Fale com o administrador para solicitar acesso.")).toBeTruthy();
});

test("um valor adulterado no navegador não escolhe empresa", async () => {
  for (const storage of [localStorage, sessionStorage]) storage.setItem("finance.company.a", "de-outro-grupo");
  serve(() => [matriz, filial]);
  shell();
  expect(await screen.findByRole("heading", { level: 1, name: "Escolha uma empresa" })).toBeTruthy();
  // A limpeza vem logo depois de o aviso aparecer.
  await waitFor(() =>
    expect([localStorage, sessionStorage].map((storage) => storage.getItem("finance.company.a"))).toEqual([null, null]),
  );
});

test("sessão encerrada e conta suspensa não mostram empresa nenhuma", async () => {
  const token = vi.fn(async () => "jwt");
  token.mockRejectedValueOnce(new ApiError(401));
  const app = render(<AppShell token={token} logout={() => {}} />);
  expect(await screen.findByRole("heading", { level: 1, name: "Sua sessão terminou" })).toBeTruthy();
  app.unmount();
  vi.stubGlobal(
    "fetch",
    vi.fn(async () => new Response("", { status: 403 })),
  );
  render(<AppShell token={token} logout={() => {}} />);
  expect(await screen.findByRole("heading", { level: 1, name: "Acesso negado" })).toBeTruthy();
});

describe("menu pelas permissões", () => {
  const having = (actions: Company["actions"]) => ({ ...matriz, actions });

  test("cada item aparece só com a permissão que o abre, e Permissões fica por último", () => {
    const pages = (actions: Company["actions"]) => visibleMenu(having(actions)).map((entry) => entry.page);
    expect(pages(["admin.open"])).toEqual(["access"]);
    expect(pages(["parties.open", "parties.write"])).toEqual(["parties"]);
    expect(pages(["admin.open", "parties.open"])).toEqual(["parties", "access"]);
    expect(pages(["admin.open", "chart.open", "parties.open", "treasury.open"])).toEqual([
      "treasury",
      "parties",
      "chart",
      "access",
    ]);
    expect(pages(["treasury.open", "receivables.open", "payables.open"])).toEqual([
      "payables",
      "receivables",
      "treasury",
    ]);
    expect(pages(["parties.open", "reports.open", "treasury.open"])).toEqual([
      "dashboard",
      "treasury",
      "incomeStatement",
      "cashFlow",
      "parties",
    ]);
    expect(pages(["parties.write"])).toEqual([]);
  });

  test("a rota sem permissão vira a primeira liberada, ou nenhuma", () => {
    expect(allowedRoute({ page: "access" }, having(["admin.open"]))).toEqual({ page: "access" });
    expect(allowedRoute({ page: "parties", partyId: "p1" }, having(["admin.open"]))).toEqual({ page: "access" });
    expect(allowedRoute({ page: "access" }, having(["admin.open", "parties.open"]))).toEqual({ page: "access" });
    expect(allowedRoute({ page: "access" }, having(["parties.open"]))).toEqual({ page: "parties" });
    expect(allowedRoute({ page: "access" }, having(["parties.write"]))).toBeNull();
  });
});
