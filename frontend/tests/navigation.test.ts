import { createElement } from "react";
import { render, screen, waitFor } from "@testing-library/react";
import { expect, test, vi } from "vitest";
import { AppShell } from "../packages/app/src/AppShell";
import { fromSearch } from "../packages/app/src/navigation";
import { toSearch } from "../packages/shared/src/navigation/routes";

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

test("quem não abre módulo nenhum vê que nada está liberado", async () => {
  open("/lancamentos", { ...admin, actions: ["parties.write"] });
  expect(await screen.findByRole("heading", { level: 1, name: "Nenhum módulo liberado" })).toBeTruthy();
  expect(screen.getByText(/Fale com o administrador para solicitar acesso/)).toBeTruthy();
  expect(screen.queryByRole("navigation")).toBeNull();
});

test("o endereço leva só os parâmetros preenchidos da página aberta", () => {
  const reopened = (search: string) => toSearch(fromSearch(search));
  expect(reopened("?page=parties&partyId=p1&outro=1")).toBe("?page=parties&partyId=p1");
  expect(reopened("?page=parties&editing=true")).toBe("?page=parties&editing=true");
  expect(reopened("?page=parties&editing=sim")).toBe("?page=parties");
  expect(reopened("?page=access&partyId=p1")).toBe("?page=access");
  expect(reopened("?page=chart&form=account&id=a1&outro=1")).toBe("?page=chart&form=account&id=a1");
  expect(reopened("?page=chart&form=group&id=")).toBe("?page=chart&form=group");
  expect(reopened("?page=chart&form=outro&id=a1")).toBe("?page=chart");
  const statement = "?page=treasury&accountId=c1&from=2026-11-01&until=2026-11-30";
  expect(reopened(statement + "&transferId=t1&form=outro")).toBe(statement);
  expect(reopened(statement + "&form=reversal")).toBe(statement);
  expect(reopened(statement + "&form=reversal&transferId=t1")).toBe(
    "?page=treasury&accountId=c1&form=reversal&transferId=t1&from=2026-11-01&until=2026-11-30",
  );
  expect(reopened("?page=treasury&from=2026-11-01&form=reversal&transferId=t1")).toBe("?page=treasury");
  expect(reopened("?page=treasury&form=account&accountId=c1&from=2026-11-01")).toBe(
    "?page=treasury&form=account&accountId=c1",
  );
  expect(reopened("?page=treasury&form=transfer&accountId=c1")).toBe("?page=treasury&form=transfer");
  expect(reopened("?page=incomeStatement&regime=cash&period=2026-11&from=2026-01")).toBe(
    "?page=incomeStatement&regime=cash&period=2026-11",
  );
  expect(reopened("?page=cashFlow&from=2026-11-01&until=2026-12-31&period=2026")).toBe(
    "?page=cashFlow&from=2026-11-01&until=2026-12-31",
  );
  expect(reopened("?page=dashboard&month=2026-11&period=2026")).toBe("?page=dashboard&month=2026-11");
  // A competência é o padrão, e o regime que não existe também cai nela.
  for (const regime of ["accrual", "outro"])
    expect(reopened("?page=incomeStatement&period=2026&regime=" + regime)).toBe("?page=incomeStatement&period=2026");
});

test.each(["payables", "receivables"])("os endereços dos títulos levam só o que cada tela usa: %s", (page) => {
  const list = "?page=" + page;
  const record = list + "&titleId=t1";
  const reopened = (search: string) => toSearch(fromSearch(search));
  expect(reopened(list + "&settlementId=s1&form=outro")).toBe(list);
  expect(reopened(list + "&form=settlement")).toBe(list);
  expect(reopened(list + "&form=title&settlementId=s1")).toBe(list + "&form=title");
  expect(reopened(record + "&settlementId=s1")).toBe(record);
  for (const form of ["title", "settlement", "cancellation"])
    expect(reopened(record + "&form=" + form + "&settlementId=s1")).toBe(record + "&form=" + form);
  expect(reopened(record + "&form=reversal")).toBe(record);
  expect(reopened(record + "&form=reversal&settlementId=s1")).toBe(record + "&form=reversal&settlementId=s1");
});
