import React, { useState } from "react";
import { act, fireEvent, screen, within } from "@testing-library/react";
import { afterEach, describe, expect, expectTypeOf, test, vi } from "vitest";
import { ApiError } from "../packages/shared/src/api/http";
import { EntryForm, type EntryField, type EntryValues } from "../packages/shared/src/ui/EntryForm";
import { boundsRefusal, decimalRefusal, textRefusal } from "../packages/shared/src/ui/entryValues";
import { brokenStorage } from "./support/brokenStorage";
import { checkNotNull } from "./support/checkNotNull";
import { renderWithCompany } from "./support/renderWithCompany";
import { said } from "./support/serverTexts";

const date: EntryField = { name: "date", label: "Data", kind: "date" };
const count: EntryField = { name: "installments", label: "Parcelas", kind: "integer", min: "1", max: "3" };
const amount: EntryField = { name: "amount", label: "Valor", kind: "money", min: "0.01" };
const note: EntryField = { name: "note", label: "Observação", maxLength: 5, optional: true };
const month: EntryField = { name: "competence", label: "Competência", kind: "month" };
const choice: EntryField = { name: "account", label: "Conta", options: [{ value: "a", label: "Caixa" }] };
const days: EntryField = {
  name: "days",
  label: "Dias",
  several: true,
  options: [
    { value: "mon", label: "Segunda" },
    { value: "tue", label: "Terça" },
  ],
  cited: /papel/,
};
const revision: EntryField = { name: "revision", label: "Revisão", kind: "integer", hidden: true, defaultValue: "3" };

type Form = React.ComponentProps<typeof EntryForm>;
const form = (fields: EntryField[], submit: Form["submit"], more: Partial<Form> = {}) =>
  renderWithCompany(
    <EntryForm command="test.entry" label="Registrar" fields={fields} submit={submit} confirmed={vi.fn()} {...more} />,
    { api: vi.fn() },
  );
const field = (label: string) => screen.getByLabelText<HTMLInputElement>(label, { exact: false });
const fill = (label: string, value: string) => fireEvent.change(field(label), { target: { value } });
const send = (name = "Registrar") => act(async () => fireEvent.click(screen.getByRole("button", { name })));

afterEach(() => vi.restoreAllMocks());

test("a nova tentativa apaga a mensagem da anterior enquanto grava: só fica a da última ação", async () => {
  let saving: (value: unknown) => void = () => undefined;
  const confirmed = vi.fn();
  const submit = vi
    .fn()
    .mockRejectedValueOnce(new ApiError(409, said("A conta Caixa está inativa")))
    .mockReturnValueOnce(new Promise((resolve) => (saving = resolve)));
  form([count], submit, { confirmed });
  fill("Parcelas", "2");
  await send();
  expect(screen.getByText("Operação recusada. A conta Caixa está inativa.")).toBeTruthy();
  fill("Parcelas", "2");
  await send();
  expect(submit).toHaveBeenCalledTimes(2);
  expect(screen.queryByText(/está inativa/)).toBeNull();
  expect(confirmed).not.toHaveBeenCalled();
  await act(async () => saving({ id: "r1" }));
  expect(screen.getByText("Registro confirmado.")).toBeTruthy();
  expect(confirmed.mock.calls).toEqual([[{ id: "r1" }]]);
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
  expect(screen.getByText("Resultado pendente. Reenvie para consultar a mesma operação.")).toBeTruthy();
  expect(screen.getByRole<HTMLFieldSetElement>("group", { name: "Registrar" }).disabled).toBe(true);
  expect(screen.getByLabelText<HTMLInputElement>("Valor").value).toBe("1.010,50");
  // A conta saiu das opções entre um envio e outro: ela continua escolhida, sem mostrar o id.
  const account = screen.getByLabelText<HTMLSelectElement>("Conta");
  expect([account.value, account.selectedOptions[0].textContent]).toEqual(["a", "Opção já escolhida"]);
  await send("Reenviar");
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
    const warning =
      "Resultado pendente. Reenvie antes de sair ou recarregar a página: o navegador não guardou este envio.";
    expect(screen.getByText(warning)).toBeTruthy();
    view.unmount();
    form([count], submit);
    // O envio volta da memória da página com o mesmo aviso: recarregar ainda o perderia.
    expect(screen.getByText(warning)).toBeTruthy();
    expect(screen.getByLabelText<HTMLInputElement>("Parcelas").value).toBe("2");
    await send("Reenviar");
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
  expect(screen.getByRole("button", { name: "Reenviar" })).toBeTruthy();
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

describe("recusa do campo antes de enviar", () => {
  const none = {
    valueMissing: false,
    rangeOverflow: false,
    rangeUnderflow: false,
    stepMismatch: false,
    patternMismatch: false,
  };
  const missing = { ...none, valueMissing: true };

  test("diz o que falta, com o nome do campo", () => {
    expect(boundsRefusal(date, missing)).toEqual({ name: "date", text: "Data: informe uma data." });
    expect(boundsRefusal(count, missing)?.text).toBe("Parcelas: informe um número.");
    expect(boundsRefusal(amount, missing)?.text).toBe("Valor: informe um valor.");
    expect(boundsRefusal(note, missing)?.text).toBe("Observação: informe um texto.");
    expect(boundsRefusal(month, missing)?.text).toBe("Competência: informe um mês.");
    expect(boundsRefusal(choice, missing)?.text).toBe("Conta: escolha uma opção.");
  });

  test("diz o que cabe, com a data em português; sem violação, não há recusa", () => {
    const over = { ...none, rangeOverflow: true };
    const under = { ...none, rangeUnderflow: true };
    expect(boundsRefusal(date, over, "2000-01-01", "2026-12-12")?.text).toBe("Data: informe uma data até 12/12/2026.");
    expect(boundsRefusal(date, under, "2000-01-01")?.text).toBe("Data: informe uma data a partir de 01/01/2000.");
    expect(boundsRefusal(month, over, "", "2027-01")?.text).toBe("Competência: informe um mês até 01/2027.");
    expect(boundsRefusal(count, over, "1", "3")?.text).toBe("Parcelas: informe um número até 3.");
    expect(boundsRefusal(count, under, "1", "3")?.text).toBe("Parcelas: informe um número a partir de 1.");
    expect(boundsRefusal(count, { ...none, stepMismatch: true })?.text).toBe("Parcelas: informe um número inteiro.");
    expect(boundsRefusal(date, none, "2000-01-01", "2026-12-12")).toBeNull();
  });

  test("o valor em reais com casas a mais recebe uma recusa própria; vazio só passa se for opcional", () => {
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

test("o mês vai no formato do contrato", async () => {
  const submit = vi.fn(async () => undefined);
  form([month], submit);
  expect(field("Competência").type).toBe("month");
  fill("Competência", "2027-01");
  await send();
  expect(submit.mock.lastCall).toEqual([expect.any(String), { competence: "2027-01" }]);
});

test("num navegador sem campo de mês, o texto fora do formato diz como escrever", async () => {
  const submit = vi.fn(async () => undefined);
  form([month], submit);
  // O navegador sem campo de mês o trata como texto, e pedir `month` de novo, como o React faz a cada mudança, não adianta.
  field("Competência").type = "text";
  Object.defineProperty(field("Competência"), "type", { get: () => "text", set: () => undefined });
  fill("Competência", "1/2027");
  await send();
  const refusal = screen.getByText("Competência: informe o mês como 2027-01.");
  expect(field("Competência").getAttribute("aria-describedby")).toBe(refusal.id);
  expect(document.activeElement).toBe(field("Competência"));
  // O mês que não existe também para aqui: a recusa do servidor não diria o campo.
  for (const none of ["2027-13", "2027-00"]) {
    fill("Competência", none);
    expect(screen.queryByText("Competência: informe o mês como 2027-01.")).toBeNull();
    await send();
    expect(screen.getByText("Competência: informe o mês como 2027-01.")).toBeTruthy();
  }
  expect(submit).not.toHaveBeenCalled();
  for (const real of ["2027-10", "2027-01"]) {
    fill("Competência", real);
    await send();
  }
  expect(submit.mock.lastCall).toEqual([expect.any(String), { competence: "2027-01" }]);
});

test("o texto longo demais é recusado pela tela, sem ser cortado nem enviado", async () => {
  const submit = vi.fn(async () => undefined);
  form([note], submit);
  fill("Observação", "123456");
  await send();
  expect(screen.getByText("Observação: até 5 caracteres; o texto tem 6.")).toBeTruthy();
  expect(field("Observação").value).toBe("123456");
  expect(submit).not.toHaveBeenCalled();
  fill("Observação", "");
  await send();
  expect(checkNotNull(submit.mock.lastCall as unknown[] | undefined, "envio")[1]).toEqual({ note: "" });
});

test("a recusa que cita um campo aparece junto dele, marcado e com o foco, até ele mudar; o que foi digitado fica", async () => {
  const submit = vi
    .fn()
    .mockRejectedValueOnce(new ApiError(400, said("Escolha ao menos um papel.")))
    .mockRejectedValueOnce(new ApiError(400, said("Informe uma observação de até 500 caracteres.")));
  form([days, { ...note, cited: /observação/ }], submit);
  fill("Observação", "abc");
  await send();
  const refusal = screen.getByText("Escolha ao menos um papel.");
  const monday = screen.getByRole<HTMLInputElement>("checkbox", { name: "Segunda" });
  expect(document.activeElement).toBe(monday);
  expect(monday.getAttribute("aria-invalid")).toBe("true");
  expect(monday.getAttribute("aria-describedby")).toBe(refusal.id);
  fireEvent.click(monday);
  expect(screen.queryByText("Escolha ao menos um papel.")).toBeNull();
  await send();
  expect(document.activeElement).toBe(field("Observação"));
  expect(field("Observação").getAttribute("aria-describedby")).toBe(
    screen.getByText("Informe uma observação de até 500 caracteres.").id,
  );
  expect([field("Observação").value, monday.checked]).toEqual(["abc", true]);
});

test("a escolha múltipla vai como lista, e o campo opcional diz que é", async () => {
  const submit = vi.fn().mockResolvedValue({});
  form([{ ...days, defaultValue: "mon,tue" }, note, count], submit, { title: "Agenda" });
  expect(screen.getByRole("group", { name: "Agenda" })).toBeTruthy();
  expect(screen.getByLabelText("Observação (opcional)")).toBeTruthy();
  expect(screen.queryByLabelText("Parcelas (opcional)")).toBeNull();
  fill("Parcelas", "1");
  fireEvent.click(screen.getByRole("checkbox", { name: "Segunda" }));
  await send();
  expect(submit.mock.lastCall?.[1]).toEqual({ days: ["tue"], note: "", installments: 1 });
  fill("Parcelas", "1");
  for (const name of ["Segunda", "Terça"]) fireEvent.click(screen.getByRole("checkbox", { name }));
  await send();
  expect(submit.mock.lastCall?.[1]).toMatchObject({ days: [] });
});

test("a chave é uma só até o servidor confirmar, também depois de uma recusa, e o formulário seguinte leva outra", async () => {
  const submit = vi
    .fn()
    .mockResolvedValue({})
    .mockRejectedValueOnce(new ApiError(400, said("Dados inválidos.")));
  form([count], submit);
  for (const value of ["1", "2", "3"]) {
    fill("Parcelas", value);
    await send();
  }
  const [refused, accepted, next] = submit.mock.calls.map(([id]) => id);
  expect(accepted).toBe(refused);
  expect(next).not.toBe(accepted);
});

/** O envio pendente volta com a tela depois de uma recarga, e a resposta dele pode ser uma recusa. */
test("o envio que voltou com a tela e foi recusado mantém o que foi digitado; o confirmado limpa", async () => {
  const submit = vi.fn().mockRejectedValue(Error("rede"));
  const reopen = async () => {
    const view = form([note, choice, days], submit);
    fill("Observação", "abc");
    fireEvent.change(field("Conta"), { target: { value: "a" } });
    fireEvent.click(screen.getByRole("checkbox", { name: "Terça" }));
    await send();
    view.unmount();
    return form([note, choice, days], submit);
  };
  const typed = () => [
    field("Observação").value,
    field("Conta").value,
    screen.getByRole<HTMLInputElement>("checkbox", { name: "Terça" }).checked,
  ];
  const view = await reopen();
  submit.mockRejectedValueOnce(new ApiError(400, said("Informe uma observação de até 500 caracteres.")));
  await send("Reenviar");
  expect(typed()).toEqual(["abc", "a", true]);
  expect(new Set(submit.mock.calls.map(([id]) => id)).size).toBe(1);
  view.unmount();
  await reopen();
  submit.mockResolvedValueOnce({});
  await send("Reenviar");
  expect(typed()).toEqual(["", "", false]);
});

test("a revisão lida vai com o envio pendente: a leitura mais nova não a troca debaixo do que foi digitado", async () => {
  const submit = vi.fn().mockRejectedValueOnce(Error("rede")).mockResolvedValueOnce({});
  const view = form([note, revision], submit);
  expect(screen.queryByText("Revisão")).toBeNull();
  await send();
  view.unmount();
  form([note, { ...revision, defaultValue: "4" }], submit);
  await send("Reenviar");
  expect(submit.mock.calls.map(([, values]) => values)).toEqual([
    { note: "", revision: 3 },
    { note: "", revision: 3 },
  ]);
});

test("o comando com pergunta só vai depois da confirmação, e o reenvio não pergunta de novo", async () => {
  const submit = vi.fn().mockRejectedValueOnce(Error("rede")).mockResolvedValueOnce({});
  form([revision], submit, { label: "Encerrar", ask: { title: "Encerrar a conta?", text: "Ela sai das listas." } });
  await send("Encerrar");
  expect(screen.getByRole("dialog", { name: "Encerrar a conta?" }).textContent).toContain("Ela sai das listas.");
  await send("Cancelar");
  expect(screen.queryByRole("dialog")).toBeNull();
  expect(submit).not.toHaveBeenCalled();
  await send("Encerrar");
  await act(async () => {
    fireEvent.click(within(screen.getByRole("dialog")).getByRole("button", { name: "Encerrar" }));
  });
  expect(submit).toHaveBeenCalledTimes(1);
  await send("Reenviar");
  expect(screen.queryByRole("dialog")).toBeNull();
  expect(submit).toHaveBeenCalledTimes(2);
});

test("o formulário que cancela um registro dá outro nome a quem desiste, nele e na pergunta", async () => {
  const [submit, cancel] = [vi.fn(), vi.fn()];
  const ask = { title: "Cancelar o título?", text: "Ele deixa de contar nos totais." };
  form([note], submit, { label: "Cancelar título", ask, cancel, dismiss: "Voltar" });
  expect(screen.queryByRole("button", { name: "Cancelar" })).toBeNull();
  await send("Cancelar título");
  const dialog = within(screen.getByRole("dialog"));
  expect(dialog.queryByRole("button", { name: "Cancelar" })).toBeNull();
  await act(async () => void fireEvent.click(dialog.getByRole("button", { name: "Voltar" })));
  expect(screen.queryByRole("dialog")).toBeNull();
  await send("Voltar");
  expect([submit.mock.calls.length, cancel.mock.calls.length]).toEqual([0, 1]);
});

describe("o cadastro que outra pessoa mudou", () => {
  const stale = () =>
    vi.fn().mockRejectedValue(new ApiError(409, said("Este cadastro mudou; recarregue antes de salvar.")));

  test("oferece recarregar, e só troca o que foi digitado depois de perguntar", async () => {
    const reload = vi.fn();
    form([note], stale(), { reload });
    fill("Observação", "abc");
    await send();
    expect(screen.getByText(/Este cadastro mudou; recarregue antes de salvar\./)).toBeTruthy();
    await send("Recarregar cadastro");
    expect(screen.getByRole("dialog", { name: "Recarregar o cadastro?" })).toBeTruthy();
    await send("Continuar editando");
    expect([field("Observação").value, reload.mock.calls.length]).toEqual(["abc", 0]);
    await send("Recarregar cadastro");
    await send("Recarregar e descartar");
    expect(reload).toHaveBeenCalledTimes(1);
  });

  test("o comando sem campos recarrega na hora; outra recusa, ou quem não sabe recarregar, não oferece", async () => {
    const reload = vi.fn();
    const view = form([revision], stale(), { reload });
    await send();
    await send("Recarregar cadastro");
    expect(reload).toHaveBeenCalledTimes(1);
    view.unmount();
    const cited = form(
      [{ ...note, cited: /observação/ }],
      vi.fn().mockRejectedValue(new ApiError(400, said("Informe uma observação de até 500 caracteres."))),
      {
        reload,
      },
    );
    await send();
    expect(screen.queryByRole("button", { name: "Recarregar cadastro" })).toBeNull();
    cited.unmount();
    form([note], stale());
    await send();
    expect(screen.queryByRole("button", { name: "Recarregar cadastro" })).toBeNull();
  });
});

describe("a busca de um campo", () => {
  const accounts = [
    { value: "a", label: "Caixa" },
    { value: "b", label: "Banco" },
  ];
  /** A tela que busca as opções: no lugar do servidor, só o nome que contém o texto. */
  function Searching({ submit }: Readonly<{ submit: Form["submit"] }>) {
    const [value, change] = useState("");
    const options = accounts.filter(({ label }) => label.includes(value));
    const hint = options.length > 1 ? "Há mais contas: busque pelo nome." : undefined;
    const search = { label: "Buscar pelo nome", value, change, hint };
    const fields = [{ ...choice, options, search }, note];
    return <EntryForm command="test.entry" label="Registrar" fields={fields} submit={submit} confirmed={vi.fn()} />;
  }
  const open = (submit: Form["submit"] = vi.fn()) => renderWithCompany(<Searching submit={submit} />, { api: vi.fn() });
  const chosen = () => screen.getByLabelText<HTMLSelectElement>("Conta").selectedOptions[0].textContent;
  const listed = () => screen.getAllByRole("option").map((option) => option.textContent);

  test("a opção escolhida continua na lista, com o nome, quando a busca muda as opções", async () => {
    open();
    expect(listed()).toEqual(["Selecione", "Caixa", "Banco"]);
    fill("Conta", "a");
    fill("Buscar pelo nome", "Ban");
    expect([chosen(), listed()]).toEqual(["Caixa", ["Selecione", "Caixa", "Banco"]]);
    fill("Conta", "b");
    expect([chosen(), listed()]).toEqual(["Banco", ["Selecione", "Banco"]]);
    fill("Buscar pelo nome", "nada");
    expect([chosen(), listed()]).toEqual(["Banco", ["Selecione", "Banco"]]);
  });

  test("Enter na busca não envia o formulário", () => {
    open();
    // O jsdom não envia pelo Enter: o que se confere é que a tecla não chega ao navegador, e que as outras chegam.
    expect(["Enter", "a"].map((key) => fireEvent.keyDown(field("Buscar pelo nome"), { key }))).toEqual([false, true]);
  });

  test("a busca não vai no envio", async () => {
    const submit = vi.fn().mockResolvedValue({});
    open(submit);
    const hint = screen.getByText("Há mais contas: busque pelo nome.");
    expect(field("Buscar pelo nome").getAttribute("aria-describedby")).toBe(hint.closest("p")?.id);
    await send();
    expect(screen.getByText("Conta: escolha uma opção.")).toBeTruthy();
    fill("Buscar pelo nome", "Ban");
    // Buscar não muda o que se envia: a recusa do campo continua valendo.
    expect(screen.getByText("Conta: escolha uma opção.")).toBeTruthy();
    expect(screen.queryByText("Há mais contas: busque pelo nome.")).toBeNull();
    fill("Conta", "b");
    await send();
    expect(submit.mock.calls).toEqual([[expect.any(String), { account: "b", note: "" }]]);
    expect(chosen()).toBe("Selecione");
  });
});

describe("a prévia", () => {
  const preview: Form["preview"] = (raw) => <p data-testid="preview">{JSON.stringify(raw)}</p>;
  const shown = () => JSON.parse(checkNotNull(screen.getByTestId("preview").textContent, "prévia")) as unknown;
  const fields = [{ ...amount, defaultValue: "12.5" }, count, days, revision];

  test("a prévia acompanha o que se digita", async () => {
    form(fields, vi.fn().mockResolvedValue({}), { preview });
    const start = { amount: "12,5", installments: "", days: "", revision: "3" };
    expect(shown()).toEqual(start);
    fill("Parcelas", "2");
    fireEvent.click(screen.getByRole("checkbox", { name: "Terça" }));
    expect(shown()).toEqual({ ...start, installments: "2", days: "tue" });
    fill("Valor", "1.000,");
    expect(shown()).toEqual({ ...start, amount: "1.000,", installments: "2", days: "tue" });
    fill("Valor", "1.000,00");
    await send();
    // Confirmado, o formulário volta ao começo, e a prévia com ele.
    expect(field("Valor").value).toBe("12,5");
    expect(shown()).toEqual(start);
  });

  test("com o envio pendente, a prévia é a do que foi enviado", async () => {
    const submit = vi
      .fn()
      .mockRejectedValueOnce(Error("rede"))
      .mockRejectedValueOnce(new ApiError(400, said("Dados inválidos.")));
    const sent = { amount: "7,00", installments: "3", days: "", revision: "3" };
    const view = form(fields, submit, { preview });
    fill("Valor", "7,00");
    fill("Parcelas", "3");
    await send();
    expect(shown()).toEqual(sent);
    view.unmount();
    // A leitura mais nova muda o começo dos campos, e não o que já foi enviado.
    form([{ ...amount, defaultValue: "99" }, count, days, { ...revision, defaultValue: "4" }], submit, { preview });
    expect(shown()).toEqual(sent);
    // Recusado, o que foi enviado continua nos campos, e a prévia é a deles.
    await send("Reenviar");
    expect([field("Valor").value, shown()]).toEqual(["7,00", sent]);
  });
});

describe("a resposta que chega depois de sair do formulário", () => {
  /** Envia e sai antes da resposta, que o teste dá depois. */
  async function leave(outcome: () => Promise<unknown>) {
    let answer: () => void = () => undefined;
    const confirmed = vi.fn();
    const submit = vi.fn(() => new Promise((done) => (answer = () => done(outcome()))));
    const { notify, unmount } = form([note], submit, { title: "Novo parceiro", confirmed });
    await send();
    unmount();
    await act(async () => answer());
    expect(confirmed).not.toHaveBeenCalled();
    return notify;
  }

  test("a recusa que chega depois de sair do formulário avisa com o nome dele e o motivo", async () => {
    const notify = await leave(() =>
      Promise.reject(new ApiError(409, said("Já existe um parceiro com este documento."))),
    );
    expect(notify.mock.calls).toEqual([
      ["Novo parceiro: operação recusada. Já existe um parceiro com este documento."],
    ]);
  });

  test("a confirmação que chega depois de sair não avisa", async () => {
    expect(await leave(() => Promise.resolve({}))).not.toHaveBeenCalled();
  });
});

/** Quem reprova é o `npm run typecheck`: rodando, o `expectTypeOf` não confere nada. */
test("o tipo do que se envia acompanha cada campo, e o da lista que não diz os campos aceita qualquer um deles", () => {
  type Literal = readonly [
    { name: "count"; label: string; kind: "integer" },
    { name: "extra"; label: string; kind: "integer"; optional: true },
    { name: "days"; label: string; several: true; options: { value: "mon" | "tue"; label: string }[] },
    { name: "note"; label: string },
  ];
  expectTypeOf<EntryValues<EntryField[]>[string]>().toEqualTypeOf<string | number | string[]>();
  expectTypeOf<EntryValues<Literal>>().toEqualTypeOf<{
    count: number;
    extra: number | "";
    days: ("mon" | "tue")[];
    note: string;
  }>();
});
