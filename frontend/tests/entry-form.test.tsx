import { useState } from "react";
import { act, fireEvent, screen } from "@testing-library/react";
import { afterEach, describe, expect, test, vi } from "vitest";
import { ApiError } from "../packages/shared/src/api/http";
import { EntryArea } from "../packages/shared/src/ui/EntryArea";
import { EntryForm, type EntryField } from "../packages/shared/src/ui/EntryForm";
import { boundsRefusal, decimalRefusal, textRefusal } from "../packages/shared/src/ui/entryValues";
import { brokenStorage } from "./support/brokenStorage";
import { checkNotNull } from "./support/checkNotNull";
import { renderWithCompany } from "./support/renderWithCompany";

const date: EntryField = { name: "date", label: "Data", kind: "date" };
const count: EntryField = { name: "installments", label: "Parcelas", kind: "integer", min: "1", max: "3" };
const amount: EntryField = { name: "amount", label: "Valor", kind: "money", min: "0.01" };
const note: EntryField = { name: "note", label: "Observação", maxLength: 5, optional: true };
const choice: EntryField = { name: "account", label: "Conta", options: [{ value: "a", label: "Caixa" }] };

const form = (fields: EntryField[], submit: (id: string, values: object) => Promise<unknown>, done = vi.fn()) =>
  renderWithCompany(<EntryForm command="test.entry" label="Registrar" fields={fields} submit={submit} done={done} />, {
    api: vi.fn(),
  });
const fill = (label: string, value: string) => fireEvent.change(screen.getByLabelText(label), { target: { value } });
const send = (name = "Registrar") => act(async () => fireEvent.click(screen.getByRole("button", { name })));

afterEach(() => vi.restoreAllMocks());

test("a nova tentativa apaga a mensagem da anterior enquanto grava: só fica a da última ação", async () => {
  let saving: (value: unknown) => void = () => undefined;
  const done = vi.fn();
  const submit = vi
    .fn()
    .mockRejectedValueOnce(new ApiError(409, "Entrada recusada: a conta já foi encerrada"))
    .mockReturnValueOnce(new Promise((resolve) => (saving = resolve)));
  form([count], submit, done);
  fill("Parcelas", "2");
  await send();
  expect(screen.getByText("Operação recusada. Entrada recusada: a conta já foi encerrada.")).toBeTruthy();
  fill("Parcelas", "2");
  await send();
  expect(submit).toHaveBeenCalledTimes(2);
  expect(screen.queryByText(/Entrada recusada/)).toBeNull();
  await act(async () => saving({}));
  expect(screen.getByText("Registro confirmado.")).toBeTruthy();
  expect(done).toHaveBeenCalledTimes(2);
});

test("a recusa sem texto do servidor orienta a conferir os dados e a permissão", async () => {
  form([], vi.fn().mockRejectedValue(new ApiError(403)));
  await send();
  expect(screen.getByText("Operação recusada. Confira os dados e a permissão.")).toBeTruthy();
});

test("sem resposta, os campos ficam travados e o reenvio leva a mesma chave e os mesmos valores", async () => {
  const submit = vi.fn().mockRejectedValueOnce(Error("rede")).mockResolvedValueOnce({});
  const view = form([amount, choice, count], submit);
  fill("Valor", "1.010,50");
  fill("Conta", "a");
  fill("Parcelas", "3");
  await send();
  expect(screen.getByText("Resultado pendente. Reenvie para consultar a mesma operação.")).toBeTruthy();
  view.unmount();
  form([amount, { ...choice, options: [] }, count], submit);
  expect(screen.getByRole<HTMLFieldSetElement>("group", { name: "Registrar" }).disabled).toBe(true);
  expect(screen.getByLabelText<HTMLInputElement>("Valor").value).toBe("1.010,50");
  // A conta saiu das opções entre um envio e outro: o valor enviado continua visível.
  expect(screen.getByLabelText<HTMLSelectElement>("Conta").value).toBe("a");
  await send("Reenviar registrar");
  expect(submit.mock.calls[1]).toEqual(submit.mock.calls[0]);
  expect(submit.mock.calls[0][1]).toEqual({ amount: "1010.50", account: "a", installments: 3 });
});

test.each(brokenStorage)(
  "com o armazenamento %s, o aviso pede para reenviar antes de sair, e o reenvio leva a mesma chave",
  async (_, breakStorage) => {
    breakStorage();
    const submit = vi.fn().mockRejectedValueOnce(Error("rede")).mockResolvedValueOnce({});
    const view = form([count], submit);
    fill("Parcelas", "2");
    await send();
    expect(
      screen.getByText(
        "Resultado pendente. Reenvie antes de sair ou recarregar a página: o navegador não guardou este envio.",
      ),
    ).toBeTruthy();
    view.unmount();
    form([count], submit);
    expect(screen.getByLabelText<HTMLInputElement>("Parcelas").value).toBe("2");
    await send("Reenviar registrar");
    expect(submit.mock.calls[1]).toEqual(submit.mock.calls[0]);
    expect(screen.getByRole("button", { name: "Registrar" })).toBeTruthy();
  },
);

test("o rascunho guardado em outro formato não volta à tela", () => {
  const key = 'finance.command.["account","company","test.entry"]';
  const id = crypto.randomUUID();
  for (const stored of [[], { id: "1", values: {} }, { id, values: null }, { id, values: { amount: 1 } }]) {
    sessionStorage.setItem(key, encodeURIComponent(JSON.stringify(stored)));
    const view = form([amount], vi.fn());
    expect(screen.getByRole("button", { name: "Registrar" })).toBeTruthy();
    view.unmount();
  }
  sessionStorage.setItem(key, encodeURIComponent(JSON.stringify({ id, values: { amount: "1.00" } })));
  form([amount], vi.fn());
  expect(screen.getByRole("button", { name: "Reenviar registrar" })).toBeTruthy();
});

test("o campo barrado pelo navegador sai como frase da tela, marcado e com o foco, até mudar", async () => {
  const submit = vi.fn();
  form([amount, date], submit);
  await send();
  expect(screen.getByText("Valor: informe um valor.")).toBeTruthy();
  const value = screen.getByLabelText("Valor");
  expect(value.getAttribute("aria-invalid")).toBe("true");
  expect(document.activeElement).toBe(value);
  fill("Valor", "5,");
  expect(screen.queryByText("Valor: informe um valor.")).toBeNull();
  await send();
  expect(
    screen.getByText("Valor: informe um valor como 1.234,56, com até 12 dígitos inteiros e duas casas decimais."),
  ).toBeTruthy();
  fill("Valor", "0");
  fill("Data", "1999-12-31");
  await send();
  expect(screen.getByText("Data: informe uma data a partir de 01/01/2000.")).toBeTruthy();
  fill("Data", "2026-12-01");
  await send();
  expect(screen.getByText("Valor: informe um valor a partir de 0,01.")).toBeTruthy();
  expect(submit).not.toHaveBeenCalled();
});

/** A última ação tira o formulário da tela, e a confirmação dela fica no lugar até a área reabrir. */
test("a área guarda a confirmação quando a última ação tira o formulário da tela", async () => {
  function Remaining() {
    const [left, setLeft] = useState(1);
    return (
      <>
        <button type="button" onClick={() => setLeft(1)}>
          Reabrir
        </button>
        <button type="button" onClick={() => setLeft(0)}>
          Fechar
        </button>
        <EntryArea open={left > 0}>
          <EntryForm
            command="test.last"
            label="Registrar o último"
            fields={[]}
            submit={async () => undefined}
            done={() => setLeft(0)}
          />
        </EntryArea>
      </>
    );
  }
  renderWithCompany(<Remaining />, { api: vi.fn() });
  await send("Registrar o último");
  expect(screen.queryByRole("button", { name: "Registrar o último" })).toBeNull();
  expect(screen.getByText("Registro confirmado.")).toBeTruthy();
  await send("Reabrir");
  expect(screen.queryByText("Registro confirmado.")).toBeNull();
  await send("Fechar");
  expect(screen.queryByRole("button", { name: "Registrar o último" })).toBeNull();
  expect(screen.queryByText("Registro confirmado.")).toBeNull();
});

describe("recusa do campo antes de enviar", () => {
  const none = { valueMissing: false, rangeOverflow: false, rangeUnderflow: false, stepMismatch: false };
  const missing = { ...none, valueMissing: true };

  test("diz o que falta, com o nome do campo", () => {
    expect(boundsRefusal(date, missing)).toEqual({ name: "date", text: "Data: informe uma data." });
    expect(boundsRefusal(count, missing)?.text).toBe("Parcelas: informe um número.");
    expect(boundsRefusal(amount, missing)?.text).toBe("Valor: informe um valor.");
    expect(boundsRefusal(note, missing)?.text).toBe("Observação: informe um texto.");
    expect(boundsRefusal(choice, missing)?.text).toBe("Conta: escolha uma opção.");
  });

  test("diz o que cabe, com a data em português; sem violação, não há recusa", () => {
    const over = { ...none, rangeOverflow: true };
    const under = { ...none, rangeUnderflow: true };
    expect(boundsRefusal(date, over, "2000-01-01", "2026-12-12")?.text).toBe("Data: informe uma data até 12/12/2026.");
    expect(boundsRefusal(date, under, "2000-01-01")?.text).toBe("Data: informe uma data a partir de 01/01/2000.");
    expect(boundsRefusal(count, over, "1", "3")?.text).toBe("Parcelas: informe um número até 3.");
    expect(boundsRefusal(count, under, "1", "3")?.text).toBe("Parcelas: informe um número a partir de 1.");
    expect(boundsRefusal(count, { ...none, stepMismatch: true })?.text).toBe("Parcelas: informe um número inteiro.");
    expect(boundsRefusal(date, none, "2000-01-01", "2026-12-12")).toBeNull();
  });

  test("o valor em reais com casas a mais recebe a mesma recusa do servidor; vazio só passa se for opcional", () => {
    expect(decimalRefusal([amount], { amount: "0,125" })?.text).toBe("Informe no máximo 2 casas decimais.");
    expect(decimalRefusal([{ ...amount, optional: true }], { amount: "" })).toBeNull();
    expect(decimalRefusal([amount], { amount: "" })).not.toBeNull();
    expect(decimalRefusal([{ ...amount, min: undefined }], { amount: "0" })).toBeNull();
  });

  test("o texto só com espaços é recusado quando obrigatório, e o longo diz quanto tem", () => {
    const name: EntryField = { name: "name", label: "Nome" };
    expect(textRefusal([name, choice], { name: "   ", account: " " })?.text).toBe("Nome: informe um texto.");
    expect(textRefusal([note], { note: "   " })).toBeNull();
    expect(textRefusal([note], { note: "123456" })?.text).toBe("Observação: até 5 caracteres; o texto tem 6.");
  });
});

test("o texto longo demais é recusado pela tela, sem ser cortado nem enviado", async () => {
  const submit = vi.fn(async () => undefined);
  form([note], submit);
  fill("Observação", "123456");
  await send();
  expect(screen.getByText("Observação: até 5 caracteres; o texto tem 6.")).toBeTruthy();
  expect(screen.getByLabelText<HTMLInputElement>("Observação").value).toBe("123456");
  expect(submit).not.toHaveBeenCalled();
  fill("Observação", "");
  await send();
  expect(checkNotNull(submit.mock.lastCall as unknown[] | undefined, "envio")[1]).toEqual({ note: "" });
});
