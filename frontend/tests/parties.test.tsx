import { act, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { describe, expect, test, vi } from "vitest";
import { AppShell } from "../packages/app/src/AppShell";
import { usePartyOptions } from "../packages/parties/src";
import { ApiError } from "../packages/shared/src/api/http";
import { checkNotNull } from "./support/checkNotNull";
import { renderWithCompany } from "./support/renderWithCompany";
import { refuse, said } from "./support/serverTexts";

const papelaria = {
  id: "p1",
  name: "Papelaria Modelo",
  roles: ["supplier"],
  document: "11222333000181" as string | null,
  email: "contato@papelaria.example" as string | null,
  phone: "(11) 5555-0101" as string | null,
  address: "Rua de Exemplo, 100" as string | null,
  active: true,
  revision: 3,
};
const angela = {
  ...papelaria,
  id: "p2",
  name: "Ângela Exemplo",
  roles: ["customer", "employee"],
  document: null,
  email: null,
  phone: null,
  address: null,
  active: false,
};
const READS = ["parties.open"];
const WRITES = ["parties.open", "parties.write", "parties.data.contacts"];

type Call = { path: string; method: string; body?: Record<string, unknown> };
type Answer = (call: Call) => unknown;

/**
 * O sistema aberto em [address] para quem pode [actions], com a papelaria e a Ângela no cadastro. [answer] responde antes; o
 * que ele não responde, o servidor grava e devolve. Com mais de uma em [companies], abre na primeira.
 */
async function open(address = "/", answer: Answer = () => undefined, actions = WRITES, companies = ["Matriz"]) {
  window.history.replaceState(null, "", address);
  const calls: Call[] = [];
  const stored = new Map([papelaria, angela].map((party) => [party.id, party]));
  vi.stubGlobal(
    "fetch",
    vi.fn(async (url: string, init?: RequestInit) => {
      const company = { groupName: "Grupo", timeZone: "America/Sao_Paulo", actions };
      if (url === "/api/me/context")
        return Response.json({ accountId: "a", companies: companies.map((name) => ({ ...company, id: name, name })) });
      const path = url.replace(/^\/api\/companies\/\w+\//, "");
      const body = init?.body ? (JSON.parse(String(init.body)) as Record<string, unknown>) : undefined;
      const call = { path, method: init?.method ?? "GET", body };
      calls.push(call);
      const answered = await answer(call);
      if (answered instanceof Response) return answered;
      if (answered !== undefined) return Response.json(answered);
      if (call.method === "GET" && !path.startsWith("parties/"))
        return Response.json({ items: [...stored.values()], next: null });
      const id = call.method === "POST" ? "novo" : path.slice("parties/".length);
      const old = stored.get(id);
      if (body) stored.set(id, { ...papelaria, ...old, ...body, id, revision: old ? old.revision + 1 : 1 });
      return Response.json(stored.get(id));
    }),
  );
  render(<AppShell token={async () => "jwt"} logout={() => undefined} />);
  if (companies.length > 1) await type("Empresa", companies[0]);
  await screen.findByRole("heading", { level: 1, name: "Parceiros" });
  const sent = (method: string) => calls.filter((call) => call.method === method);
  return { calls, sent };
}

/** O servidor grava a primeira edição da papelaria, mas a resposta se perde; o reenvio recebe o que ficou gravado. */
function lostAnswer(): Answer {
  let saved: object | undefined;
  return ({ method, path, body }) => {
    if (method !== "PUT") return path === "parties/p1" ? saved : undefined;
    if (saved) return saved;
    saved = { ...papelaria, ...body, revision: 4 };
    throw new TypeError("Failed to fetch");
  };
}

/** Espera fora do `act`: dentro dele, a resposta que põe o botão na tela só seria desenhada depois da espera. */
const click = async (name: string, role = "button") => {
  const target = await screen.findByRole(role, { name });
  await act(async () => void fireEvent.click(target));
};
const field = (label: string) => screen.findByLabelText<HTMLInputElement>(label, { exact: false });
const type = async (label: string, value: string) => fireEvent.change(await field(label), { target: { value } });
const check = (name: string) => fireEvent.click(screen.getByRole("checkbox", { name }));
const rows = () =>
  screen
    .getAllByRole("row")
    .slice(1)
    .map((row) =>
      within(row)
        .getAllByRole("cell")
        .map((cell) => cell.textContent),
    );
/** Os dados da ficha, pelo nome de cada um. */
const details = () =>
  Object.fromEntries(
    screen
      .getAllByRole("term")
      .filter((dt) => dt.closest("main"))
      .map((dt) => [dt.textContent, dt.nextElementSibling?.textContent]),
  );
const query = (call: Call) => Object.fromEntries(new URLSearchParams(call.path.split("?")[1]));

describe("lista", () => {
  test("mostra cada parceiro na ordem do servidor, com o documento pontuado, e abre a ficha pelo nome", async () => {
    await open();
    expect(await screen.findByRole("link", { name: "Papelaria Modelo" })).toBeTruthy();
    expect(rows()).toEqual([
      ["Papelaria Modelo", "Fornecedor", "11.222.333/0001-81", "Ativo"],
      ["Ângela Exemplo", "Cliente, Colaborador", "Não informado", "Inativo"],
    ]);
    const link = screen.getByRole("link", { name: "Papelaria Modelo" });
    link.focus();
    await click("Papelaria Modelo", "link");
    expect(await screen.findByRole("heading", { level: 2, name: "Papelaria Modelo" })).toBeTruthy();
    expect(window.location.search).toBe("?page=parties&partyId=p1");
    // O link saiu da tela com o foco: ele volta ao título, e não ao começo da página.
    expect(document.activeElement).toBe(screen.getByRole("heading", { level: 1 }));
  });

  test("a busca e os filtros vão ao servidor, e continuam quando se volta da ficha", async () => {
    const { sent } = await open();
    await type("Buscar por nome ou documento", "pap");
    await type("Papel", "supplier");
    await type("Situação", "true");
    const asked = { search: "pap", role: "supplier", active: "true" };
    await waitFor(() => expect(query(checkNotNull(sent("GET").at(-1), "leitura"))).toEqual(asked));
    await click("Papelaria Modelo", "link");
    await screen.findByRole("heading", { level: 2 });
    act(() => window.history.back());
    expect((await field("Buscar por nome ou documento")).value).toBe("pap");
    expect((await field("Papel")).value).toBe("supplier");
    await waitFor(() => expect(query(checkNotNull(sent("GET").at(-1), "leitura"))).toEqual(asked));
  });

  test("a página seguinte entra por Mostrar mais", async () => {
    await open("/", ({ path }) => {
      if (path === "parties") return { items: [angela], next: "c 1" };
      return path === "parties?after=c%201" ? { items: [papelaria], next: null } : undefined;
    });
    await click("Mostrar mais");
    await screen.findByRole("link", { name: "Papelaria Modelo" });
    expect(rows().map(([name]) => name)).toEqual(["Ângela Exemplo", "Papelaria Modelo"]);
  });

  test("sem nenhum cadastro, convida a fazer o primeiro; sem resultado, oferece limpar os filtros", async () => {
    await open("/", ({ path }) => ({ items: path.includes("?") ? [] : [papelaria], next: null }));
    await screen.findByRole("link", { name: "Papelaria Modelo" });
    // A região já está na tela quando o texto muda: é assim que o leitor de tela o anuncia.
    const region = within(screen.getByRole("main")).getByRole("status");
    await type("Papel", "employee");
    expect(await within(region).findByText("Nenhum parceiro encontrado com estes filtros.")).toBeTruthy();
    expect(screen.queryByText(/Nenhum parceiro cadastrado/)).toBeNull();
    await click("Limpar filtros");
    expect(document.activeElement).toBe(await field("Buscar por nome ou documento"));
    expect(await screen.findByRole("link", { name: "Papelaria Modelo" })).toBeTruthy();
    expect((await field("Papel")).value).toBe("");
  });

  test.each([
    [WRITES, "Nenhum parceiro cadastrado. Use “Cadastrar parceiro” para incluir o primeiro."],
    [READS, "Nenhum parceiro cadastrado."],
  ])("o cadastro vazio, para quem pode %o", async (actions, text) => {
    await open("/", () => ({ items: [], next: null }), actions);
    expect(await screen.findByText(text)).toBeTruthy();
    expect(screen.queryByRole("table")).toBeNull();
  });

  test("a busca que o servidor recusa mostra o motivo, sem dizer que nada foi encontrado", async () => {
    await open("/", ({ path }) =>
      path.includes("search=") ? refuse(400, "Busque com até 100 caracteres.") : undefined,
    );
    await type("Buscar por nome ou documento", "m".repeat(101));
    expect((await screen.findByRole("alert")).textContent).toBe("Busque com até 100 caracteres.");
    expect((await field("Buscar por nome ou documento")).getAttribute("aria-invalid")).toBe("true");
    expect(screen.queryByText(/Nenhum parceiro/)).toBeNull();
  });

  test("a leitura que falha avisa e tenta de novo", async () => {
    let up = false;
    await open("/", () => (up ? undefined : refuse(500)));
    expect((await screen.findByRole("alert")).textContent).toContain("Lista de parceiros indisponível.");
    up = true;
    await click("Tentar novamente");
    expect(await screen.findByRole("link", { name: "Papelaria Modelo" })).toBeTruthy();
  });
});

describe("permissões", () => {
  const NO_CONTACTS = "Sem permissão para ver documento e contatos.";
  const unseen = { ...papelaria, document: null, email: null, phone: null, address: null };

  test("quem só consulta não vê botão de gravar, nem abre o formulário pelo endereço", async () => {
    const reader = ["parties.open", "parties.data.contacts"];
    await open("/?page=parties&partyId=p1&editing=true", undefined, reader);
    expect(await screen.findByRole("heading", { level: 2, name: "Papelaria Modelo" })).toBeTruthy();
    const buttons = () => within(screen.getByRole("main")).queryAllByRole("button");
    expect(buttons()).toEqual([]);
    expect(details()["CPF ou CNPJ"]).toBe("11.222.333/0001-81");
    await click("Voltar à lista", "link");
    await screen.findByRole("link", { name: "Papelaria Modelo" });
    expect(buttons()).toEqual([]);
  });

  test("quem não vê os contatos lê que falta a permissão, e não um campo vazio", async () => {
    await open("/", ({ path }) => (path === "parties" ? { items: [unseen], next: null } : unseen), READS);
    await screen.findByRole("link", { name: "Papelaria Modelo" });
    expect(screen.getByText(NO_CONTACTS)).toBeTruthy();
    expect(rows()).toEqual([["Papelaria Modelo", "Fornecedor", "Ativo"]]);
    expect(await field("Buscar por nome")).toBeTruthy();
    await click("Papelaria Modelo", "link");
    expect(await screen.findByText(NO_CONTACTS)).toBeTruthy();
    expect(details()).toEqual({ Papéis: "Fornecedor", Situação: "Ativo" });
  });

  test("para quem vê os contatos, o campo sem valor diz que não foi informado", async () => {
    await open("/?page=parties&partyId=p2");
    await screen.findByRole("heading", { level: 2, name: "Ângela Exemplo" });
    expect(screen.queryByText(NO_CONTACTS)).toBeNull();
    const missing = "Não informado";
    expect(details()).toEqual({
      Papéis: "Cliente, Colaborador",
      Situação: "Inativo",
      "CPF ou CNPJ": missing,
      "E-mail": missing,
      Telefone: missing,
      Endereço: missing,
    });
  });
});

describe("cadastro", () => {
  test("cadastra com uma chave só em dois cliques, abre a ficha e avisa; o Voltar vai à lista", async () => {
    let save: () => void = () => undefined;
    const { sent } = await open("/", ({ method }) =>
      method === "POST" ? new Promise((done) => (save = () => done(undefined))) : undefined,
    );
    await click("Cadastrar parceiro");
    expect(window.location.search).toBe("?page=parties&editing=true");
    await type("Nome", "Cliente Novo");
    await type("CPF ou CNPJ", "529.982.247-25");
    check("Cliente");
    const button = await screen.findByRole("button", { name: "Salvar parceiro" });
    await act(async () => {
      fireEvent.click(button);
      fireEvent.click(button);
    });
    await act(async () => save());
    expect(await screen.findByRole("heading", { level: 2, name: "Cliente Novo" })).toBeTruthy();
    expect(document.activeElement).toBe(screen.getByText("Parceiro cadastrado."));
    expect(sent("POST").map((call) => call.body)).toEqual([
      {
        requestId: expect.stringMatching(/^[a-f0-9-]{36}$/),
        name: "Cliente Novo",
        roles: ["customer"],
        document: "529.982.247-25",
        email: null,
        phone: null,
        address: null,
      },
    ]);
    expect(window.location.search).toBe("?page=parties&partyId=novo");
    act(() => window.history.back());
    expect(await screen.findByRole("button", { name: "Cadastrar parceiro" })).toBeTruthy();
    expect(screen.queryByText("Parceiro cadastrado.")).toBeNull();
  });

  test.each([
    ["Informe um nome de até 160 caracteres.", "Nome"],
    ["CPF ou CNPJ inválido.", "CPF ou CNPJ"],
    ["Já existe um parceiro com este documento.", "CPF ou CNPJ"],
    ["E-mail inválido.", "E-mail"],
    ["Informe um telefone de até 40 caracteres.", "Telefone"],
    ["Informe um endereço de até 255 caracteres.", "Endereço"],
  ])('a recusa "%s" aparece no campo %s, e o que foi digitado fica', async (message, label) => {
    await open("/?page=parties&editing=true", ({ method }) => (method === "POST" ? refuse(400, message) : undefined));
    await type("Nome", "Cliente Novo");
    await click("Salvar parceiro");
    const refused = await field(label);
    expect(document.activeElement).toBe(refused);
    expect(refused.getAttribute("aria-describedby")).toBe(screen.getByText(message).id);
    expect((await field("Nome")).value).toBe("Cliente Novo");
  });

  const roleRefusal = async (message: string) => {
    await open("/?page=parties&editing=true", ({ method }) => (method === "POST" ? refuse(400, message) : undefined));
    await type("Nome", "Cliente Novo");
    await click("Salvar parceiro");
    expect(await screen.findByText(message)).toBeTruthy();
    expect(document.activeElement).toBe(screen.getByRole("checkbox", { name: "Cliente" }));
  };
  test("a falta do papel aparece nos papéis", () => roleRefusal("Escolha ao menos um papel."));
  test("o papel que o servidor não conhece aparece nos papéis", () => roleRefusal("Papel desconhecido."));

  test("com o login fora do ar, o que foi digitado fica, e o reenvio leva a mesma chave", async () => {
    let up = false;
    const { sent } = await open("/?page=parties&editing=true", ({ method }) =>
      method === "POST" && !up ? refuse(503, "O login não respondeu. Tente de novo em instantes.") : undefined,
    );
    await type("Nome", "Cliente Novo");
    await click("Salvar parceiro");
    expect(await screen.findByText(/Resultado pendente/)).toBeTruthy();
    expect((await field("Nome")).value).toBe("Cliente Novo");
    up = true;
    await click("Reenviar");
    expect(await screen.findByText("Parceiro cadastrado.")).toBeTruthy();
    const [first, second] = sent("POST").map((call) => call.body);
    expect(second).toEqual(first);
  });

  test("Cancelar volta à lista sem gravar nem perguntar", async () => {
    const { sent } = await open("/?page=parties&editing=true");
    await type("Nome", "Cliente Novo");
    await click("Cancelar");
    expect(await screen.findByRole("button", { name: "Cadastrar parceiro" })).toBeTruthy();
    expect(screen.queryByRole("dialog")).toBeNull();
    expect(sent("POST")).toEqual([]);
  });
});

describe("edição", () => {
  test("manda o cadastro inteiro, o campo apagado como nulo, com a situação e a revisão lidas", async () => {
    const { sent } = await open("/?page=parties&partyId=p1");
    await click("Editar parceiro");
    expect((await field("CPF ou CNPJ")).value).toBe("11.222.333/0001-81");
    expect(screen.getByRole<HTMLInputElement>("checkbox", { name: "Fornecedor" }).checked).toBe(true);
    await type("Nome", "Papelaria Nova");
    await type("Telefone", " ");
    check("Cliente");
    await click("Salvar alterações");
    expect(await screen.findByRole("heading", { level: 2, name: "Papelaria Nova" })).toBeTruthy();
    expect(document.activeElement).toBe(screen.getByText("Alterações salvas."));
    expect(sent("PUT")).toEqual([
      {
        path: "parties/p1",
        method: "PUT",
        body: {
          name: "Papelaria Nova",
          roles: ["customer", "supplier"],
          document: "11.222.333/0001-81",
          email: "contato@papelaria.example",
          phone: null,
          address: "Rua de Exemplo, 100",
          active: true,
          revision: 3,
        },
      },
    ]);
    await click("Editar parceiro");
    expect((await field("Nome")).value).toBe("Papelaria Nova");
    expect(screen.queryByText("Alterações salvas.")).toBeNull();
    await click("Cancelar");
    expect(await screen.findByRole("heading", { level: 2, name: "Papelaria Nova" })).toBeTruthy();
    expect(screen.queryByText("Alterações salvas.")).toBeNull();
  });

  test("a edição sem resposta é reenviada como foi, e o reenvio confirma", async () => {
    const { sent } = await open("/?page=parties&partyId=p1&editing=true", lostAnswer());
    await type("Nome", "Papelaria Nova");
    await click("Salvar alterações");
    expect(await screen.findByText(/Resultado pendente/)).toBeTruthy();
    await click("Reenviar");
    expect(document.activeElement).toBe(await screen.findByText("Alterações salvas."));
    expect(screen.getByRole("heading", { level: 2, name: "Papelaria Nova" })).toBeTruthy();
    const [first, second] = sent("PUT").map((call) => call.body);
    expect(first).toMatchObject({ name: "Papelaria Nova", revision: 3 });
    expect(second).toEqual(first);
  });

  test("o cadastro que outra pessoa mudou se recarrega, depois de perguntar pelo que foi digitado", async () => {
    let current = papelaria;
    await open("/?page=parties&partyId=p1&editing=true", ({ method }) =>
      method === "PUT" ? refuse(409, "Este cadastro mudou; recarregue antes de salvar.") : current,
    );
    await type("Nome", "Papelaria Nova");
    await click("Salvar alterações");
    expect(await screen.findByText("Operação recusada. Este cadastro mudou; recarregue antes de salvar.")).toBeTruthy();
    expect((await field("Nome")).value).toBe("Papelaria Nova");
    current = { ...papelaria, name: "Papelaria da Outra Pessoa", revision: 4 };
    await click("Recarregar cadastro");
    await click("Recarregar e descartar");
    await waitFor(async () => expect((await field("Nome")).value).toBe("Papelaria da Outra Pessoa"));
    // O botão saiu da tela com o foco: ele fica na ficha, e não no começo da página.
    expect(document.activeElement).not.toBe(document.body);
    expect(document.activeElement?.contains(await field("Nome"))).toBe(true);
  });

  test("a ficha que não existe diz isso, e a que falhou tenta de novo", async () => {
    let missing = true;
    await open("/?page=parties&partyId=p1", () => (missing ? refuse(404, "Parceiro não encontrado.") : undefined));
    expect((await screen.findByRole("alert")).textContent).toContain("Parceiro não encontrado.");
    expect(screen.getByRole("link", { name: "Voltar à lista" })).toBeTruthy();
    missing = false;
    await click("Tentar novamente");
    expect(await screen.findByRole("heading", { level: 2, name: "Papelaria Modelo" })).toBeTruthy();
  });

  test("a ficha que não carrega avisa", async () => {
    await open("/?page=parties&partyId=p1", () => refuse(500));
    expect((await screen.findByRole("alert")).textContent).toContain("Cadastro do parceiro indisponível.");
  });
});

/** A resposta que demora, e a pessoa que não espera por ela. */
describe("a resposta que chega depois", () => {
  /** Segura a resposta do [method] até [arrive]; as outras seguem. */
  function slow(method: string) {
    let release: () => void = () => undefined;
    const answer: Answer = (call) =>
      call.method === method ? new Promise((done) => (release = () => done(undefined))) : undefined;
    return { answer, arrive: () => act(async () => release()) };
  }

  test("de quem já abriu outro parceiro não tira a tela nem o que se digita", async () => {
    const { answer, arrive } = slow("PUT");
    await open("/?page=parties&partyId=p1", answer);
    await click("Inativar parceiro");
    const dialog = within(screen.getByRole("dialog"));
    await act(async () => void fireEvent.click(dialog.getByRole("button", { name: "Inativar parceiro" })));
    await click("Voltar à lista", "link");
    await click("Ângela Exemplo", "link");
    await click("Editar parceiro");
    await type("Nome", "Ângela Nova");
    await arrive();
    expect(window.location.search).toBe("?page=parties&partyId=p2&editing=true");
    expect((await field("Nome")).value).toBe("Ângela Nova");
    expect(screen.queryByText("Parceiro inativado.")).toBeNull();
  });

  test("de quem já trocou de empresa não abre na empresa nova o parceiro da outra", async () => {
    const { answer, arrive } = slow("POST");
    await open("/?page=parties&editing=true", answer, WRITES, ["Matriz", "Filial"]);
    await click("Cadastrar parceiro");
    await type("Nome", "Cliente Novo");
    await click("Salvar parceiro");
    await type("Empresa", "Filial");
    await click("Sair e descartar");
    await screen.findByRole("link", { name: "Papelaria Modelo" });
    await arrive();
    expect(window.location.search).toBe("?page=parties");
    expect(screen.getByRole("link", { name: "Papelaria Modelo" })).toBeTruthy();
  });

  test("durante o envio, Cancelar espera: ele não desfaz o que já foi", async () => {
    const { answer, arrive } = slow("POST");
    await open("/?page=parties&editing=true", answer);
    await type("Nome", "Cliente Novo");
    const cancel = await screen.findByRole<HTMLButtonElement>("button", { name: "Cancelar" });
    expect(cancel.disabled).toBe(false);
    await click("Salvar parceiro");
    expect(cancel.disabled).toBe(true);
    await arrive();
    expect(await screen.findByText("Parceiro cadastrado.")).toBeTruthy();
  });
});

describe("situação", () => {
  test("inativar e reativar dizem o efeito, pedem confirmação e gravam só a situação", async () => {
    const { sent } = await open("/?page=parties&partyId=p1");
    await click("Inativar parceiro");
    const dialog = () => screen.getByRole("dialog");
    expect(dialog().textContent).toContain("Papelaria Modelo continua nos registros que já o citam");
    await click("Cancelar");
    expect(sent("PUT")).toEqual([]);
    const confirm = async (name: string) => {
      await click(name);
      await act(async () => void fireEvent.click(within(dialog()).getByRole("button", { name })));
    };
    await confirm("Inativar parceiro");
    expect(document.activeElement).toBe(await screen.findByText("Parceiro inativado."));
    expect(screen.queryByText("Registro confirmado.")).toBeNull();
    expect(details()["Situação"]).toBe("Inativo");
    await confirm("Reativar parceiro");
    expect(document.activeElement).toBe(await screen.findByText("Parceiro reativado."));
    expect(details()["Situação"]).toBe("Ativo");
    const { name, roles, document: cnpj, email, phone, address } = papelaria;
    const edited = { name, roles, document: cnpj, email, phone, address };
    expect(sent("PUT").map((call) => call.body)).toEqual([
      { ...edited, active: false, revision: 3 },
      { ...edited, active: true, revision: 4 },
    ]);
  });

  test("a inativação sem resposta se confirma no reenvio de quem saiu da ficha e voltou", async () => {
    const { sent } = await open("/?page=parties&partyId=p1", lostAnswer());
    await click("Inativar parceiro");
    await act(
      async () =>
        void fireEvent.click(within(screen.getByRole("dialog")).getByRole("button", { name: "Inativar parceiro" })),
    );
    expect(await screen.findByText(/Resultado pendente/)).toBeTruthy();
    await click("Voltar à lista", "link");
    await click("Papelaria Modelo", "link");
    // A ficha já mostra o parceiro inativo; o que se reenvia continua sendo a inativação, com a revisão de antes dela.
    await click("Reenviar");
    expect(document.activeElement).toBe(await screen.findByText("Parceiro inativado."));
    expect(screen.queryByText("Registro confirmado.")).toBeNull();
    await click("Reativar parceiro");
    await act(
      async () =>
        void fireEvent.click(within(screen.getByRole("dialog")).getByRole("button", { name: "Reativar parceiro" })),
    );
    const [first, second, next] = sent("PUT").map((call) => call.body);
    expect(first).toMatchObject({ active: false, revision: 3 });
    expect(second).toEqual(first);
    expect(next).toMatchObject({ active: true, revision: 4 });
  });

  test("o aviso do comando anterior sai quando o seguinte começa, e não fica ao lado da falha dele", async () => {
    let refused = false;
    await open("/?page=parties&partyId=p1", ({ method }) => (method === "PUT" && refused ? refuse(403) : undefined));
    const confirm = async (name: string) => {
      await click(name);
      await act(async () => void fireEvent.click(within(screen.getByRole("dialog")).getByRole("button", { name })));
    };
    await confirm("Inativar parceiro");
    expect(await screen.findByText("Parceiro inativado.")).toBeTruthy();
    refused = true;
    await confirm("Reativar parceiro");
    expect(await screen.findByText(/Operação recusada/)).toBeTruthy();
    expect(screen.queryByText("Parceiro inativado.")).toBeNull();
  });

  test("a ficha que outra pessoa mudou se recarrega na hora, porque nada foi digitado", async () => {
    let current = papelaria;
    await open("/?page=parties&partyId=p1", ({ method }) =>
      method === "PUT" ? refuse(409, "Este cadastro mudou; recarregue antes de salvar.") : current,
    );
    await click("Inativar parceiro");
    await act(
      async () =>
        void fireEvent.click(within(screen.getByRole("dialog")).getByRole("button", { name: "Inativar parceiro" })),
    );
    current = { ...papelaria, name: "Papelaria da Outra Pessoa", revision: 4 };
    await click("Recarregar cadastro");
    expect(await screen.findByRole("heading", { level: 2, name: "Papelaria da Outra Pessoa" })).toBeTruthy();
  });
});

describe("as opções de parceiro para outra tela", () => {
  type Roles = Parameters<typeof usePartyOptions>[0];
  const option = ({ id, name }: { id: string; name: string }) => ({ value: id, label: name });
  const ana = { ...angela, name: "Ana Exemplo", active: true };
  const zelia = { ...ana, id: "p3", name: "Zélia Exemplo", roles: ["employee"] };

  function Options({ roles, search = "", all }: Readonly<{ roles: Roles; search?: string; all?: boolean }>) {
    const { reload, ...rest } = usePartyOptions(roles, search, all);
    return (
      <>
        <output>{JSON.stringify(rest)}</output>
        <button type="button" onClick={reload}>
          Tentar novamente
        </button>
      </>
    );
  }
  const shown = () => JSON.parse(checkNotNull(screen.getByRole("status").textContent, "opções")) as unknown;
  const reading = { options: null, more: false, failed: false, refusal: null };
  /** O servidor, que responde a cada leitura pelo papel pedido; [asked] guarda o que foi pedido. */
  function server(answer: (role: string, search: string | null) => { items: object[]; next: string | null }) {
    const asked: string[] = [];
    const api = async (path: string) => {
      asked.push(path);
      const asking = new URLSearchParams(path.split("?")[1]);
      return answer(checkNotNull(asking.get("role"), "papel"), asking.get("search"));
    };
    return { asked, api };
  }
  const page = (...items: object[]) => ({ items, next: null as string | null });

  test("de um papel, lê só os ativos dele", async () => {
    const { asked, api } = server(() => page(papelaria));
    renderWithCompany(<Options roles={["customer"]} />, { api, actions: ["parties.open"] });
    expect(shown()).toEqual(reading);
    await waitFor(() => expect(shown()).toEqual({ ...reading, options: [option(papelaria)] }));
    expect(asked).toEqual(["parties?role=customer&active=true"]);
  });

  test("para um filtro, lê também os inativos, marcados", async () => {
    const { asked, api } = server(() => page(papelaria, { ...zelia, active: false }));
    renderWithCompany(<Options roles={["customer"]} all />, { api, actions: ["parties.open"] });
    const options = [option(papelaria), { value: "p3", label: "Zélia Exemplo (inativo)" }];
    await waitFor(() => expect(shown()).toEqual({ ...reading, options }));
    expect(asked).toEqual(["parties?role=customer"]);
  });

  test("de dois papéis, junta em ordem alfabética, e quem tem os dois aparece uma vez", async () => {
    const { asked, api } = server((role) => (role === "supplier" ? page(papelaria, zelia) : page(ana, zelia)));
    renderWithCompany(<Options roles={["supplier", "employee"]} />, { api, actions: ["parties.open"] });
    await waitFor(() => expect(shown()).toEqual({ ...reading, options: [ana, papelaria, zelia].map(option) }));
    expect(asked).toEqual(["parties?role=supplier&active=true", "parties?role=employee&active=true"]);
  });

  test.each(["supplier", "employee"])("diz que há mais quando a leitura de %s tem página seguinte", async (longer) => {
    const { api } = server((role) => ({ items: [papelaria], next: role === longer ? "c" : null }));
    renderWithCompany(<Options roles={["supplier", "employee"]} />, { api, actions: ["parties.open"] });
    await waitFor(() => expect(shown()).toEqual({ ...reading, options: [option(papelaria)], more: true }));
  });

  test("a busca vai ao servidor depois de uma pausa, e as opções anteriores ficam até a resposta", async () => {
    let answer: () => void = () => undefined;
    const { asked, api } = server((_, search) => page(search ? zelia : papelaria));
    const slow = async (path: string) => {
      const read = await api(path);
      if (path.includes("search=")) await new Promise<void>((done) => (answer = done));
      return read;
    };
    const view = renderWithCompany(<Options roles={["employee"]} />, { api: slow, actions: ["parties.open"] });
    await waitFor(() => expect(shown()).toEqual({ ...reading, options: [option(papelaria)] }));
    for (const search of ["z", "zé"]) view.rerender(<Options roles={["employee"]} search={search} />);
    await waitFor(() => expect(asked).toHaveLength(2));
    expect(new URLSearchParams(asked[1].split("?")[1]).get("search")).toBe("zé");
    expect(shown()).toEqual({ ...reading, options: [option(papelaria)] });
    await act(async () => answer());
    expect(shown()).toEqual({ ...reading, options: [option(zelia)] });
  });

  test("uma leitura que falha diz isso, e a nova tentativa traz as opções", async () => {
    let up = false;
    const { api } = server((role) => {
      if (role === "employee" && !up) throw new ApiError(503);
      return page(papelaria);
    });
    renderWithCompany(<Options roles={["supplier", "employee"]} />, { api, actions: ["parties.open"] });
    await waitFor(() => expect(shown()).toEqual({ ...reading, failed: true }));
    up = true;
    await click("Tentar novamente");
    await waitFor(() => expect(shown()).toEqual({ ...reading, options: [option(papelaria)] }));
  });

  test("a busca que o servidor recusa traz o motivo, e não uma lista vazia; a seguinte volta a trazer opções", async () => {
    const refusal = "Busque com até 100 caracteres.";
    const { api } = server((_, search) => {
      if ((search ?? "").length > 100) throw new ApiError(400, said(refusal));
      return page(papelaria);
    });
    const roles: Roles = ["supplier", "employee"];
    const view = renderWithCompany(<Options roles={roles} search={"m".repeat(101)} />, {
      api,
      actions: ["parties.open"],
    });
    await waitFor(() => expect(shown()).toEqual({ ...reading, failed: true, refusal }));
    view.rerender(<Options roles={roles} search="pap" />);
    await waitFor(() => expect(shown()).toEqual({ ...reading, options: [option(papelaria)] }));
  });

  test("quem não consulta Parceiros não lê nada", async () => {
    const { asked, api } = server(() => page(papelaria));
    renderWithCompany(<Options roles={["supplier", "employee"]} />, { api, actions: ["parties.write"] });
    await act(async () => undefined);
    expect([asked, shown()]).toEqual([[], reading]);
  });
});
