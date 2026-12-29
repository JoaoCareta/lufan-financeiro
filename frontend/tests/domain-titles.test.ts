import { describe, expect, test } from "vitest";
import {
  methodOptions,
  methodText,
  reversalEffect,
  settlementSituation,
  settlementText,
  type Settlement,
} from "../packages/titles/src/domain/settlement";
import {
  accountOption,
  accountText,
  balanceText,
  cancellationEffect,
  filterQuery,
  installmentText,
  isFiltered,
  isPartlySettled,
  issuedText,
  kinds,
  missingReads,
  OPEN_TITLES,
  partyOption,
  statusOptions,
  statusText,
  withChosen,
  type Title,
} from "../packages/titles/src/domain/title";

const title = {
  installment: 1,
  installments: 3,
  party: { id: "p1", name: "Cliente Modelo", active: true },
  account: { id: "a1", code: "1.1", name: "Venda de produtos", usable: true },
  amount: "33.33",
  balance: "33.33",
  status: "open",
  overdue: false,
} as Title;
const single = { ...title, installments: 1 };
const plain = (text: string) => text.replace(/\s/g, " ");

describe("título", () => {
  test("a situação é dita por palavra, e o vencido vem antes de em aberto", () => {
    expect(statusText(title)).toBe("Em aberto");
    expect(statusText({ status: "open", overdue: true })).toBe("Vencido");
    expect(statusText({ status: "settled", overdue: false })).toBe("Liquidado");
    expect(statusText({ status: "cancelled", overdue: false })).toBe("Cancelado");
  });

  test("o cancelado não tem saldo a pagar nem a receber, embora o servidor ainda diga o de antes", () => {
    expect(plain(balanceText(title))).toBe("R$ 33,33");
    expect(balanceText({ status: "cancelled", balance: "33.33" })).toBe("Nenhum");
  });

  test("a parcela diz qual é, e a de um lançamento só é única", () => {
    expect(installmentText(title)).toBe("1 de 3");
    expect(installmentText({ installment: 2, installments: 2 })).toBe("2 de 2");
    expect(installmentText(single)).toBe("Única");
  });

  test("há liquidação de pé quando o saldo não é o valor inteiro", () => {
    expect(isPartlySettled(title)).toBe(false);
    expect(isPartlySettled({ ...title, balance: "13.33" })).toBe(true);
    expect(isPartlySettled({ ...title, balance: "0.00" })).toBe(true);
  });

  test("o parceiro e a conta que o título cita dizem quando estão inativos", () => {
    expect(partyOption(title.party)).toEqual({ value: "p1", label: "Cliente Modelo" });
    expect(partyOption({ id: "p1", name: "Cliente Modelo", active: false }).label).toBe("Cliente Modelo (inativo)");
    expect(partyOption(null)).toEqual({ value: "", label: "" });
    expect(accountOption(title.account)).toEqual({ value: "a1", label: "1.1 · Venda de produtos" });
    expect(accountOption({ ...title.account, usable: false }).label).toBe("1.1 · Venda de produtos (inativa)");
    expect(accountText({ ...title.account, code: null })).toBe("Venda de produtos");
  });

  test("a opção escolhida continua entre as outras, sem se repetir", () => {
    const [one, two] = [1, 2].map((n) => ({ value: "p" + n, label: "Parceiro " + n }));
    expect(withChosen([two], one)).toEqual([one, two]);
    expect(withChosen([one, two], { ...one, label: "Nome antigo" })).toEqual([one, two]);
    expect(withChosen(null, one)).toEqual([one]);
    expect(withChosen([two], { value: "", label: "" })).toEqual([two]);
    expect(withChosen(null)).toEqual([]);
  });

  test("a falta de permissão diz só o que falta", () => {
    expect(missingReads("lançar", ["Parceiros", "o Plano de contas"])).toBe(
      "Para lançar, você precisa consultar também Parceiros e o Plano de contas. Fale com o administrador.",
    );
    expect(missingReads("liquidar", ["a Tesouraria"])).toBe(
      "Para liquidar, você precisa consultar também a Tesouraria. Fale com o administrador.",
    );
    expect(missingReads("lançar", [])).toBeNull();
  });

  test("o lançamento e o cancelamento falam das outras parcelas só quando elas existem", () => {
    expect(issuedText(title)).toBe("3 parcelas lançadas.");
    expect(issuedText(single)).toBe("Título lançado.");
    expect(cancellationEffect(title)).toBe(
      "O título deixa de contar nos totais e não aceita mais edição nem liquidação. Ele continua no cadastro, com o motivo. " +
        "As outras parcelas não mudam. O cancelamento não se desfaz.",
    );
    expect(cancellationEffect(single)).not.toContain("parcelas");
    expect(cancellationEffect(single)).toContain("com o motivo. O cancelamento não se desfaz.");
  });

  test("cada natureza tem a página, as permissões e quem pode estar nela", () => {
    expect(kinds.payable).toMatchObject({
      page: "payables",
      write: "payables.write",
      settle: "payables.settle",
      roles: ["supplier", "employee"],
      nature: "expense",
      partyRequired: false,
    });
    expect(kinds.receivable).toMatchObject({
      page: "receivables",
      write: "receivables.write",
      settle: "receivables.settle",
      roles: ["customer"],
      nature: "revenue",
      partyRequired: true,
    });
    const texts = [kinds.payable, kinds.receivable].map(({ party, issue, newTitle, cash }) => [
      party,
      issue,
      newTitle,
      cash,
    ]);
    expect(texts).toEqual([
      ["Parceiro", "Lançar conta a pagar", "Nova conta a pagar", "Sai do caixa:"],
      ["Cliente", "Lançar conta a receber", "Nova conta a receber", "Entra no caixa:"],
    ]);
    const rest = [kinds.payable, kinds.receivable].map(({ searchParty, edit, noAccounts, nothingOpen }) => [
      searchParty,
      edit,
      noAccounts,
      nothingOpen,
    ]);
    expect(rest).toEqual([
      [
        "Buscar parceiro",
        "Editar conta a pagar",
        "Não há conta de despesa ativa no Plano de contas.",
        "Nenhuma conta a pagar em aberto.",
      ],
      [
        "Buscar cliente",
        "Editar conta a receber",
        "Não há conta de receita ativa no Plano de contas.",
        "Nenhuma conta a receber em aberto.",
      ],
    ]);
  });
});

describe("filtro", () => {
  test("começa em aberto, e só leva o que foi preenchido", () => {
    expect(filterQuery(OPEN_TITLES)).toBe("status=open");
    expect(filterQuery({ ...OPEN_TITLES, status: "" })).toBe("");
    const full = {
      search: " nf 1 ",
      status: "settled",
      from: "2026-11-01",
      until: "2026-11-30",
      party: { value: "p1", label: "Cliente Modelo" },
      partySearch: "cli",
      account: { value: "a1", label: "1.1 · Venda de produtos" },
    };
    expect(filterQuery(full)).toBe("search=nf+1&status=settled&from=2026-11-01&until=2026-11-30&party=p1&account=a1");
  });

  test("os vencidos são os em aberto com o vencimento passado", () => {
    expect(statusOptions.map(({ label }) => label)).toEqual(["Em aberto", "Vencidos", "Liquidados", "Cancelados"]);
    const [open, overdue, ...others] = statusOptions.map(({ value }) => filterQuery({ ...OPEN_TITLES, status: value }));
    expect([open, overdue]).toEqual(["status=open", "status=open&overdue=true"]);
    expect(others).toEqual(["status=settled", "status=cancelled"]);
  });

  test("há filtro quando a lista não é a dos títulos em aberto", () => {
    expect(isFiltered(OPEN_TITLES)).toBe(false);
    // Só muda as opções de parceiro.
    expect(isFiltered({ ...OPEN_TITLES, search: "  ", partySearch: "cli" })).toBe(false);
    expect(isFiltered({ ...OPEN_TITLES, status: "" })).toBe(true);
    expect(isFiltered({ ...OPEN_TITLES, search: "nf" })).toBe(true);
  });
});

describe("liquidação", () => {
  const settlement: Settlement = {
    id: "s1",
    date: "2026-11-20",
    principal: "20.00",
    interest: "1.00",
    fine: "0.00",
    discount: "0.00",
    cash: "21.00",
    account: { id: "c1", name: "Banco Modelo", active: true },
    method: "pix",
    reversal: null,
  };

  test("todo meio de pagamento tem nome", () => {
    expect(methodOptions).toEqual([
      { value: "cash", label: "Dinheiro" },
      { value: "pix", label: "Pix" },
      { value: "card", label: "Cartão" },
      { value: "boleto", label: "Boleto" },
      { value: "transfer", label: "Transferência bancária" },
    ]);
    expect(methodText("card")).toBe("Cartão");
  });

  test("diz o que foi liquidado, e a estornada diz quando e por quê", () => {
    expect(plain(settlementText(settlement))).toBe(
      "Liquidação de R$ 21,00 em 20/11/2026, por Pix, na conta Banco Modelo",
    );
    expect(settlementSituation(settlement)).toBe("Liquidada");
    const reversal = { date: "2026-11-21", reason: "Conta errada" };
    expect(settlementSituation({ ...settlement, reversal })).toBe("Estornada em 21/11/2026: Conta errada");
  });

  test("o estorno do que se pagou volta para a conta, e o do que se recebeu sai dela", () => {
    const rest =
      ", e o saldo do título aumenta R$ 20,00. A liquidação continua no histórico, marcada como estornada. " +
      "O estorno não se desfaz.";
    expect(plain(reversalEffect("payable", settlement))).toBe("R$ 21,00 voltam para Banco Modelo" + rest);
    expect(plain(reversalEffect("receivable", settlement))).toBe("R$ 21,00 saem de Banco Modelo" + rest);
  });
});
