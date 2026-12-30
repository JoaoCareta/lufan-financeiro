import { act, fireEvent, screen, waitFor, within } from "@testing-library/react";
import { expect, test, vi } from "vitest";
import { UserAdministration } from "../packages/access/src";
import { ApiError } from "../packages/shared/src/api/http";
import { checkNotNull } from "./support/checkNotNull";
import { renderWithCompany } from "./support/renderWithCompany";
import { said } from "./support/serverTexts";

const maria = {
  id: "p1",
  name: "Maria",
  login: "maria",
  email: "maria@exemplo.test",
  administrator: false,
  profileId: null as string | null,
  revision: 1,
  rules: [] as object[],
  effective: [] as object[],
};
const joao = { ...maria, id: "p2", name: "João", login: "joao", administrator: true };
const reader = {
  id: "pr1",
  name: "Consulta",
  description: "Vê os parceiros sem alterar.",
  rights: ["parties.open"],
  revision: 3,
  members: 0,
};
const modules = [
  {
    id: "parties",
    name: "Parceiros",
    actions: [
      { key: "parties.open", label: "Consultar", requires: [] },
      { key: "parties.write", label: "Cadastrar e alterar", requires: ["parties.open", "parties.data.contacts"] },
    ],
    fields: [{ key: "parties.data.contacts", label: "Documentos e contatos", requires: ["parties.open"] }],
  },
  {
    id: "admin",
    name: "Permissões",
    actions: [{ key: "admin.open", label: "Administrar pessoas", requires: [] }],
    fields: [],
  },
];

type Data = { people?: object[]; profiles?: object[]; peopleSource?: "own" | "shared" };
type Answer = (path: string, method: string, body?: unknown) => unknown;

/** O servidor de administração: lê de [data], confirma os comandos e deixa [answer] responder antes quando devolve algo. */
function server(
  { people = [maria], profiles = [reader], peopleSource = "own" }: Data = {},
  answer: Answer = () => undefined,
) {
  return vi.fn(async (path: string, method = "GET", body?: unknown): Promise<unknown> => {
    const answered = answer(path, method, body);
    if (answered !== undefined) return answered;
    if (method === "DELETE") return undefined;
    if (method !== "GET") return { id: "id-do-servidor" };
    const person = /^administration\/people\/([^/?]+)$/.exec(path);
    if (person) return (people as { id: string }[]).find((p) => p.id === person[1]);
    if (path.startsWith("administration/people")) return { items: people, next: null };
    return { modules, profiles, peopleSource };
  });
}
type Server = ReturnType<typeof server>;

const refuse = (verb: string, status: number, message?: string): Answer => {
  return (_, method) => {
    if (method === verb) throw message ? new ApiError(status, said(message)) : new ApiError(status);
  };
};
/** Abre a administração pela conta [accountId]; a de costume não é de nenhuma das pessoas cadastradas. */
const open = (api: Server, accountId?: string) => renderWithCompany(<UserAdministration />, { api, accountId });
const click = (name: string | RegExp) => fireEvent.click(screen.getByRole("button", { name }));
const clickWhenReady = async (name: string) => fireEvent.click(await screen.findByRole("button", { name }));
const field = (label: string) => screen.getByLabelText<HTMLInputElement>(label, { exact: true });
const fill = (label: string, value: string) => fireEvent.change(field(label), { target: { value } });
const box = (label: string) => field("Parceiros · " + label);
const marked = () =>
  ["Consultar", "Cadastrar e alterar", "Documentos e contatos"].filter((label) => box(label).checked);
const sent = (api: Server, verb: string) =>
  checkNotNull(
    api.mock.calls.find(([, method]) => method === verb),
    verb,
  );

test("nada aparece quando a leitura falha, e a nova tentativa lê de novo", async () => {
  const api = server({}, () => {
    throw Error();
  });
  open(api);
  await screen.findByText("Administração de pessoas indisponível.");
  expect(screen.queryByRole("button", { name: "Cadastrar pessoa" })).toBeNull();
  click("Tentar novamente");
  await waitFor(() => expect(api).toHaveBeenCalledTimes(2));
});

test("incluir uma pessoa pede nome, login, e-mail e senha temporária", async () => {
  const api = server();
  open(api);
  await clickWhenReady("Cadastrar pessoa");
  const credentials = ["Nome", "Login", "E-mail", "Senha temporária"];
  expect(credentials.map((label) => [label, field(label).required])).toEqual([
    ["Nome", true],
    ["Login", true],
    ["E-mail", false],
    ["Senha temporária", true],
  ]);
  expect(field("Login").maxLength).toBe(64);
  const password = field("Senha temporária");
  expect([password.type, password.autocomplete, password.minLength, password.maxLength]).toEqual([
    "password",
    "new-password",
    12,
    128,
  ]);
  fill("Nome", "  Miguel ");
  fill("Login", "miguel");
  fill("E-mail", " miguel@exemplo.test ");
  fill("Senha temporária", "Senha-de-teste-01");
  click("Salvar pessoa");
  await screen.findByText("Alterações confirmadas.");
  const [path, , body] = sent(api, "POST");
  expect(path).toBe("administration/people");
  expect(body).toEqual({
    id: expect.stringMatching(/^[0-9a-f-]{36}$/),
    name: "Miguel",
    login: "miguel",
    email: "miguel@exemplo.test",
    temporaryPassword: "Senha-de-teste-01",
    administrator: false,
    profileId: null,
    rules: [],
  });
  // O servidor escolhe o id: a pessoa nova abre por ele, e não pela chave de reenvio.
  await waitFor(() => expect(api.mock.calls.map(([read]) => read)).toContain("administration/people/id-do-servidor"));
});

test("o cadastro sem resposta é reenviado com a mesma chave", async () => {
  let online = false;
  const api = server({}, (_, method) => {
    if (method === "POST" && !online) throw Error("sem rede");
  });
  open(api);
  await clickWhenReady("Cadastrar pessoa");
  fill("Nome", "Miguel");
  fill("Login", "miguel");
  fill("Senha temporária", "Senha-de-teste-01");
  click("Salvar pessoa");
  expect((await screen.findByRole("alert")).textContent).toContain("O servidor não confirmou a operação.");
  online = true;
  click("Salvar pessoa");
  await screen.findByText("Alterações confirmadas.");
  const keys = api.mock.calls
    .filter(([, method]) => method === "POST")
    .map(([, , body]) => (body as { id: string }).id);
  expect(keys).toHaveLength(2);
  expect(new Set(keys).size).toBe(1);
});

test("a edição e a exclusão sem resposta se reenviam iguais da mesma tela, e o reenvio confirma", async () => {
  const lost = new Set<string>();
  const api = server({}, (_, method) => {
    if (method === "GET" || lost.has(method)) return;
    lost.add(method);
    throw new TypeError("Failed to fetch");
  });
  open(api);
  await clickWhenReady("Editar pessoa");
  fill("Nome", "Maria Silva");
  for (const [command, verb, done] of [
    ["Salvar alterações", "PUT", "Alterações confirmadas."],
    ["Confirmar exclusão", "DELETE", "Exclusão confirmada."],
  ]) {
    if (verb === "DELETE") await clickWhenReady("Excluir pessoa");
    click(command);
    expect((await screen.findByRole("alert")).textContent).toContain("O servidor não confirmou a operação.");
    click(command);
    await screen.findByText(done);
    const [first, second, ...more] = api.mock.calls.filter(([, method]) => method === verb);
    expect([second, more]).toEqual([first, []]);
  }
});

test("dois cliques em Salvar enviam um pedido só, e a tela espera a resposta", async () => {
  let confirm: (value: object) => void = () => undefined;
  const api = server({}, (_, method) =>
    method === "PUT" ? new Promise<object>((resolve) => (confirm = resolve)) : undefined,
  );
  open(api);
  await clickWhenReady("Editar pessoa");
  const form = checkNotNull(field("Nome").form, "formulário");
  fireEvent.submit(form);
  fireEvent.submit(form);
  expect(screen.getByRole<HTMLButtonElement>("button", { name: "Salvando…" }).disabled).toBe(true);
  expect(api.mock.calls.filter(([, method]) => method === "PUT")).toHaveLength(1);
  confirm({});
  await screen.findByText("Alterações confirmadas.");
});

test("o administrador não tem perfil nem regra pessoal na tela, e o tipo de acesso é o único controle", async () => {
  const api = server();
  open(api);
  await clickWhenReady("Editar pessoa");
  fireEvent.change(screen.getByLabelText("Perfil"), { target: { value: "pr1" } });
  fireEvent.change(screen.getByLabelText("Tipo de acesso"), { target: { value: "admin" } });
  expect(screen.queryByLabelText("Perfil")).toBeNull();
  expect(screen.queryByText("Permissões por módulo")).toBeNull();
  expect(
    screen.getByRole("combobox", {
      name: "Tipo de acesso",
      description: "Concede acesso total ao Financeiro e permite nomear outros administradores.",
    }),
  ).toBeTruthy();
  click("Salvar alterações");
  await screen.findByText("Alterações confirmadas.");
  expect(sent(api, "PUT")[2]).toMatchObject({ administrator: true, profileId: null, revision: 1 });
});

test("o acesso efetivo mostra o que o servidor calculou em cada módulo, e o cadeado segue o que ele concedeu", async () => {
  // O texto não decide o ícone: "Sem acesso" concedido e outro texto negado.
  const effective = [
    { moduleId: "parties", access: "Consultar", granted: true },
    { moduleId: "admin", access: "Nada liberado", granted: false },
    { moduleId: "novo", access: "Sem acesso", granted: true },
  ];
  open(server({ people: [{ ...maria, effective }] }));
  const heading = await screen.findByRole("heading", { name: "Acesso efetivo" });
  const summary = checkNotNull(heading.parentElement, "resumo");
  expect([...summary.querySelectorAll("dt")].map((dt) => dt.textContent)).toEqual(["Parceiros", "Permissões", "novo"]);
  const access = [...summary.querySelectorAll("dd")];
  expect(access.map((dd) => dd.textContent)).toEqual(["Consultar", "Nada liberado", "Sem acesso"]);
  expect(access.map((dd) => dd.querySelector("svg rect") !== null)).toEqual([false, true, false]);
});

test("a lista diz o papel de cada um, e a pessoa escolhida aparece no detalhe", async () => {
  open(server({ people: [{ ...maria, profileId: "pr1" }, joao, { ...joao, id: "p3", administrator: false }] }));
  expect(await screen.findByText("maria · Consulta")).toBeTruthy();
  expect(screen.getByText("Nenhuma permissão concedida.")).toBeTruthy();
  const people = screen.getByRole("navigation", { name: "Pessoas" });
  expect([...people.querySelectorAll("small")].map((role) => role.textContent)).toEqual([
    "Consulta",
    "Administrador",
    "Sem perfil",
  ]);
  fireEvent.click(within(people).getByRole("button", { name: /João\s*Administrador/ }));
  expect(await screen.findByText("joao · Administrador")).toBeTruthy();
});

test("a primeira pessoa da lista não toma o lugar de uma escolhida antes de o efeito rodar", async () => {
  open(server({ people: [maria, joao] }));
  fireEvent.click(await screen.findByRole("button", { name: /João/ }));
  expect(await screen.findByRole("heading", { name: "João" })).toBeTruthy();
  expect(screen.queryByRole("heading", { name: "Maria" })).toBeNull();
});

const fields = ["Nome", "Login", "E-mail", "Senha temporária"];
const invalid = () => fields.filter((label) => field(label).getAttribute("aria-invalid"));

test.each([
  [400, "Nome inválido", ["Nome"]],
  [409, "Login já cadastrado", ["Login"]],
  [409, "Login em uso", ["Login"]],
  [400, "Use no login de 3 a 64 letras minúsculas sem acento, números, ponto, hífen ou sublinhado", ["Login"]],
  [400, "E-mail inválido", ["E-mail"]],
  [409, "E-mail em uso", ["E-mail"]],
  [409, "Login ou e-mail em uso", ["Login", "E-mail"]],
  [400, "Use uma senha temporária diferente do login", ["Senha temporária"]],
  [400, "Informe uma senha temporária entre 12 e 128 caracteres", ["Senha temporária"]],
  [400, "Use de 12 a 128 caracteres na senha temporária", ["Senha temporária"]],
])("a recusa %i %s marca o campo dela, sem Recarregar cadastros, até o campo mudar", async (status, refusal, cited) => {
  open(server({}, refuse("PUT", status, refusal)));
  await clickWhenReady("Editar pessoa");
  click("Salvar alterações");
  expect((await screen.findByRole("alert")).textContent).toBe(refusal);
  expect(invalid()).toEqual(cited);
  expect(screen.queryByRole("button", { name: "Recarregar cadastros" })).toBeNull();
  const other = fields.filter((label) => !cited.includes(label))[0];
  fireEvent.input(field(other), { target: { value: "outro" } });
  expect(invalid()).toEqual(cited);
  fireEvent.input(field(cited[0]), { target: { value: "maria.souza@exemplo.test" } });
  expect(screen.queryByRole("alert")).toBeNull();
  expect(invalid()).toEqual([]);
});

test("o nome acima de 128 caracteres fica inteiro no campo, marcado, e não é enviado", async () => {
  const api = server();
  open(api);
  await clickWhenReady("Editar pessoa");
  fill("Nome", "n".repeat(129));
  click("Salvar alterações");
  expect(field("Nome").value).toHaveLength(129);
  expect(field("Nome").getAttribute("aria-invalid")).toBe("true");
  expect(screen.getByRole("alert").textContent).toContain("Use até 128 caracteres.");
  expect(api.mock.calls.some(([, method]) => method === "PUT")).toBe(false);
});

test("o campo inválido diz o que falta, e a edição recusada deixa o foco no aviso e o que foi digitado", async () => {
  open(server({}, refuse("PUT", 503)));
  await clickWhenReady("Editar pessoa");
  const save = screen.getByRole("button", { name: "Salvar alterações" });
  fill("Nome", "   ");
  fireEvent.click(save);
  expect(screen.getByRole("alert").textContent).toContain("Informe o nome da pessoa.");
  fireEvent.input(field("Nome"), { target: { value: "Nome revisado" } });
  expect(screen.queryByRole("alert")).toBeNull();
  fireEvent.click(save);
  const alert = await screen.findByRole("alert");
  expect(alert.textContent).toContain(
    "O servidor não confirmou a operação. Confira o cadastro antes de tentar novamente. Se o problema persistir, peça à administração para verificar o serviço de identidades.",
  );
  expect(document.activeElement).toBe(alert);
  expect(save.compareDocumentPosition(alert) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
  expect(field("Nome").value).toBe("Nome revisado");
  expect(within(alert).getByRole("button", { name: "Recarregar cadastros" })).toBeTruthy();
});

test.each([
  ["com o texto do servidor", "Este cadastro mudou; recarregue antes de salvar."],
  ["sem texto", undefined],
])("o conflito de revisão %s mantém o formulário e oferece recarregar", async (_, refusal) => {
  const api = server({}, refuse("PUT", 409, refusal));
  open(api);
  await clickWhenReady("Editar pessoa");
  fill("Nome", "Maria atualizada");
  click("Salvar alterações");
  const alert = await screen.findByRole("alert");
  expect(alert.textContent).toContain(refusal ?? "Confira o cadastro atual antes de salvar novamente.");
  expect(invalid()).toEqual([]);
  expect(field("Nome").value).toBe("Maria atualizada");
  expect(sent(api, "PUT").slice(0, 3)).toEqual([
    "administration/people/p1",
    "PUT",
    expect.objectContaining({ name: "Maria atualizada", revision: 1 }),
  ]);
  click("Recarregar cadastros");
  expect(await screen.findByRole("heading", { name: "Maria" })).toBeTruthy();
});

test("mudar só o nome reenvia o cadastro inteiro, com a senha nula para não a trocar", async () => {
  const api = server();
  open(api);
  await clickWhenReady("Editar pessoa");
  expect(field("Senha temporária").required).toBe(false);
  fill("Nome", "Maria atualizada");
  click("Salvar alterações");
  await screen.findByText("Alterações confirmadas.");
  expect(sent(api, "PUT")[2]).toEqual({
    name: "Maria atualizada",
    login: maria.login,
    email: maria.email,
    temporaryPassword: null,
    administrator: maria.administrator,
    profileId: maria.profileId,
    rules: maria.rules,
    revision: maria.revision,
  });
});

test("a senha temporária digitada vai como foi escrita e some ao reabrir", async () => {
  const api = server();
  open(api);
  await clickWhenReady("Editar pessoa");
  fill("Senha temporária", " Senha de teste ");
  click("Salvar alterações");
  await clickWhenReady("Editar pessoa");
  expect(sent(api, "PUT")[2]).toMatchObject({ temporaryPassword: " Senha de teste " });
  expect(field("Senha temporária").value).toBe("");
});

test("de outro administrador a tela só muda o nome: login, e-mail, senha e papel são dele", async () => {
  const api = server({ people: [joao] });
  open(api);
  await clickWhenReady("Editar pessoa");
  const own = (name: string, description: RegExp) =>
    screen.getByRole<HTMLInputElement>("textbox", { name, description }).readOnly;
  expect(own("Login", /Só o próprio administrador altera o login e a senha dele/)).toBe(true);
  expect(own("E-mail", /Só o próprio administrador altera o e-mail dele/)).toBe(true);
  expect(screen.queryByLabelText("Senha temporária")).toBeNull();
  const role = screen.getByRole<HTMLSelectElement>("combobox", {
    name: "Tipo de acesso",
    description: "Só o próprio administrador deixa este papel.",
  });
  expect([role.value, role.disabled]).toEqual(["admin", true]);
  fill("Nome", "João atualizado");
  click("Salvar alterações");
  await screen.findByText("Alterações confirmadas.");
  expect(sent(api, "PUT")[2]).toEqual({
    name: "João atualizado",
    login: "joao",
    temporaryPassword: null,
    email: "maria@exemplo.test",
    administrator: true,
    profileId: null,
    rules: [],
    revision: 1,
  });
});

test("o administrador muda o próprio login, a senha e o papel", async () => {
  const api = server({ people: [joao] });
  open(api, joao.id);
  await clickWhenReady("Editar pessoa");
  fill("Login", "joao.silva");
  fill("Senha temporária", "Senha-de-teste-01");
  fill("Tipo de acesso", "custom");
  click("Salvar alterações");
  await screen.findByText("Alterações confirmadas.");
  expect(sent(api, "PUT")[2]).toMatchObject({
    login: "joao.silva",
    temporaryPassword: "Senha-de-teste-01",
    administrator: false,
  });
});

const LAST = "A empresa precisa de ao menos um administrador.";

test.each([
  ["PUT", "Um administrador não tira o papel de outro administrador.", "Editar pessoa", "Salvar alterações"],
  ["PUT", LAST, "Editar pessoa", "Salvar alterações"],
  ["DELETE", LAST, "Excluir pessoa", "Confirmar exclusão"],
])(
  "a recusa do papel de administrador aparece como o servidor a mandou (%s: %s)",
  async (verb, refusal, start, confirm) => {
    open(server({ people: [joao] }, refuse(verb, 409, refusal)), joao.id);
    await clickWhenReady(start);
    click(confirm);
    expect((await screen.findByRole("alert")).textContent).toContain(refusal);
    expect(screen.getByRole("button", { name: confirm })).toBeTruthy();
  },
);

test("o e-mail de recuperação se edita", async () => {
  const api = server();
  open(api);
  await clickWhenReady("Editar pessoa");
  expect([field("E-mail").type, field("E-mail").value]).toEqual(["email", "maria@exemplo.test"]);
  fill("E-mail", "  nova@exemplo.test ");
  click("Salvar alterações");
  await screen.findByText("Alterações confirmadas.");
  expect(sent(api, "PUT")[2]).toMatchObject({ email: "nova@exemplo.test" });
});

test("a pessoa que já é do ERP se inclui só pelo login, e o que ela não achou lá marca o campo", async () => {
  let known = false;
  const missing = refuse("POST", 404, "Login não encontrado no ERP.");
  const api = server({ peopleSource: "shared" }, (path, method) => (known ? undefined : missing(path, method)));
  open(api);
  await clickWhenReady("Cadastrar pessoa");
  for (const label of ["Nome", "E-mail", "Senha temporária"]) expect(screen.queryByLabelText(label)).toBeNull();
  const description = "O login que a pessoa já usa no ERP. O nome e o e-mail vêm de lá.";
  const login = screen.getByRole<HTMLInputElement>("textbox", { name: "Login", description });
  expect([login.required, login.readOnly]).toEqual([true, false]);
  fill("Login", " miguel ");
  click("Salvar pessoa");
  expect((await screen.findByRole("alert")).textContent).toContain("Login não encontrado no ERP.");
  expect(login.getAttribute("aria-invalid")).toBe("true");
  known = true;
  click("Salvar pessoa");
  await screen.findByText("Alterações confirmadas.");
  expect(api.mock.calls.filter(([, method]) => method === "POST").at(-1)?.[2]).toEqual({
    id: expect.stringMatching(/^[0-9a-f-]{36}$/),
    name: "",
    login: "miguel",
    email: "",
    temporaryPassword: null,
    administrator: false,
    profileId: null,
    rules: [],
  });
});

test.each([
  ["o nome", "O nome deste login no ERP passa de 128 caracteres; corrija no ERP"],
  ["o e-mail", "O e-mail deste login no ERP não é válido; corrija no ERP"],
])("%s que não vale aqui se corrige no ERP: o aviso da tela diz isso, e o Login fica marcado", async (_, refusal) => {
  open(server({ peopleSource: "shared" }, refuse("POST", 400, refusal)));
  await clickWhenReady("Cadastrar pessoa");
  fill("Login", "miguel");
  click("Salvar pessoa");
  expect((await screen.findByRole("alert")).textContent).toBe(refusal);
  // O motivo aparece uma vez só, no aviso: o campo fica marcado e mantém a própria ajuda.
  const description = "O login que a pessoa já usa no ERP. O nome e o e-mail vêm de lá.";
  const login = screen.getByRole("textbox", { name: "Login", description });
  expect(login.getAttribute("aria-invalid")).toBe("true");
  expect(screen.queryByRole("button", { name: "Recarregar cadastros" })).toBeNull();
  // A marca sai com a digitação, e não com a troca do valor.
  fireEvent.input(login, { target: { value: "miguel.a" } });
  expect(login.getAttribute("aria-invalid")).toBeNull();
});

test.each([
  ["outra pessoa", maria],
  ["outro administrador", joao],
])("os dados de login de %s que é do ERP aparecem travados, e o acesso se muda", async (_, person) => {
  const api = server({ people: [person], peopleSource: "shared" });
  open(api);
  await clickWhenReady("Editar pessoa");
  const description = "Mantido no ERP: só muda por lá.";
  for (const [name, value] of [
    ["Nome", person.name],
    ["Login", person.login],
    ["E-mail", person.email],
  ]) {
    const kept = screen.getByRole<HTMLInputElement>("textbox", { name, description });
    expect([kept.value, kept.readOnly]).toEqual([value, true]);
  }
  expect(screen.queryByLabelText("Senha temporária")).toBeNull();
  if (!person.administrator) fill("Perfil", reader.id);
  click("Salvar alterações");
  await screen.findByText("Alterações confirmadas.");
  const { name, login, email, administrator } = person;
  const profileId = administrator ? null : reader.id;
  const kept = { name, login, email, administrator, temporaryPassword: null };
  expect(sent(api, "PUT")[2]).toEqual({ ...kept, profileId, rules: [], revision: 1 });
});

test("a exclusão diz o nome que fica nos registros e só grava depois de confirmar, com a revisão", async () => {
  const api = server();
  open(api);
  await clickWhenReady("Excluir pessoa");
  expect(screen.getByText("Maria (Removido)")).toBeTruthy();
  click("Cancelar");
  expect(api.mock.calls.some(([, method]) => method === "DELETE")).toBe(false);
  await clickWhenReady("Excluir pessoa");
  click("Confirmar exclusão");
  await screen.findByText("Exclusão confirmada.");
  expect(sent(api, "DELETE")).toEqual(["administration/people/p1?revision=1", "DELETE"]);
});

test("o campo recusado ao enviar mostra a mensagem da tela, sem a bolha do navegador, e o primeiro recebe o foco", async () => {
  open(server());
  await clickWhenReady("Cadastrar pessoa");
  click("Salvar pessoa");
  expect(document.activeElement).toBe(field("Nome"));
  expect(screen.getAllByRole("alert")).toHaveLength(3);
  fireEvent.input(field("Nome"), { target: { value: "Bia" } });
  click("Salvar pessoa");
  expect(document.activeElement).toBe(field("Login"));
  // Barrar o evento é o que tira a bolha, que cobriria a mensagem.
  expect(fireEvent.invalid(field("Login"))).toBe(false);
});

test("sem ninguém cadastrado, a tela diz isso e oferece cadastrar", async () => {
  open(server({ people: [] }));
  expect(await screen.findByText("Nenhuma pessoa cadastrada.")).toBeTruthy();
  expect(screen.getByRole("button", { name: "Cadastrar pessoa" })).toBeTruthy();
});

test("a busca vai ao servidor depois da pausa na digitação e diz quando ninguém foi encontrado", async () => {
  const api = server({}, (path) => (path.includes("?q=") ? { items: [], next: null } : undefined));
  open(api);
  fireEvent.change(await screen.findByLabelText("Buscar pessoa"), { target: { value: "  Ana Paula " } });
  expect(await screen.findByText("Nenhuma pessoa encontrada.")).toBeTruthy();
  expect(api.mock.calls.map(([path]) => path)).toContain("administration/people?q=Ana%20Paula");
});

test("a busca recusada mostra o motivo, e a que falha avisa, sem dizer que ninguém foi encontrado", async () => {
  const api = server({}, (path) => {
    if (path.endsWith("?q=m")) throw new ApiError(400, said("Busque com até 100 caracteres."));
    if (path.endsWith("?q=ma")) throw Error();
  });
  open(api);
  const search = await screen.findByLabelText("Buscar pessoa");
  fireEvent.change(search, { target: { value: "m" } });
  expect(await screen.findByText("Busque com até 100 caracteres.")).toBeTruthy();
  expect(search.getAttribute("aria-invalid")).toBe("true");
  expect(screen.queryByText("Nenhuma pessoa encontrada.")).toBeNull();
  fireEvent.change(search, { target: { value: "ma" } });
  expect(await screen.findByText("Lista de pessoas indisponível.")).toBeTruthy();
});

test("a busca acima do limite é recusada pela tela, com o campo marcado, sem ir ao servidor", async () => {
  const api = server();
  open(api);
  const search = await screen.findByLabelText("Buscar pessoa");
  fireEvent.change(search, { target: { value: "  " + "m".repeat(101) + " " } });
  expect(screen.getByRole("alert").textContent).toBe("Busque com até 100 caracteres.");
  expect(search.getAttribute("aria-invalid")).toBe("true");
  expect(screen.queryByText("Nenhuma pessoa encontrada.")).toBeNull();
  await new Promise((settled) => setTimeout(settled, 350));
  expect(api.mock.calls.filter(([path]) => path.includes("?q="))).toEqual([]);
});

test("a lista de pessoas cresce por Mostrar mais", async () => {
  const api = server({ people: [maria, joao] }, (path) => {
    if (path === "administration/people") return { items: [maria], next: "c 1" };
    if (path === "administration/people?after=c%201") return { items: [joao], next: null };
    return undefined;
  });
  open(api);
  await clickWhenReady("Mostrar mais");
  expect(await screen.findByRole("button", { name: /João/ })).toBeTruthy();
  expect(screen.getByRole("button", { name: /Maria/ })).toBeTruthy();
  expect(screen.queryByRole("button", { name: "Mostrar mais" })).toBeNull();
});

test("o perfil escolhido já marca o que concede, e a pessoa grava só a diferença para ele", async () => {
  const api = server();
  open(api);
  await clickWhenReady("Editar pessoa");
  expect(marked()).toEqual([]);
  fireEvent.change(screen.getByLabelText("Perfil"), { target: { value: "pr1" } });
  expect(screen.getByText("Vê os parceiros sem alterar.")).toBeTruthy();
  expect(marked()).toEqual(["Consultar"]);
  expect(screen.getByText("Parceiros · 1 de 3 marcadas")).toBeTruthy();
  fireEvent.click(screen.getByLabelText("Marcar todos · Parceiros"));
  expect(marked()).toHaveLength(3);
  fireEvent.click(screen.getByLabelText("Desmarcar todos · Parceiros"));
  expect(marked()).toEqual([]);
  click("Salvar alterações");
  await screen.findByText("Alterações confirmadas.");
  expect(sent(api, "PUT")[2]).toMatchObject({
    profileId: "pr1",
    rules: [{ key: "parties.open", decision: "deny" }],
  });
});

test("na pessoa, a caixa marca o que ela exige, a tela explica por quê, e desmarcar tira o que depende dela", async () => {
  const api = server();
  open(api);
  await clickWhenReady("Editar pessoa");
  expect(
    screen.getByText(
      "“Cadastrar e alterar” pede “Consultar” e “Documentos e contatos”: marcar uma caixa marca também o que ela pede, e desmarcar tira o que depende dela.",
    ),
  ).toBeTruthy();
  fireEvent.click(box("Cadastrar e alterar"));
  expect(marked()).toHaveLength(3);
  fireEvent.click(box("Documentos e contatos"));
  expect(marked()).toEqual(["Consultar"]);
  click("Salvar alterações");
  await screen.findByText("Alterações confirmadas.");
  expect(sent(api, "PUT")[2]).toMatchObject({ rules: [{ key: "parties.open", decision: "allow" }] });
});

test("a regra que ficou sem o que exige é recusada com o texto do servidor", async () => {
  const refusal = "Marque Consultar e Documentos e contatos em Parceiros para Cadastrar e alterar";
  open(server({}, refuse("PUT", 400, refusal)));
  await clickWhenReady("Editar pessoa");
  click("Salvar alterações");
  expect((await screen.findByRole("alert")).textContent).toBe(refusal);
  expect(invalid()).toEqual([]);
});

test("administrar pessoas não é permissão de perfil nem de pessoa", async () => {
  open(server());
  await clickWhenReady("Editar pessoa");
  expect(screen.queryByLabelText("Permissões · Administrar pessoas")).toBeNull();
  click("Cancelar");
  click("Gerenciar perfis");
  click("Criar perfil");
  expect(screen.queryByLabelText("Permissões · Administrar pessoas")).toBeNull();
});

test("cria um perfil com descrição e acessos", async () => {
  const api = server();
  open(api);
  await clickWhenReady("Gerenciar perfis");
  click("Criar perfil");
  fill("Nome do perfil", " Cadastro ");
  fill("Descrição", " Inclui parceiros ");
  fireEvent.click(box("Cadastrar e alterar"));
  expect(marked()).toHaveLength(3);
  fireEvent.click(box("Consultar"));
  expect(marked()).toEqual([]);
  fireEvent.click(screen.getByLabelText("Marcar todos · Parceiros"));
  click("Salvar perfil");
  await screen.findByText("Alterações confirmadas.");
  const [path, , body] = sent(api, "POST");
  expect(path).toBe("administration/profiles");
  expect(body).toEqual({
    id: expect.stringMatching(/^[0-9a-f-]{36}$/),
    name: "Cadastro",
    description: "Inclui parceiros",
    rights: ["parties.open", "parties.write", "parties.data.contacts"],
  });
  click("Voltar às pessoas");
  expect(await screen.findByRole("heading", { name: "Pessoas e acessos" })).toBeTruthy();
});

test("o perfil sem nome ou sem acesso nenhum é recusado na tela, e a recusa sai quando se corrige", async () => {
  const api = server();
  open(api);
  await clickWhenReady("Gerenciar perfis");
  click("Criar perfil");
  expect(screen.queryByRole("alert")).toBeNull();
  click("Salvar perfil");
  expect(screen.getByRole("alert").textContent).toBe("Informe o nome do perfil.");
  fill("Nome do perfil", "p".repeat(129));
  expect(screen.getByRole("alert").textContent).toBe("Use até 128 caracteres no nome do perfil (tem 129).");
  expect(field("Nome do perfil").getAttribute("aria-invalid")).toBe("true");
  fill("Nome do perfil", "Cadastro");
  expect(screen.queryByRole("alert")).toBeNull();
  click("Salvar perfil");
  expect(screen.getByRole("alert").textContent).toBe("Marque ao menos um acesso.");
  fireEvent.click(screen.getByLabelText("Marcar todos · Parceiros"));
  expect(screen.queryByRole("alert")).toBeNull();
  expect(api.mock.calls.some(([, method]) => method === "POST")).toBe(false);
});

const profileRefusal = async (status: number, refusal: string) => {
  open(server({}, refuse("POST", status, refusal)));
  await clickWhenReady("Gerenciar perfis");
  click("Criar perfil");
  fill("Nome do perfil", "Consulta");
  fireEvent.click(box("Consultar"));
  click("Salvar perfil");
  await waitFor(() => expect(field("Nome do perfil").getAttribute("aria-invalid")).toBe("true"));
  fill("Nome do perfil", "Cadastro");
  expect(field("Nome do perfil").getAttribute("aria-invalid")).toBeNull();
  expect(screen.queryByRole("alert")).toBeNull();
};
test("o nome de perfil repetido fica marcado até mudar", () =>
  profileRefusal(409, "Já existe um perfil com esse nome"));
test("o nome de perfil que o servidor não aceita fica marcado até mudar", () =>
  profileRefusal(400, "Nome ou descrição inválida"));

const confirmation = (title: string) =>
  [...checkNotNull(screen.getByRole("heading", { name: title }).parentElement, title).querySelectorAll("p")].map(
    (p) => p.textContent,
  );

test("o perfil em uso avisa quantos o usam ao editar e ao excluir, e a exclusão leva a revisão", async () => {
  const api = server({ profiles: [{ ...reader, members: 1 }] });
  open(api);
  await clickWhenReady("Gerenciar perfis");
  expect(screen.getByText("1 pessoa")).toBeTruthy();
  click("Editar perfil");
  expect(screen.getByText("1 pessoa usa este perfil; as mudanças valem para ela.")).toBeTruthy();
  click("Salvar perfil");
  await screen.findByText("Alterações confirmadas.");
  expect(sent(api, "PUT").slice(0, 3)).toEqual([
    "administration/profiles/pr1",
    "PUT",
    { name: "Consulta", description: "Vê os parceiros sem alterar.", rights: ["parties.open"], revision: 3 },
  ]);
  await clickWhenReady("Excluir perfil");
  expect(confirmation("Excluir Consulta?")).toEqual([
    "1 pessoa usa este perfil e perderá os acessos dele. Sua conta e seus registros serão preservados.",
  ]);
  click("Confirmar exclusão");
  await screen.findByText("Exclusão confirmada.");
  expect(sent(api, "DELETE")).toEqual(["administration/profiles/pr1?revision=3", "DELETE"]);
});

test.each([
  [2, "2 pessoas usam este perfil e perderão os acessos dele. Suas contas e seus registros serão preservados."],
  [0, "Ninguém usa este perfil."],
])("excluir um perfil com %i pessoas diz quem perde os acessos", async (members, text) => {
  open(server({ profiles: [{ ...reader, members }] }));
  await clickWhenReady("Gerenciar perfis");
  click("Excluir perfil");
  expect(confirmation("Excluir Consulta?")).toEqual([text]);
  click("Cancelar");
  expect(screen.getByRole("heading", { name: "Perfis de acesso" })).toBeTruthy();
});

test("sem perfil nenhum, a tela diz isso", async () => {
  open(server({ profiles: [] }));
  await clickWhenReady("Gerenciar perfis");
  expect(screen.getByText(/^Nenhum perfil cadastrado\./)).toBeTruthy();
});

test.each([
  [403, "Acesso negado."],
  [404, "O cadastro não existe mais. Recarregue os cadastros para ver a lista atual."],
  [500, "O servidor não confirmou a operação. Confira os dados antes de reenviar."],
  [503, "O servidor não confirmou a operação. Confira os dados antes de reenviar."],
])("a exclusão recusada com %i avisa e deixa recarregar os perfis", async (status, message) => {
  open(server({}, refuse("DELETE", status)));
  await clickWhenReady("Gerenciar perfis");
  click("Excluir perfil");
  click("Confirmar exclusão");
  await screen.findByText(message);
  click("Recarregar cadastros");
  expect(await screen.findByRole("heading", { name: "Consulta" })).toBeTruthy();
});

const entry = {
  id: 90,
  at: "2026-12-03T12:00:00Z",
  actorName: "Administrador" as string | null,
  action: "admin.grant",
  target: "matriz/p1",
  result: "allowed",
  reason: "administrator=false → true",
  ip: "203.0.113.7" as string | null,
  occurrences: 1,
  lastAt: null as string | null,
};

test("o histórico mostra quem fez o quê, soma negativas, troca ids por nomes e pagina para trás", async () => {
  const person = "1433ce95-2b48-43dd-849f-b083b9b135ef";
  const denied = {
    ...entry,
    id: 89,
    actorName: null,
    action: "parties.open",
    result: "denied",
    reason: "",
    occurrences: 12,
    lastAt: "2026-12-03T12:00:40Z",
    ip: null,
  };
  const login = { ...denied, id: 88, action: "context.read", occurrences: 1, lastAt: null };
  const renamed = { ...entry, id: 86, action: "access.profile", target: `matriz/${person}`, reason: "- → pr1" };
  const api = server({}, (path) => {
    if (path === "administration/history")
      return { entries: [entry, denied, login, renamed], next: 86, names: { [person]: "Bia" } };
    if (path === "administration/history?before=86")
      return { entries: [{ ...entry, id: 10, action: "custom.key" }], next: null, names: {} };
    return undefined;
  });
  renderWithCompany(<UserAdministration />, { api, companyId: "matriz" });
  await clickWhenReady("Histórico de acessos");
  const table = await screen.findByRole("table");
  const rows = [...table.querySelectorAll("tbody tr")].map((row) =>
    [...row.querySelectorAll("td")].map((cell) => cell.textContent),
  );
  expect(rows[0]).toEqual([
    "03/12/2026, 09:00:00",
    "Administrador",
    "Tornou administrador",
    "p1",
    "Permitido",
    "Tipo de acesso: Personalizado → Administrador",
    "203.0.113.7",
  ]);
  expect(rows[1]).toEqual([
    "03/12/2026, 09:00:00 até 03/12/2026, 09:00:40",
    "Conta desconhecida",
    "Parceiros · Consultar",
    "p1",
    "Negado (12 vezes)",
    "",
    "—",
  ]);
  // O alvo é um dado como os outros da linha: só o fim da negativa repetida é letra menor.
  expect([...table.querySelectorAll("td small")].map((small) => small.textContent?.trim())).toEqual([
    "até 03/12/2026, 09:00:40",
  ]);
  expect(rows[2][2]).toBe("Tentou entrar no Financeiro");
  expect(rows[3].slice(2, 6)).toEqual(["Trocou o perfil", "Bia", "Permitido", "sem perfil → Consulta"]);
  click("Mais antigos");
  expect(await screen.findByText("custom.key")).toBeTruthy();
  expect(screen.queryByRole("button", { name: "Mais antigos" })).toBeNull();
  click("Mais recentes");
  expect(await screen.findByText("Tornou administrador")).toBeTruthy();
  click("Voltar às pessoas");
  expect(await screen.findByText("Pessoas e acessos")).toBeTruthy();
});

test("o histórico indisponível oferece nova tentativa", async () => {
  let fail = true;
  const api = server({}, (path) => {
    if (!path.startsWith("administration/history")) return undefined;
    if (fail) throw new ApiError(503);
    return { entries: [], next: null, names: {} };
  });
  open(api);
  await clickWhenReady("Histórico de acessos");
  expect(await screen.findByText(/Histórico indisponível/)).toBeTruthy();
  fail = false;
  click("Tentar novamente");
  expect(await screen.findByText(/^Nenhum registro ainda\./)).toBeTruthy();
});

const puts = (api: Server) => api.mock.calls.filter(([, method]) => method === "PUT");

/** Uma releitura que só responde quando o teste manda. */
function held() {
  let release: (value: unknown) => void = () => undefined;
  const answer = new Promise((done) => (release = done));
  return { answer, release };
}

/**
 * Depois de salvar, a releitura pode demorar. Se os valores antigos saíssem com a revisão nova, a permissão recém-retirada
 * voltaria sem conflito nenhum. A pessoa só volta a ser editável com a leitura nova; o perfil, que fica na lista, abre como
 * estava e leva a revisão antiga, que o servidor recusa.
 */
test("a pessoa recém-salva só volta a ser editável com os valores e a revisão da leitura nova", async () => {
  const granted = { ...maria, rules: [{ key: "parties.open", decision: "allow" }] };
  const reread = held();
  let saved = false;
  const api = server({ people: [granted] }, (path, method) => {
    if (method === "PUT") saved = true;
    else if (saved && path === "administration/people/p1") return reread.answer;
  });
  open(api);
  await clickWhenReady("Editar pessoa");
  fireEvent.click(box("Consultar"));
  click("Salvar alterações");
  await screen.findByText("Alterações confirmadas.");
  expect(screen.queryByRole("button", { name: /^(Editar|Excluir) pessoa$/ })).toBeNull();
  await act(async () => reread.release({ ...granted, name: "Maria Lima", rules: [], revision: 2 }));
  click("Editar pessoa");
  expect([field("Nome").value, marked()]).toEqual(["Maria Lima", []]);
  click("Salvar alterações");
  await waitFor(() => expect(puts(api)).toHaveLength(2));
  expect(puts(api)[1][2]).toMatchObject({ name: "Maria Lima", rules: [], revision: 2 });
});

test("o perfil reaberto logo depois de salvar não leva valores de uma leitura com a revisão de outra", async () => {
  const writer = { ...reader, rights: ["parties.open", "parties.data.contacts"] };
  const reread = held();
  let saved = false;
  const api = server({ profiles: [writer] }, (path, method) => {
    if (method === "PUT") saved = true;
    else if (saved && path === "administration") return reread.answer;
  });
  open(api);
  await clickWhenReady("Gerenciar perfis");
  click("Editar perfil");
  fireEvent.click(box("Documentos e contatos"));
  click("Salvar perfil");
  await screen.findByText("Alterações confirmadas.");
  click("Editar perfil");
  await act(async () => reread.release({ modules, profiles: [{ ...reader, name: "Leitura", revision: 4 }] }));
  expect([field("Nome do perfil").value, marked()]).toEqual(["Consulta", ["Consultar", "Documentos e contatos"]]);
  click("Salvar perfil");
  await waitFor(() => expect(puts(api)).toHaveLength(2));
  expect(puts(api)[1][2]).toMatchObject({
    name: "Consulta",
    rights: writer.rights,
    revision: 3,
  });
});

test("a exclusão do perfil leva a revisão que a tela mostrava quando foi pedida", async () => {
  const reread = held();
  let saved = false;
  const api = server({}, (path, method) => {
    if (method === "PUT") saved = true;
    else if (saved && path === "administration") return reread.answer;
  });
  open(api);
  await clickWhenReady("Gerenciar perfis");
  click("Editar perfil");
  click("Salvar perfil");
  await screen.findByText("Alterações confirmadas.");
  click("Excluir perfil");
  await act(async () => reread.release({ modules, profiles: [{ ...reader, members: 2, revision: 4 }] }));
  click("Confirmar exclusão");
  await waitFor(() => expect(sent(api, "DELETE")[0]).toBe("administration/profiles/pr1?revision=3"));
});

test("o cadastro que não pôde ser lido avisa e oferece nova tentativa, sem parecer que ainda consulta", async () => {
  let down = true;
  const api = server({}, (path) => {
    if (down && path === "administration/people/p1") throw new ApiError(503);
  });
  open(api);
  expect((await screen.findByRole("alert")).textContent).toContain("Cadastro da pessoa indisponível.");
  expect(screen.queryByText("Consultando a pessoa…")).toBeNull();
  down = false;
  click("Tentar novamente");
  expect(await screen.findByRole("button", { name: "Editar pessoa" })).toBeTruthy();
  expect(screen.queryByRole("alert")).toBeNull();
});

test("a lista que não pôde ser lida oferece nova tentativa, e nenhuma pessoa parece estar em consulta", async () => {
  let down = true;
  const api = server({}, (path) => {
    if (down && path === "administration/people") throw new ApiError(503);
  });
  open(api);
  expect((await screen.findByRole("alert")).textContent).toContain("Lista de pessoas indisponível.");
  expect(screen.queryByText("Consultando a pessoa…")).toBeNull();
  down = false;
  click("Tentar novamente");
  expect(await screen.findByRole("button", { name: "Editar pessoa" })).toBeTruthy();
});

test("limpar a busca que não achou ninguém mantém o campo e o foco até a lista voltar", async () => {
  const unfiltered = held();
  let searched = false;
  const api = server({}, (path) => {
    if (path.includes("?q=")) {
      searched = true;
      return { items: [], next: null };
    }
    if (searched && path === "administration/people") return unfiltered.answer;
  });
  open(api);
  const search = await screen.findByLabelText<HTMLInputElement>("Buscar pessoa");
  search.focus();
  fireEvent.change(search, { target: { value: "zz" } });
  await screen.findByText("Nenhuma pessoa encontrada.");
  fireEvent.change(search, { target: { value: "" } });
  const whole = () => api.mock.calls.filter(([path]) => path === "administration/people").length;
  expect(screen.queryByText("Nenhuma pessoa cadastrada.")).toBeNull();
  await waitFor(() => expect(whole()).toBe(2));
  expect(screen.queryByText("Nenhuma pessoa cadastrada.")).toBeNull();
  expect(document.activeElement).toBe(search);
  await act(async () => unfiltered.release({ items: [maria], next: null }));
  expect(screen.getByRole("button", { name: /Maria/, pressed: true })).toBeTruthy();
  expect(document.activeElement).toBe(search);
});

test("quem passa a administrador não leva as regras pessoais que a tela deixou de mostrar", async () => {
  const api = server({ people: [{ ...maria, rules: [{ key: "parties.open", decision: "allow" }] }] });
  open(api);
  await clickWhenReady("Editar pessoa");
  fill("Tipo de acesso", "admin");
  click("Salvar alterações");
  await screen.findByText("Alterações confirmadas.");
  expect(sent(api, "PUT")[2]).toMatchObject({ administrator: true, rules: [], profileId: null });
});
