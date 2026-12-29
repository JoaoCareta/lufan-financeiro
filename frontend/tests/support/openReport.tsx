import { act, fireEvent, render, screen } from "@testing-library/react";
import { vi } from "vitest";
import { AppShell } from "../../packages/app/src/AppShell";

type Opening = {
  address: string;
  /** O título da tela que tem de aparecer. */
  title: string;
  actions: string[];
  /** A resposta de cada leitura da empresa: um corpo, uma recusa ou nada, que vale uma lista vazia. */
  answer: (path: string) => unknown;
};

/** O sistema aberto num relatório. `read` são as leituras da empresa, e `allow` troca as permissões que o servidor anuncia. */
export async function openReport({ address, title, actions, answer }: Opening) {
  window.history.replaceState(null, "", "/" + address);
  const read: string[] = [];
  let allowed = actions;
  vi.stubGlobal(
    "fetch",
    vi.fn(async (url: string) => {
      const company = {
        id: "Matriz",
        name: "Matriz",
        groupName: "Grupo",
        timeZone: "America/Sao_Paulo",
        actions: allowed,
      };
      if (url === "/api/me/context") return Response.json({ accountId: "a", companies: [company] });
      const path = url.replace(/^\/api\/companies\/\w+\//, "");
      read.push(path);
      const answered = await answer(path);
      return answered instanceof Response ? answered : Response.json(answered ?? { items: [], total: null });
    }),
  );
  render(<AppShell token={async () => "jwt"} logout={() => undefined} />);
  await screen.findByRole("heading", { level: 1, name: title });
  return { read, allow: (next: string[]) => void (allowed = next) };
}

export const plain = (text: string | null | undefined) => (text ?? "").replace(/\s/g, " ");
export const button = (name: string) => screen.findByRole("button", { name });
export const click = async (name: string) => {
  const target = await button(name);
  await act(async () => void fireEvent.click(target));
};
export const type = async (label: string, value: string) =>
  fireEvent.change(await screen.findByLabelText(label), { target: { value } });
