import { StrictMode, useState } from "react";
import { act, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, expect, test, vi } from "vitest";
import { AppShell } from "../packages/app/src/AppShell";
import { menu } from "../packages/app/src/menu";
import { useUnsavedEdits } from "../packages/app/src/ReloadGuard";
import { ApiError } from "../packages/shared/src/api/http";
import { ConfirmDialog } from "../packages/shared/src/ui/ConfirmDialog";
import { EntryForm } from "../packages/shared/src/ui/EntryForm";
import { checkNotNull } from "./support/checkNotNull";
import { renderWithCompany } from "./support/renderWithCompany";

const company = {
  id: "matriz",
  name: "Matriz",
  groupName: "Grupo Demonstração",
  timeZone: "America/Sao_Paulo",
  actions: ["admin.open", "parties.open"],
};

const person = { id: "p1", name: "Maria", login: "maria", administrator: true, profileId: null, effective: [] };

/** Responde à administração e conta as leituras do diretório: cada recarga da tela o relê. [answer] responde antes. */
function serve(answer: (method?: string) => Response | undefined = () => undefined, companies = [company]) {
  const reads = vi.fn();
  vi.stubGlobal(
    "fetch",
    vi.fn(async (path: string, init?: RequestInit) => {
      const answered = answer(init?.method);
      if (answered) return answered;
      if (path === "/api/me/context") return Response.json({ accountId: "a", companies });
      if (path.endsWith("/administration")) reads();
      if (path.endsWith("/people/p1")) return Response.json(person);
      return Response.json({ modules: [], profiles: [], items: [person], next: null });
    }),
  );
  return reads;
}

const click = async (name: string) => {
  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name }));
  });
};

async function openForm(logout = () => {}) {
  render(<AppShell token={async () => "jwt"} logout={logout} />);
  await screen.findByRole("button", { name: "Cadastrar usuário" });
  await click("Cadastrar usuário");
}

const name = () => screen.queryByLabelText<HTMLInputElement>("Nome");
/** O navegador dispara o envio no formulário, e não no campo: é por ele que a tela conta o que está pendente. */
const submitForm = () => act(async () => void fireEvent.submit(checkNotNull(name()?.form, "formulário")));
const type = (value: string) => fireEvent.change(screen.getByLabelText("Nome"), { target: { value } });

const entries = menu.length;
afterEach(() => menu.splice(entries));

test("clicar de novo na aba aberta recarrega a tela sem perguntar quando nada foi alterado", async () => {
  const reads = serve();
  await openForm();
  expect(reads).toHaveBeenCalledTimes(1);
  await click("Permissões");
  expect(screen.queryByRole("dialog")).toBeNull();
  await waitFor(() => expect(reads).toHaveBeenCalledTimes(2));
  expect(name()).toBeNull();
});

test("com um cadastro alterado e não salvo, pergunta antes de recarregar e descarta só na confirmação", async () => {
  const reads = serve();
  await openForm();
  type("Miguel");
  await click("Permissões");
  expect(screen.getByRole("dialog", { name: "Recarregar a tela?" })).toBeTruthy();
  await click("Continuar editando");
  expect(screen.queryByRole("dialog")).toBeNull();
  expect(name()?.value).toBe("Miguel");
  await click("Permissões");
  await click("Recarregar e descartar");
  await waitFor(() => expect(reads).toHaveBeenCalledTimes(2));
  expect(name()).toBeNull();
});

test("com um cadastro alterado e não salvo, pergunta antes de trocar de aba e só sai na confirmação", async () => {
  // Outra tela do menu, para haver para onde sair.
  menu.push({ page: "parties", label: "Parceiros", action: "parties.open" });
  serve();
  render(<AppShell token={async () => "jwt"} logout={() => {}} />);
  await screen.findByRole("button", { name: "Parceiros", current: "page" });
  await click("Permissões");
  await screen.findByRole("button", { name: "Cadastrar usuário" });
  await click("Cadastrar usuário");
  type("Miguel");
  await click("Parceiros");
  expect(screen.getByRole("dialog", { name: "Sair desta tela?" })).toBeTruthy();
  await click("Continuar editando");
  expect(screen.getByRole("button", { name: "Permissões", current: "page" })).toBeTruthy();
  expect(name()?.value).toBe("Miguel");
  await click("Parceiros");
  await click("Sair e descartar");
  expect(screen.getByRole("button", { name: "Parceiros", current: "page" })).toBeTruthy();
  expect(window.location.search).toBe("?page=parties");
  await click("Permissões");
  expect(screen.queryByRole("dialog")).toBeNull();
});

test("formulário confirmado ou fechado não conta como alteração pendente", async () => {
  serve();
  await openForm();
  type("Miguel");
  await click("Cancelar");
  await click("Permissões");
  expect(screen.queryByRole("dialog")).toBeNull();
  await screen.findByRole("button", { name: "Cadastrar usuário" });
  await click("Cadastrar usuário");
  type("Miguel");
  await submitForm();
  expect(await screen.findByText("Alterações confirmadas.")).toBeTruthy();
  await click("Permissões");
  expect(screen.queryByRole("dialog")).toBeNull();
});

test("o cadastro recusado pelo servidor continua pendente: sair dele pergunta", async () => {
  serve((method) =>
    method === "POST" ? Response.json({ error: "Login já cadastrado." }, { status: 409 }) : undefined,
  );
  await openForm();
  type("Miguel");
  await submitForm();
  expect(await screen.findByText("Login já cadastrado.")).toBeTruthy();
  await click("Permissões");
  expect(screen.getByRole("dialog", { name: "Recarregar a tela?" })).toBeTruthy();
  expect(name()?.value).toBe("Miguel");
});

test("o lançamento que fica na tela depois de confirmado deixa de ser pendente; o recusado continua", async () => {
  const submit = vi.fn().mockRejectedValueOnce(new ApiError(409, "Conta encerrada.")).mockResolvedValueOnce({});
  function Screen() {
    const edits = useUnsavedEdits();
    const [pending, setPending] = useState("");
    return (
      <main {...edits.watch}>
        <EntryForm
          command="test"
          label="Registrar"
          fields={[{ name: "note", label: "Nota" }]}
          submit={submit}
          done={vi.fn()}
        />
        <button type="button" onClick={() => setPending(String(edits.pending()))}>
          Conferir
        </button>
        <span data-testid="pending">{pending}</span>
      </main>
    );
  }
  renderWithCompany(<Screen />, { api: vi.fn() });
  const check = async () => {
    await click("Conferir");
    return screen.getByTestId("pending").textContent;
  };
  fireEvent.change(screen.getByLabelText("Nota"), { target: { value: "Aluguel" } });
  expect(await check()).toBe("true");
  await click("Registrar");
  expect(screen.getByText("Operação recusada. Conta encerrada.")).toBeTruthy();
  expect(await check()).toBe("true");
  await click("Registrar");
  expect(screen.getByText("Registro confirmado.")).toBeTruthy();
  expect(await check()).toBe("false");
});

test("com um cadastro alterado e não salvo, trocar de empresa pergunta antes", async () => {
  serve(undefined, [company, { ...company, id: "filial", name: "Filial" }]);
  localStorage.setItem("finance.company.a", "matriz");
  await openForm();
  type("Miguel");
  const picker = () => screen.getByLabelText<HTMLSelectElement>("Trocar empresa");
  const choose = () => act(async () => void fireEvent.change(picker(), { target: { value: "filial" } }));
  await choose();
  expect(screen.getByRole("dialog", { name: "Sair desta tela?" })).toBeTruthy();
  await click("Continuar editando");
  expect([picker().value, name()?.value]).toEqual(["matriz", "Miguel"]);
  await choose();
  await click("Sair e descartar");
  expect([picker().value, name()]).toEqual(["filial", null]);
  expect(screen.queryByRole("dialog")).toBeNull();
});

/** A empresa fechada pela releitura do contexto leva a pergunta junto: reaberta, ela não pergunta por uma troca antiga. */
test("a pergunta da troca de empresa não volta depois que a empresa fechou", async () => {
  const companies = [company, { ...company, id: "filial", name: "Filial" }];
  serve(undefined, companies);
  localStorage.setItem("finance.company.a", "matriz");
  await openForm();
  type("Miguel");
  fireEvent.change(screen.getByLabelText("Trocar empresa"), { target: { value: "filial" } });
  expect(screen.getByRole("dialog", { name: "Sair desta tela?" })).toBeTruthy();
  const focus = () => act(async () => window.dispatchEvent(new Event("focus")));
  companies.length = 0;
  await focus();
  expect(screen.getByRole("heading", { level: 1, name: "Nenhuma empresa liberada" })).toBeTruthy();
  companies.push(company);
  await focus();
  expect(await screen.findByRole("button", { name: "Cadastrar usuário" })).toBeTruthy();
  expect(screen.queryByRole("dialog")).toBeNull();
});

test("com um cadastro alterado e não salvo, Sair pergunta antes e só encerra na confirmação", async () => {
  serve();
  const logout = vi.fn();
  await openForm(logout);
  type("Miguel");
  await click("Sair");
  expect(screen.getByRole("dialog", { name: "Sair desta tela?" })).toBeTruthy();
  await click("Continuar editando");
  expect(name()?.value).toBe("Miguel");
  expect(logout).not.toHaveBeenCalled();
  await click("Sair");
  await click("Sair e descartar");
  expect(logout).toHaveBeenCalledOnce();
});

test("o que se digita fora de um formulário, como a busca, não conta como alteração pendente", async () => {
  serve();
  render(<AppShell token={async () => "jwt"} logout={() => {}} />);
  fireEvent.change(await screen.findByLabelText("Buscar pessoa"), { target: { value: "ma" } });
  await click("Permissões");
  expect(screen.queryByRole("dialog")).toBeNull();
});

test("no modo estrito a janela de confirmação abre uma vez só", () => {
  const showModal = vi.spyOn(HTMLDialogElement.prototype, "showModal");
  render(
    <StrictMode>
      <ConfirmDialog title="Excluir?" confirm="Excluir" cancel="Manter" onConfirm={vi.fn()} close={vi.fn()}>
        Texto
      </ConfirmDialog>
    </StrictMode>,
  );
  expect(showModal).toHaveBeenCalledTimes(1);
  showModal.mockRestore();
});
