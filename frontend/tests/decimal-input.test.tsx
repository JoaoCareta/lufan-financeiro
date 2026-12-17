import { fireEvent, screen } from "@testing-library/react";
import { expect, test, vi } from "vitest";
import { EntryForm, type EntryField } from "../packages/shared/src/ui/EntryForm";
import { renderWithCompany } from "./support/renderWithCompany";

/** O campo em reais fala português: vírgula nos centavos e ponto no milhar. O que a pessoa escreveu nunca muda sozinho. */
const amount: EntryField = { name: "amount", label: "Valor", kind: "money" };
const input = () => screen.getByLabelText<HTMLInputElement>("Valor");
const put = (value: string) => {
  fireEvent.change(input(), { target: { value } });
  return input().value;
};
const send = () => fireEvent.click(screen.getByRole("button", { name: "Registrar" }));

function open(field = amount) {
  const submit = vi.fn(async () => undefined);
  renderWithCompany(
    <EntryForm command="test.money" label="Registrar" fields={[field]} submit={submit} confirmed={vi.fn()} />,
    { api: vi.fn() },
  );
  return submit;
}

const readings = [
  ["1.500", "1500"],
  ["1.234,56", "1234.56"],
  ["1.234.567,8", "1234567.8"],
  ["1500,5", "1500.5"],
];

test.each(readings)("%s digitado tecla por tecla fica como foi escrito e vale %s", async (typed, value) => {
  const submit = open();
  expect([input().type, input().inputMode]).toEqual(["text", "decimal"]);
  for (let size = 1; size <= typed.length; size++) expect(put(typed.slice(0, size))).toBe(typed.slice(0, size));
  send();
  expect(await screen.findByText("Registro confirmado.")).toBeTruthy();
  expect(submit).toHaveBeenCalledWith(expect.stringMatching(/^[0-9a-f-]{36}$/), { amount: value });
});

test.each([...readings, ["R$ 1.234,56", "1234.56"], ["  10,5  ", "10.5"]])(
  "%s colado de uma vez vale %s",
  async (pasted, value) => {
    const submit = open();
    expect(put(pasted)).toBe(pasted);
    send();
    expect(await screen.findByText("Registro confirmado.")).toBeTruthy();
    expect(submit).toHaveBeenCalledWith(expect.anything(), { amount: value });
  },
);

const SHAPE = "Valor: informe um valor como 1.234,56, com até 12 dígitos inteiros e duas casas decimais.";
test.each([
  ["1.5", SHAPE],
  ["0.50", SHAPE],
  ["1,234.56", SHAPE],
  ["-5", SHAPE],
  ["10 reais", SHAPE],
  ["1.000.000.000.000", SHAPE],
  ["10,555", "Informe no máximo 2 casas decimais."],
])("%s é recusado com o motivo, fica no campo como foi escrito e não é enviado", async (typed, reason) => {
  const submit = open();
  expect(put(typed)).toBe(typed);
  send();
  expect(await screen.findByText(reason)).toBeTruthy();
  expect([input().value, input().getAttribute("aria-invalid")]).toEqual([typed, "true"]);
  expect(submit).not.toHaveBeenCalled();
});

test("o valor do servidor abre com vírgula e volta o mesmo", async () => {
  const submit = open({ ...amount, defaultValue: "1234.5" });
  expect(input().value).toBe("1234,5");
  send();
  expect(await screen.findByText("Registro confirmado.")).toBeTruthy();
  expect(submit).toHaveBeenCalledWith(expect.anything(), { amount: "1234.5" });
});
