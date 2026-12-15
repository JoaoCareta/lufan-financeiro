import { StrictMode } from "react";
import { act, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, expect, test, vi } from "vitest";
import { AppShell } from "../packages/app/src/AppShell";
import { menu } from "../packages/app/src/menu";
import { ConfirmDialog } from "../packages/shared/src/ui/ConfirmDialog";

const company = {
  id: "matriz",
  name: "Matriz",
  groupName: "Grupo Demonstração",
  timeZone: "America/Sao_Paulo",
  actions: ["admin.open", "parties.open"],
};

const person = { id: "p1", name: "Maria", login: "maria", administrator: true, profileId: null, effective: [] };

/** Responde à administração e conta as leituras do diretório: cada recarga da tela o relê. */
function serve() {
  const reads = vi.fn();
  vi.stubGlobal(
    "fetch",
    vi.fn(async (path: string) => {
      if (path === "/api/me/context") return Response.json({ accountId: "a", companies: [company] });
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

async function openForm() {
  render(<AppShell token={async () => "jwt"} logout={() => {}} />);
  await screen.findByRole("button", { name: "Cadastrar usuário" });
  await click("Cadastrar usuário");
}

const name = () => screen.queryByLabelText<HTMLInputElement>("Nome");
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

test("formulário enviado ou fechado não conta como alteração pendente", async () => {
  serve();
  await openForm();
  type("Miguel");
  await click("Cancelar");
  await click("Permissões");
  expect(screen.queryByRole("dialog")).toBeNull();
  await screen.findByRole("button", { name: "Cadastrar usuário" });
  await click("Cadastrar usuário");
  type("Miguel");
  await act(async () => {
    fireEvent.submit(screen.getByLabelText("Nome"));
  });
  await click("Permissões");
  expect(screen.queryByRole("dialog")).toBeNull();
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
