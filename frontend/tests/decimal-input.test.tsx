import { fireEvent, render, screen } from "@testing-library/react";
import { expect, test, vi } from "vitest";
import { AmountInput } from "../packages/shared/src/ui/AmountInput";
import { EntryForm } from "../packages/shared/src/ui/EntryForm";
import { renderWithCompany } from "./support/renderWithCompany";

/** Todo campo em reais corta a 3ª casa enquanto se digita e troca o ponto pela vírgula. */
const type = (label: string, value: string) => {
  const input = screen.getByLabelText<HTMLInputElement>(label);
  fireEvent.change(input, { target: { value } });
  return input.value;
};

test("o campo em reais corta a 3ª casa, mantém a vírgula recém-digitada e só aceita dígitos", () => {
  render(<AmountInput aria-label="Valor" defaultValue="1,5" />);
  const input = screen.getByLabelText<HTMLInputElement>("Valor");
  expect([input.type, input.inputMode, input.value]).toEqual(["text", "decimal", "1,5"]);
  expect([input.pattern, input.title]).toEqual([
    String.raw`\d+(,\d{1,2})?`,
    "Use até duas casas decimais, com vírgula",
  ]);
  expect(type("Valor", "10,555")).toBe("10,55");
  expect(type("Valor", "1.555")).toBe("1,55");
  expect(type("Valor", "2,")).toBe("2,");
  expect(type("Valor", "-5x")).toBe("5");
  expect(type("Valor", "")).toBe("");
});

test("o formulário corta a 3ª casa e envia o texto canônico", async () => {
  const submit = vi.fn(async () => undefined);
  renderWithCompany(
    <EntryForm
      command="test.money"
      label="Registrar"
      fields={[{ name: "amount", label: "Valor", kind: "money" }]}
      submit={submit}
      done={vi.fn()}
    />,
    { api: vi.fn() },
  );
  expect(type("Valor", "10,555")).toBe("10,55");
  fireEvent.click(screen.getByRole("button", { name: "Registrar" }));
  expect(await screen.findByText("Registro confirmado.")).toBeTruthy();
  expect(submit).toHaveBeenCalledWith(expect.stringMatching(/^[0-9a-f-]{36}$/), { amount: "10.55" });
});
