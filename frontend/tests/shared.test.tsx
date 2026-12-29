import { readdirSync, readFileSync } from "node:fs";
import { resolve } from "node:path";
import { useState } from "react";
import { act, fireEvent, render, renderHook, waitFor } from "@testing-library/react";
import { afterEach, describe, expect, test, vi } from "vitest";
import { CompanyWorkspace, type CompanyNotice } from "../packages/app/src/CompanyWorkspace";
import { allowedRoute } from "../packages/app/src/menu";
import { fromSearch, useRoute } from "../packages/app/src/navigation";
import {
  ApiError,
  apiUrl,
  companyClient,
  createHttpClient,
  urlPath,
  type ApiClient,
} from "../packages/shared/src/api/http";
import { forgetAllCommands, useIdempotentCommand } from "../packages/shared/src/commands/useIdempotentCommand";
import { hasExtraPlaces, parseDecimal, TYPED_DECIMALS_REFUSAL } from "../packages/shared/src/domain/decimal";
import { counted, pluralOf } from "../packages/shared/src/domain/plural";
import { formatDate, formatDateTime, formatMonth, todayIn } from "../packages/shared/src/format/dates";
import { difference, amountText, figure, minorUnits, money } from "../packages/shared/src/format/money";
import { RouteLink } from "../packages/shared/src/navigation/RouteLink";
import { toSearch, type Route } from "../packages/shared/src/navigation/routes";
import { usePagedRead, type Page } from "../packages/shared/src/reads/usePagedRead";
import { useRead } from "../packages/shared/src/reads/useRead";
import { useCompanySession, usePermission, type Action } from "../packages/shared/src/session/CompanySession";
import { formText } from "../packages/shared/src/ui/forms";
import { brokenStorage } from "./support/brokenStorage";
import { checkNotNull } from "./support/checkNotNull";
import { renderWithCompany } from "./support/renderWithCompany";
import { said, springError } from "./support/serverTexts";

afterEach(() => vi.restoreAllMocks());

describe("decimal", () => {
  test("lê o que se digita em português: vírgula nos centavos, ponto só no milhar", () => {
    const read: [string, string][] = [
      [" 1,25 ", "1.25"],
      ["7", "7"],
      ["0,5", "0.5"],
      ["1500", "1500"],
      ["1.500", "1500"],
      ["1.234,56", "1234.56"],
      ["12.345.678,9", "12345678.9"],
      ["999.999.999.999,99", "999999999999.99"],
      ["999999999999,99", "999999999999.99"],
      ["R$ 1.234,56", "1234.56"],
      ["R$\u00a010", "10"],
    ];
    for (const [typed, value] of read) expect(parseDecimal(typed), typed).toBe(value);
  });
  test("recusa o ambíguo e o malformado, sem adivinhar", () => {
    const doubtful = [
      "1.5",
      "10.50",
      "0.500",
      "012.500",
      "1.23",
      "1234.567",
      "1.2345",
      "1.234.56",
      "1,234.56",
      "1.23,4",
    ];
    const broken = ["", "1,", ",5", "1.", ".500", "-1", "1e3", "1,125", "1,2,3", "x1", "1x", "US$ 1", "1 R$"];
    const long = ["1000000000000", "1.000.000.000.000", "1000000000000,00"];
    for (const bad of [...doubtful, ...broken, ...long]) expect(parseDecimal(bad), bad).toBeNull();
  });
  test("o número bem formado com mais de 2 casas recebe uma recusa própria", () => {
    expect(TYPED_DECIMALS_REFUSAL).toBe("Informe no máximo 2 casas decimais.");
    for (const extra of ["0,125", " 1,0001 ", "1.234,567", "123456789012,123"])
      expect(hasExtraPlaces(extra), extra).toBe(true);
    for (const fine of ["0,12", "1", "abc", "1,", "1e-7", "1234567890123,123", "x0,125", "0,125x", "1.500", "0.125"])
      expect(hasExtraPlaces(fine), fine).toBe(false);
  });
});

test("a palavra acompanha o número", () => {
  expect([0, 1, 2].map((n) => counted(n, "pessoa", "pessoas"))).toEqual(["0 pessoas", "1 pessoa", "2 pessoas"]);
  expect(pluralOf(1, "ela", "todas")).toBe("ela");
});

describe("datas no fuso da empresa", () => {
  const lateNight = new Date("2026-11-29T02:30:00Z");
  test("o dia civil depende do fuso, não do navegador", () => {
    expect(todayIn("America/Sao_Paulo", lateNight)).toBe("2026-11-28");
    expect(todayIn("Asia/Tokyo", lateNight)).toBe("2026-11-29");
  });
  test("data e hora saem no formato da tela", () => {
    expect(formatDateTime("2026-11-29T02:30:05Z", "America/Sao_Paulo")).toBe("28/11/2026, 23:30");
    expect(formatDateTime("2026-11-29T02:30:05Z", "America/Sao_Paulo", true)).toBe("28/11/2026, 23:30:05");
    expect(formatDate("2026-12-01")).toBe("01/12/2026");
    for (const other of ["2026-12", "amanhã", "26-12-01", "a-b-c"]) expect(formatDate(other)).toBe(other);
    expect(formatMonth("2027-01")).toBe("01/2027");
    for (const other of ["", "2027-01-31", "1/2027", "27-01"]) expect(formatMonth(other)).toBe(other);
  });
});

describe("dinheiro", () => {
  test("preserva centavos além do inteiro seguro", () => {
    expect(money("12.5")).toBe("R$\u00a012,50");
    expect(money("7")).toBe("R$\u00a07,00");
    expect(money("-0.05")).toBe("-R$\u00a00,05");
    expect(money("90071992547409.99")).toBe("R$\u00a090.071.992.547.409,99");
    expect(minorUnits("-12.345")).toBe(-1234n);
    expect(figure("1234.5")).toBe("1.234,50");
    expect(figure("-0.05")).toBe("-0,05");
    expect(difference("12367.33", "545.50")).toBe("11821.83");
    expect(difference("100.00", "100.05")).toBe("-0.05");
    expect(difference("-1.00", "9007199254740993.01")).toBe("-9007199254740994.01");
  });
  test("o valor do servidor, com ponto nos centavos, vira o texto que o campo aceita de volta", () => {
    expect(["1234.5", "0.01", "7", ""].map(amountText)).toEqual(["1234,5", "0,01", "7", ""]);
    for (const value of ["1234.5", "0.01", "1500"]) expect(parseDecimal(amountText(value))).toBe(value);
  });
});

/**
 * A tela proibida que o sistema troca pela primeira liberada: o efeito que redireciona pode rodar depois de um clique no
 * menu; aí a tela clicada fica, e o endereço também.
 */
test("o redirecionamento atrasado não desfaz a tela que o menu abriu", () => {
  const view = renderHook(() => useRoute());
  const detail: Route = { page: "parties", partyId: "p1" };
  act(() => view.result.current.navigate({ page: "access" }));
  act(() => view.result.current.replace({ page: "parties" }, detail));
  expect(view.result.current.route).toEqual({ page: "access" });
  expect(window.location.search).toBe("?page=access");
  act(() => view.result.current.replace({ page: "access" }, detail));
  expect(view.result.current.route).toEqual(detail);
  expect(window.location.search).toBe("?page=parties&partyId=p1");
});

describe("rotas na URL", () => {
  const samples: Route[] = [
    { page: "access" },
    { page: "parties" },
    { page: "parties", partyId: "p/1" },
    { page: "parties", partyId: "p/1", editing: true },
    { page: "parties", editing: true },
  ];
  test.each(samples)("ida e volta de %o", (route) => {
    expect(fromSearch(toSearch(route))).toMatchObject(route);
  });
  test("página ausente ou desconhecida abre o painel de quem consulta os relatórios e, sem eles, a primeira liberada", () => {
    const company = (...actions: Action[]) => ({ id: "m", name: "Matriz", groupName: "G", timeZone: "UTC", actions });
    for (const search of ["", "?page=toString", "?page=lancamentos"]) {
      const asked = fromSearch(search);
      expect(allowedRoute(asked, company("parties.open", "payables.open", "reports.open"))).toEqual({
        page: "dashboard",
      });
      expect(allowedRoute(asked, company("parties.open", "payables.open"))).toEqual({ page: "payables" });
      expect(allowedRoute(asked, company("parties.open"))).toEqual({ page: "parties" });
      expect(allowedRoute(asked, company("parties.write"))).toBeNull();
    }
    expect(fromSearch("?page=parties&partyId=&editing=1")).toEqual({ page: "parties" });
  });
  test("a mesma rota não repete a entrada no histórico, e o Voltar restaura a anterior", async () => {
    const view = renderHook(() => useRoute());
    act(() => view.result.current.navigate({ page: "access" }));
    const entries = window.history.length;
    act(() => view.result.current.navigate({ page: "access" }));
    expect(window.history).toHaveLength(entries);
    act(() => view.result.current.navigate({ page: "parties", partyId: "p1" }));
    act(() => window.history.back());
    await waitFor(() => expect(view.result.current.route).toEqual({ page: "access" }));
  });
  test("a tela que fecha um formulário fica no lugar dele no histórico: o Voltar não o reabre", async () => {
    const view = renderHook(() => useRoute());
    act(() => view.result.current.navigate({ page: "parties" }));
    act(() => view.result.current.navigate({ page: "parties", editing: true }));
    const entries = window.history.length;
    act(() => view.result.current.navigate({ page: "parties", partyId: "p1" }, true));
    expect([window.location.search, window.history.length]).toEqual(["?page=parties&partyId=p1", entries]);
    act(() => window.history.back());
    await waitFor(() => expect(view.result.current.route).toEqual({ page: "parties" }));
  });
  test("o link troca de tela sem recarregar, e com uma tecla de outra aba fica por conta do navegador", () => {
    const to: Route = { page: "parties", partyId: "p1" };
    const view = renderWithCompany(<RouteLink to={to}>Papelaria</RouteLink>, { api: vi.fn() });
    const link = view.getByRole("link", { name: "Papelaria" });
    expect(link.getAttribute("href")).toBe("?page=parties&partyId=p1");
    // O jsdom não navega: anota se o link segurou o clique e o segura depois.
    const held = vi.fn();
    const passed = (e: Event) => {
      held(e.defaultPrevented);
      e.preventDefault();
    };
    window.addEventListener("click", passed);
    for (const key of ["ctrlKey", "metaKey", "shiftKey"]) fireEvent.click(link, { [key]: true });
    window.removeEventListener("click", passed);
    expect(held.mock.calls).toEqual([[false], [false], [false]]);
    expect(view.navigate).not.toHaveBeenCalled();
    fireEvent.click(link);
    expect(view.navigate.mock.calls).toEqual([[to]]);
  });
});

test("o aviso da empresa fica na tela nova até ser fechado", async () => {
  const refusals: ((error: ApiError) => void)[] = [];
  // Só a recusa responde: as leituras das telas ficam em curso.
  const api = ((_path: string, method?: string) =>
    new Promise((_, fail) => method === "POST" && refusals.push(fail))) as unknown as ApiClient;
  const company = { id: "matriz", name: "Matriz", groupName: "Grupo", timeZone: "America/Sao_Paulo" };
  const actions: Action[] = ["parties.open", "parties.write", "admin.open"];
  function Opened() {
    const [notice, setNotice] = useState<CompanyNotice | null>(null);
    const { route, navigate, replace } = useRoute();
    const session = { company: { ...company, actions }, accountId: "a", api, navigate };
    return (
      <CompanyWorkspace
        session={session}
        route={route}
        redirect={replace}
        controls={() => null}
        notice={notice}
        setNotice={setNotice}
      />
    );
  }
  window.history.replaceState(null, "", "/?page=parties&editing=true");
  const view = render(<Opened />);
  const press = (name: string) => act(async () => view.getByRole("button", { name }).click());
  const title = () => view.getByRole("heading", { level: 1 });
  /** Envia e sai antes da resposta. */
  const sendAndLeave = async () => {
    fireEvent.change(view.getByLabelText("Nome"), { target: { value: "Cliente Novo" } });
    await press("Salvar parceiro");
    await press("Permissões");
    await press("Sair e descartar");
  };
  await sendAndLeave();
  await act(async () => refusals[0](new ApiError(409, said("Já existe um parceiro com este documento."))));
  const text = "Novo parceiro: operação recusada. Já existe um parceiro com este documento.";
  expect(view.getByRole("alert").textContent).toContain(text);
  // Quem já faz outra coisa não perde o foco para o aviso.
  expect(view.getByRole("alert").contains(document.activeElement)).toBe(false);
  await press("Parceiros");
  expect(title().textContent).toBe("Parceiros");
  expect(view.getByRole("alert").textContent).toContain(text);
  const focus = vi.spyOn(HTMLElement.prototype, "focus");
  await press("Fechar aviso");
  expect(view.queryByRole("alert")).toBeNull();
  // O botão saiu da tela com o foco: ele vai para o título, sem rolar até lá quem está no meio de uma lista.
  expect(document.activeElement).toBe(title());
  expect(focus.mock.calls).toEqual([[{ preventScroll: true }]]);
});

describe("comando idempotente", () => {
  const parse = (raw: unknown) => (typeof raw === "string" ? raw : null);
  /** Se recarregar ou fechar a página agora faria o navegador perguntar antes. */
  const reloadAsks = () => !window.dispatchEvent(new Event("beforeunload", { cancelable: true }));
  test("resposta perdida mantém a intenção; recusa a descarta; clique duplo envia uma vez", async () => {
    const { result } = renderHook(() => useIdempotentCommand("key", parse));
    let outcome = await act(() => result.current.submit("a", () => Promise.reject(Error("rede"))));
    expect(outcome).toMatchObject({ status: "unconfirmed", saved: true });
    expect(reloadAsks()).toBe(false);
    expect(result.current.pending).toBe("a");
    expect(renderHook(() => useIdempotentCommand("key", parse)).result.current.pending).toBe("a");
    outcome = await act(() =>
      result.current.submit("a", () => Promise.reject(new ApiError(409, said("Escolha duas contas diferentes.")))),
    );
    expect(outcome).toMatchObject({ status: "refused", error: { serverMessage: "Escolha duas contas diferentes." } });
    expect(sessionStorage.getItem("key")).toBeNull();
    let calls = 0;
    const slow = () => new Promise((done) => setTimeout(() => done(++calls), 5));
    const both = await act(() => Promise.all([result.current.submit("b", slow), result.current.submit("b", slow)]));
    expect(both.map((o) => o.status)).toEqual(["confirmed", "busy"]);
    expect(calls).toBe(1);
    expect(result.current.pending).toBeNull();
  });
  test("sair apaga os comandos guardados e preserva o resto da aba", () => {
    sessionStorage.setItem('finance.command.["a"]', "1");
    sessionStorage.setItem('finance.command.["b"]', "2");
    sessionStorage.setItem("outra", "3");
    forgetAllCommands();
    expect(Object.keys(sessionStorage)).toEqual(["outra"]);
  });
  test.each(brokenStorage)(
    "com o armazenamento %s, o comando vai uma vez, fica pendente na tela e o formulário não trava",
    async (_, breakStorage) => {
      breakStorage();
      const { result } = renderHook(() => useIdempotentCommand("key", parse));
      const lost = vi.fn(() => Promise.reject(Error("rede")));
      expect((await act(() => result.current.submit("a", lost))).status).toBe("unconfirmed");
      expect(lost).toHaveBeenCalledTimes(1);
      expect([result.current.pending, result.current.busy]).toEqual(["a", false]);
      const outcome = await act(() => result.current.submit("a", () => Promise.resolve("ok")));
      expect(outcome).toEqual({ status: "confirmed", result: "ok" });
      expect(result.current.pending).toBeNull();
      expect(() => forgetAllCommands()).not.toThrow();
    },
  );
  test.each(brokenStorage)(
    "com o armazenamento %s, o comando pendente volta com a tela, e recarregar pergunta antes até ele se resolver",
    async (_, breakStorage) => {
      breakStorage();
      const lost = () => Promise.reject(Error("rede"));
      const screen = renderHook(() => useIdempotentCommand("key", parse));
      expect(await act(() => screen.result.current.submit("a", lost))).toMatchObject({ saved: false });
      // A tela, a empresa ou a permissão mudou: o formulário saiu, e o comando não.
      screen.unmount();
      expect(reloadAsks()).toBe(true);
      const { result } = renderHook(() => useIdempotentCommand("key", parse));
      expect(result.current.pending).toBe("a");
      await act(() => result.current.submit("a", () => Promise.resolve("ok")));
      expect([result.current.pending, reloadAsks()]).toEqual([null, false]);
      // Quem sai da conta não deixa comando para a próxima pessoa.
      await act(() => result.current.submit("b", lost));
      act(() => forgetAllCommands());
      expect(reloadAsks()).toBe(false);
      expect(renderHook(() => useIdempotentCommand("key", parse)).result.current.pending).toBeNull();
    },
  );

  test("com espaço de novo, o reenvio guarda o comando no navegador, e recarregar já não pergunta", async () => {
    const full = vi.spyOn(Storage.prototype, "setItem").mockImplementation(() => {
      throw new DOMException("Sem espaço", "QuotaExceededError");
    });
    const lost = () => Promise.reject(Error("rede"));
    const { result } = renderHook(() => useIdempotentCommand("key", parse));
    expect(await act(() => result.current.submit("a", lost))).toMatchObject({ saved: false });
    full.mockRestore();
    expect(await act(() => result.current.submit("a", lost))).toMatchObject({ saved: true });
    expect(reloadAsks()).toBe(false);
  });
  test.each([["normal", () => {}], ...brokenStorage] as typeof brokenStorage)(
    "com o armazenamento %s, a resposta atrasada de um comando não apaga o mais novo",
    async (_, prepare) => {
      prepare();
      let answer: (value: string) => void = () => {};
      const old = renderHook(() => useIdempotentCommand("key", parse));
      let late: Promise<unknown> = Promise.resolve();
      act(() => void (late = old.result.current.submit("a", () => new Promise((done) => (answer = done)))));
      const newer = renderHook(() => useIdempotentCommand("key", parse));
      await act(() => newer.result.current.submit("b", () => Promise.reject(Error("rede"))));
      await act(async () => {
        answer("ok");
        await late;
      });
      expect(renderHook(() => useIdempotentCommand("key", parse)).result.current.pending).toBe("b");
      forgetAllCommands();
    },
  );

  test("a intenção fica codificada no armazenamento, e o que não se lê é ignorado", async () => {
    const { result } = renderHook(() => useIdempotentCommand("coded", parse));
    await act(() => result.current.submit('<a "b">', () => Promise.reject(Error("rede"))));
    expect(sessionStorage.getItem("coded")).toBe(encodeURIComponent(JSON.stringify('<a "b">')));
    for (const broken of ["%", "{"]) {
      sessionStorage.setItem("broken", broken);
      expect(renderHook(() => useIdempotentCommand("broken", parse)).result.current.pending).toBeNull();
    }
  });
  test("intenção fora do formato não chega ao armazenamento nem ao servidor", async () => {
    const { result } = renderHook(() => useIdempotentCommand("odd", parse));
    const send = vi.fn();
    const outcome = await act(() => result.current.submit(42 as unknown as string, send));
    expect(outcome).toMatchObject({ status: "refused", error: { status: 400 } });
    expect(send).not.toHaveBeenCalled();
    expect(sessionStorage.getItem("odd")).toBeNull();
  });
});

describe("leituras", () => {
  test("refresh mantém o valor na tela até a nova leitura; reload volta a consultar", async () => {
    let answer = "v1";
    let release = () => {};
    const api = <T,>() =>
      new Promise<T>((done) => {
        const value = answer;
        release = () => done(value as T);
      });
    const { result } = renderHook(() => useRead<string>(api, "path"));
    act(() => release());
    await waitFor(() => expect(result.current.value).toBe("v1"));
    answer = "v2";
    act(() => result.current.refresh());
    expect(result.current.value).toBe("v1");
    act(() => release());
    await waitFor(() => expect(result.current.value).toBe("v2"));
    act(() => result.current.reload());
    expect(result.current.value).toBeNull();
  });

  test("a resposta atrasada de um caminho anterior, boa ou ruim, é descartada", async () => {
    const pending: Record<string, { done: (value: string) => void; fail: (error: Error) => void }> = {};
    const api = ((path: string) =>
      new Promise((done, fail) => (pending[path] = { done, fail }))) as unknown as ApiClient;
    const view = renderHook(({ path }: { path: string | null }) => useRead<string>(api, path), {
      initialProps: { path: "a" } as { path: string | null },
    });
    view.rerender({ path: "b" });
    view.rerender({ path: "c" });
    await act(async () => {
      pending.a.done("de a");
      pending.b.fail(Error("de b"));
      pending.c.done("de c");
    });
    expect(view.result.current.value).toBe("de c");
    view.rerender({ path: null });
    expect(view.result.current.value).toBeNull();
  });

  test("a recusa com o motivo do servidor guarda o motivo; a lista paginada fica de pé, vazia e com o aviso", async () => {
    const refuse = (status: number, message?: string) => () =>
      Promise.reject(message ? new ApiError(status, said(message)) : new ApiError(status));
    const filter = renderHook(() => useRead<string>(refuse(400, "Busque com até 100 caracteres"), "path"));
    await waitFor(() => expect(filter.result.current.value).toBe("error"));
    expect(filter.result.current.refusal).toBe("Busque com até 100 caracteres");
    for (const [status, message] of [
      [500, "Dados inválidos"],
      [403, "Pessoa não encontrada"],
      [400, undefined],
    ] as const) {
      const other = renderHook(() => useRead<string>(refuse(status, message), "path"));
      await waitFor(() => expect(other.result.current.value).toBe("error"));
      expect(other.result.current.refusal).toBeNull();
    }
    const paged = renderHook(() =>
      usePagedRead<{ id: string }>(refuse(400, "Informe um período entre 2000 e 2100."), "list"),
    );
    await waitFor(() => expect(paged.result.current.items).toEqual([]));
    expect(render(<>{paged.result.current.nav}</>).getByRole("alert").textContent).toBe(
      "Informe um período entre 2000 e 2100.",
    );
    const failed = renderHook(() => usePagedRead<{ id: string }>(refuse(503), "list"));
    await waitFor(() => expect(failed.result.current.items).toBe("error"));
  });

  test("a última página traz o que vem além dos itens, e some com a recusa e com a falha da primeira", async () => {
    type Line = { id: string };
    type Statement = Page<Line> & { closing: string };
    const answers: Record<string, () => Promise<Statement>> = {
      ok: async () => ({ items: [{ id: "1" }], next: "c", closing: "10.00" }),
      "ok?after=c": async () => ({ items: [{ id: "2" }], next: null, closing: "12.00" }),
      recusada: () => Promise.reject(new ApiError(400, said("Informe um período entre 2000 e 2100."))),
      falha: () => Promise.reject(new ApiError(503)),
    };
    const api = ((path: string) => answers[path]()) as unknown as ApiClient;
    const { result, rerender } = renderHook(({ path }) => usePagedRead<Line, Statement>(api, path), {
      initialProps: { path: "ok" as string | null },
    });
    expect(result.current.page).toBeNull();
    await waitFor(() => expect(result.current.page?.closing).toBe("10.00"));
    const nav = render(<>{result.current.nav}</>);
    act(() => nav.getByRole("button", { name: "Mostrar mais" }).click());
    // Como os itens, a página anterior fica na tela até a resposta.
    expect(result.current.page?.closing).toBe("10.00");
    await waitFor(() => expect(result.current.page?.closing).toBe("12.00"));
    for (const path of ["recusada", "ok", "falha", "ok", null]) {
      rerender({ path });
      await waitFor(() => expect(result.current.page?.closing).toBe(path === "ok" ? "10.00" : undefined));
    }
    expect(result.current.page).toBeNull();
  });

  test("a página seguinte recusada recomeça a lista da primeira, sem apagar o que estava na tela", async () => {
    const asked: string[] = [];
    const api = ((path: string) => {
      asked.push(path);
      if (path.includes("after=")) return Promise.reject(new ApiError(400, said("Página inválida")));
      return Promise.resolve({ items: [{ id: "leitura " + asked.length }], next: "c" });
    }) as unknown as ApiClient;
    const { result } = renderHook(() => usePagedRead<{ id: string }>(api, "list"));
    await waitFor(() => expect(result.current.items).toEqual([{ id: "leitura 1" }]));
    const seen: unknown[] = [];
    const nav = render(<>{result.current.nav}</>);
    act(() => nav.getByRole("button", { name: "Mostrar mais" }).click());
    await waitFor(() => {
      seen.push(result.current.items);
      expect(result.current.items).toEqual([{ id: "leitura 3" }]);
    });
    expect(seen).not.toContainEqual([]);
    expect([result.current.refusal, result.current.more, result.current.loading]).toEqual([null, true, false]);
    expect(asked).toEqual(["list", "list?after=c", "list"]);
  });

  describe("a lista que recomeça", () => {
    const NOTICE = "A lista mudou e recomeçou do início.";
    /** A lista na tela. A página seguinte é recusada ou, com [fits], não se encaixa; [first] responde a primeira. */
    async function restarting(first: (read: number) => unknown, fits?: () => boolean) {
      let reads = 0;
      const api = (async (path: string) => {
        if (!path.includes("after=")) return first(++reads);
        if (!fits) throw new ApiError(400, said("Página inválida"));
        return { items: [{ id: "outra" }], next: null };
      }) as unknown as ApiClient;
      const List = ({ path }: { path: string }) => {
        const { items, nav } = usePagedRead<{ id: string }>(api, path, 0, fits);
        return (
          <>
            <p data-testid="items">{Array.isArray(items) ? items.map(({ id }) => id).join() : items}</p>
            {nav}
          </>
        );
      };
      const view = render(<List path="list" />);
      const region = checkNotNull(view.container.querySelector("[aria-live]"), "região do aviso");
      const more = async () => {
        const button = await view.findByRole("button", { name: "Mostrar mais" });
        button.focus();
        await act(async () => button.click());
      };
      return {
        region,
        more,
        items: () => view.getByTestId("items").textContent,
        show: (path: string) => view.rerender(<List path={path} />),
      };
    }
    const page = (read: number, next: string | null = "c") => ({ items: [{ id: "leitura " + read }], next });

    test.each([
      ["recusada", undefined],
      ["que não se encaixa", () => false],
    ])("pela página %s, diz isso numa região que já estava na tela, e de novo a cada vez", async (_why, fits) => {
      let arrive: () => void = () => undefined;
      const { region, more, items, show } = await restarting(
        (read) => (read === 3 ? new Promise((done) => (arrive = () => done(page(read)))) : page(read)),
        fits,
      );
      expect(region.textContent).toBe("");
      await more();
      expect([items(), region.textContent]).toEqual(["leitura 2", NOTICE]);
      // Pedir outra página cala o aviso: só assim o próximo é anunciado. As linhas antigas não são chamadas de novas.
      await more();
      expect([items(), region.textContent]).toEqual(["leitura 2", ""]);
      await act(async () => arrive());
      expect([items(), region.textContent]).toEqual(["leitura 3", NOTICE]);
      expect(region.isConnected).toBe(true);
      await act(async () => show("outra"));
      expect(region.textContent).toBe("");
    });

    test("sem botão na lista nova, o foco vai para o aviso", async () => {
      const { region, more } = await restarting((read) => page(read, read === 1 ? "c" : null));
      await more();
      expect(region.textContent).toBe(NOTICE);
      expect(document.activeElement).toBe(region);
    });

    test("quando a primeira página falha, o aviso não aparece", async () => {
      const { region, more, items } = await restarting((read) => {
        if (read > 1) throw new ApiError(503);
        return page(read);
      });
      await more();
      expect([items(), region.textContent]).toEqual(["error", ""]);
    });
  });

  /** Uma lista de duas páginas por filtro; [held] guarda o que ainda não respondeu. */
  function pages() {
    const asked: string[] = [];
    const held: Record<string, { answer: () => void; fail: () => void }> = {};
    const hold = new Set<string>();
    const api = ((path: string) => {
      asked.push(path);
      const page = { items: [{ id: path }], next: path.includes("after=") ? null : "c&1" };
      if (!hold.delete(path)) return Promise.resolve(page);
      return new Promise((done, fail) => (held[path] = { answer: () => done(page), fail: () => fail(Error("rede")) }));
    }) as unknown as ApiClient;
    const view = renderHook(({ path, version }) => usePagedRead<{ id: string }>(api, path, version), {
      initialProps: { path: "list?q=a", version: 0 },
    });
    const press = (name: string) => {
      const nav = render(<>{view.result.current.nav}</>);
      act(() => nav.getByRole("button", { name }).click());
      nav.unmount();
    };
    const list = () => {
      const { items, ...rest } = view.result.current;
      return { items: Array.isArray(items) ? items.map(({ id }) => id) : items, ...rest };
    };
    return { asked, held, hold, view, press, list };
  }

  test("Mostrar mais junta a página seguinte à lista, e some na última", async () => {
    const { asked, view, press, list } = pages();
    await waitFor(() => expect(list().items).toEqual(["list?q=a"]));
    press("Mostrar mais");
    expect([list().items, list().loading]).toEqual([["list?q=a"], true]);
    await waitFor(() => expect(list().items).toEqual(["list?q=a", "list?q=a&after=c%261"]));
    // O botão saiu da tela com o foco: ele vai para o fim da lista, e não para o começo da página.
    const focus = vi.spyOn(HTMLElement.prototype, "focus");
    const end = render(<>{list().nav}</>);
    expect(end.queryByRole("button")).toBeNull();
    expect(document.activeElement).toBe(end.getByText("Fim da lista."));
    // Sem rolar até lá: as linhas novas continuam onde o botão estava.
    expect(focus).toHaveBeenCalledWith({ preventScroll: true });
    focus.mockRestore();
    end.unmount();
    expect(asked).toEqual(["list?q=a", "list?q=a&after=c%261"]);
    // Um comando confirmado relê a lista do começo.
    view.rerender({ path: "list?q=a", version: 1 });
    await waitFor(() => expect(list().items).toEqual(["list?q=a"]));
    expect(render(<>{list().nav}</>).queryByText("Fim da lista.")).toBeNull();
  });

  test("o filtro novo volta à primeira página e mantém a lista na tela até a resposta", async () => {
    const { asked, held, hold, view, press, list } = pages();
    await waitFor(() => expect(list().loading).toBe(false));
    press("Mostrar mais");
    await waitFor(() => expect(list().items).toHaveLength(2));
    hold.add("list?q=b");
    view.rerender({ path: "list?q=b", version: 0 });
    expect([list().items, list().loading]).toEqual([["list?q=a", "list?q=a&after=c%261"], true]);
    await act(async () => held["list?q=b"].answer());
    expect([list().items, list().loading]).toEqual([["list?q=b"], false]);
    expect(asked.slice(2)).toEqual(["list?q=b"]);
  });

  test("voltar a um filtro anterior começa da primeira página, e não da última que ele mostrou", async () => {
    const { asked, view, press, list } = pages();
    await waitFor(() => expect(list().loading).toBe(false));
    press("Mostrar mais");
    await waitFor(() => expect(list().items).toHaveLength(2));
    view.rerender({ path: "list?q=b", version: 0 });
    await waitFor(() => expect(list().items).toEqual(["list?q=b"]));
    view.rerender({ path: "list?q=a", version: 0 });
    await waitFor(() => expect(list().items).toEqual(["list?q=a"]));
    expect(asked).toEqual(["list?q=a", "list?q=a&after=c%261", "list?q=b", "list?q=a"]);
  });

  test("o registro que mudou de página entre uma leitura e outra aparece uma vez, como está agora", async () => {
    const answers: Record<string, unknown> = {
      list: {
        items: [
          { id: "1", name: "Alfa" },
          { id: "2", name: "Beta" },
        ],
        next: "c",
      },
      "list?after=c": {
        items: [
          { id: "2", name: "Yankee" },
          { id: "3", name: "Zulu" },
        ],
        next: null,
      },
    };
    const api = (async (path: string) => answers[path]) as unknown as ApiClient;
    const { result } = renderHook(() => usePagedRead<{ id: string; name: string }>(api, "list"));
    const names = () => Array.isArray(result.current.items) && result.current.items.map(({ name }) => name);
    await waitFor(() => expect(names()).toEqual(["Alfa", "Beta"]));
    const nav = render(<>{result.current.nav}</>);
    act(() => nav.getByRole("button", { name: "Mostrar mais" }).click());
    await waitFor(() => expect(names()).toEqual(["Alfa", "Yankee", "Zulu"]));
  });

  test("a página seguinte que falha não tira a lista da tela, e a nova tentativa lê só ela", async () => {
    const { asked, held, hold, press, list } = pages();
    await waitFor(() => expect(list().loading).toBe(false));
    const next = "list?q=a&after=c%261";
    hold.add(next);
    press("Mostrar mais");
    await act(async () => held[next].fail());
    expect(list().items).toEqual(["list?q=a"]);
    const failed = render(<>{list().nav}</>);
    expect(failed.getByRole("alert").textContent).toContain("Não foi possível mostrar mais.");
    failed.unmount();
    press("Mostrar mais");
    await waitFor(() => expect(list().items).toEqual(["list?q=a", next]));
    expect(asked).toEqual(["list?q=a", next, next]);
  });
});

describe("porta para o servidor", () => {
  const client = (onAccessLost: (path: string) => void = () => {}) =>
    createHttpClient({ token: () => Promise.resolve("t"), onAccessLost });
  const reply = (status: number, body: BodyInit | null) =>
    vi.spyOn(globalThis, "fetch").mockResolvedValueOnce(new Response(body, { status }));

  test("a mensagem do domínio vem só do corpo do contrato; o corpo padrão do servidor usa o texto da tela", async () => {
    const lost = vi.fn();
    const api = client(lost);
    reply(409, JSON.stringify({ error: said("Escolha duas contas diferentes.") }));
    await expect(api("x")).rejects.toMatchObject({ status: 409, message: "Escolha duas contas diferentes." });
    expect(lost).not.toHaveBeenCalled();
    reply(403, JSON.stringify(springError));
    await expect(api("x")).rejects.toMatchObject({ status: 403, message: "Acesso negado.", serverMessage: undefined });
    expect(lost).toHaveBeenCalledWith("x");
    for (const body of ["não é json", "null", JSON.stringify({ error: 1 })]) {
      reply(500, body);
      await expect(api("x")).rejects.toMatchObject({ message: "Operação indisponível.", serverMessage: undefined });
    }
  });

  test("o pedido leva o token e o corpo, dentro da empresa, e a resposta vazia vira indefinido", async () => {
    const fetch = reply(204, null);
    const api = companyClient(client(), "matriz/1");
    await expect(api("administration/people/p1", "PUT", { name: "Maria" })).resolves.toBeUndefined();
    const [url, init] = fetch.mock.calls[0];
    expect(url).toBe("/api/companies/matriz%2F1/administration/people/p1");
    expect(init).toMatchObject({ method: "PUT", body: '{"name":"Maria"}' });
    expect(new Headers(init?.headers).get("Authorization")).toBe("Bearer t");
    expect(urlPath("administration", "people", "a/b c")).toBe("administration/people/a%2Fb%20c");
  });

  test("o pedido nunca sai de /api/ na própria origem", async () => {
    expect(apiUrl("companies/a/administration?q=1..2")).toBe("/api/companies/a/administration?q=1..2");
    for (const path of ["companies/a/../../auth", "../x", "companies/%2e%2e/x"])
      expect(() => apiUrl(path)).toThrow(ApiError);
    const fetch = vi.spyOn(globalThis, "fetch");
    await expect(client()("../auth")).rejects.toMatchObject({ status: 400 });
    expect(fetch).not.toHaveBeenCalled();
  });
});

test("a permissão é a que a empresa anuncia, inclusive o campo protegido", () => {
  const Shown = () => <p>{String([usePermission("parties.data.contacts"), usePermission("parties.write")])}</p>;
  const view = renderWithCompany(<Shown />, { api: vi.fn(), actions: ["parties.open", "parties.data.contacts"] });
  expect(view.getByText("true,false")).toBeTruthy();
});

test("a tela fora de uma empresa é erro de montagem, e o arquivo no lugar do texto vira vazio", () => {
  vi.spyOn(console, "error").mockImplementation(() => {});
  expect(() => renderHook(() => useCompanySession())).toThrow("Tela fora de uma empresa");
  const data = new FormData();
  data.set("file", new File(["x"], "x.txt"));
  data.set("name", "Maria");
  expect(["file", "name", "none"].map((name) => formText(data, name))).toEqual(["", "Maria", ""]);
});

describe("estilo", () => {
  const packages = resolve(__dirname, "../packages");
  const read = (file: string) => readFileSync(resolve(packages, file), "utf8");
  const flat = (file: string) => read(file).replace(/\s+/g, " ");
  const files = (extension: string) =>
    readdirSync(packages, { recursive: true, encoding: "utf8" }).filter(
      (file) => file.endsWith(extension) && !file.includes("node_modules"),
    );

  test("o campo recusado tem a borda de erro do base.css, sem regra repetida nos contextos", () => {
    expect(flat("shared/src/ui/base.css")).toContain(
      ':is(input, select, textarea)[aria-invalid="true"] { border-color: var(--refusal); }',
    );
    expect(flat("shared/src/ui/base.css")).toContain(".field-refusal {");
    expect(files(".css").filter((file) => !/base\.css$/.test(file) && read(file).includes("aria-invalid"))).toEqual([]);
  });

  test("a tela chama quem acessa de pessoa, e nunca de usuário", () => {
    const sources = [...files(".tsx"), ...files(".ts")];
    expect(sources.filter((file) => /usu[áa]ri[oa]/i.test(read(file)))).toEqual([]);
  });

  test("toda tabela rola na própria caixa e a célula não parte palavra", () => {
    expect(flat("shared/src/ui/base.css")).toContain(
      "td, th { text-align: left; vertical-align: baseline; padding: 0.65rem 0.85rem; border-bottom: 1px solid var(--edge); overflow-wrap: normal; }",
    );
    const tables = files(".tsx").filter((file) => read(file).includes("<table"));
    expect(tables.length).toBeGreaterThan(0);
    expect(tables.filter((file) => !/className="table-scroll"[^>]*>\s*<table/.test(read(file)))).toEqual([]);
    expect(flat("shared/src/ui/base.css")).toContain(".table-scroll { overflow-x: auto;");
    // A largura mínima é de cada tabela: a estreita não rola no celular à toa.
    expect(flat("shared/src/ui/base.css")).toContain("table { width: 100%; border-collapse: collapse; }");
  });

  /** A razão de contraste da WCAG entre duas cores `#rrggbb`. */
  function contrast(...colors: [string, string]) {
    const [light, dark] = colors
      .map((color) => {
        const [r, g, b] = [1, 3, 5].map((at) => {
          const channel = parseInt(color.slice(at, at + 2), 16) / 255;
          return channel <= 0.04045 ? channel / 12.92 : ((channel + 0.055) / 1.055) ** 2.4;
        });
        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
      })
      .sort((a, b) => b - a);
    return (light + 0.05) / (dark + 0.05);
  }

  test("todo texto se lê sobre todo fundo, e a borda do campo se vê no cartão", () => {
    const tokens = Object.fromEntries(
      [...read("shared/src/ui/base.css").matchAll(/--([a-z-]+): (#[0-9a-f]{6});/g)].map(([, name, color]) => [
        name,
        color,
      ]),
    );
    const low = (names: string[], grounds: string[], least: number) =>
      names.flatMap((name) =>
        grounds.filter((ground) => contrast(tokens[name], tokens[ground]) < least).map((ground) => `${name}/${ground}`),
      );
    const grounds = ["canvas", "bar", "panel", "panel-inset", "field"];
    expect(low(["text", "muted", "link", "accent", "refusal"], grounds, 4.5)).toEqual([]);
    expect(low(["control-edge"], ["canvas", "bar", "panel", "panel-inset"], 3)).toEqual([]);
    // O campo só para leitura usa as cores testadas aqui; o Chrome apagaria o seletor desabilitado em 30%.
    expect(flat("access/src/administration.css")).toContain(
      ".ua-form :is(input[readonly], select:disabled) { color: var(--muted); background: var(--panel-inset); opacity: 1; }",
    );
  });

  test("todo seletor de classe tem quem o use", () => {
    const sources = files(".tsx").map(read).join("\n");
    const classes = new Set(files(".css").flatMap((file) => read(file).match(/\.[a-z][a-z-]+/g) ?? []));
    expect(classes.size).toBeGreaterThan(20);
    const unused = [...classes].filter((name) => !new RegExp(`["' ]${name.slice(1)}["' ]`).test(sources));
    expect(unused).toEqual([]);
  });
});
