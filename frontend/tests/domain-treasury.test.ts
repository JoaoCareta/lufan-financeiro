import { expect, test } from "vitest";
import {
  accountOptions,
  bankText,
  canReverse,
  continuesStatement,
  kindOptions,
  lineText,
  openingValues,
  reversalEffect,
  shownAccounts,
  signedAmount,
  type FinancialAccount,
  type Statement,
  type StatementLine,
} from "../packages/treasury/src/domain/treasury";
import { financialAccountPath, statementPath, transferReversalPath } from "../packages/treasury/src/queries";

const bank: FinancialAccount = {
  id: "c1",
  name: "Banco Modelo",
  kind: "bank",
  bank: "Banco do Exemplo",
  branch: "0001",
  accountNumber: "12345-6",
  openedOn: "2026-10-01",
  opening: "5000.00",
  balance: "4500.00",
  active: true,
  revision: 1,
};
const line: StatementLine = {
  id: "m1",
  date: "2026-11-10",
  flow: "outflow",
  amount: "500.00",
  description: "Reforço do caixa",
  balance: "4500.00",
  transferId: "t1",
  reversesId: null,
  reversedById: null,
};

test("cada tipo de conta tem nome, e a conta em banco diz a agência e o número que tem", () => {
  expect(kindOptions).toEqual([
    { value: "bank", label: "Conta em banco" },
    { value: "cash", label: "Dinheiro em caixa" },
  ]);
  expect(bankText(bank)).toBe("Banco do Exemplo · agência 0001 · conta 12345-6");
  expect(bankText({ ...bank, branch: null })).toBe("Banco do Exemplo · conta 12345-6");
  expect(bankText({ ...bank, branch: null, accountNumber: null })).toBe("Banco do Exemplo");
  expect(bankText({ ...bank, kind: "cash", bank: null, branch: null, accountNumber: null })).toBe("Dinheiro em caixa");
});

test("a inativa só aparece com os inativos ou com saldo, mesmo negativo; só a ativa recebe lançamento", () => {
  const zeroed = { ...bank, id: "c2", active: false, balance: "0.00" };
  const owed = { ...bank, id: "c3", name: "Antiga", active: false, balance: "-0.01" };
  const secret = { ...bank, id: "c4", active: false, balance: null };
  const all = [bank, zeroed, owed, secret];
  expect(shownAccounts(all, false)).toEqual([bank, owed]);
  expect(shownAccounts(all, true)).toEqual(all);
  expect(accountOptions(all)).toEqual([{ value: "c1", label: "Banco Modelo" }]);
});

test("o saldo inicial vira o valor sem sinal e a situação dele", () => {
  expect(openingValues("5000.00")).toEqual({ opening: "5000.00", overdrawn: "false" });
  expect(openingValues("0.00")).toEqual({ opening: "0.00", overdrawn: "false" });
  expect(openingValues("-24.62")).toEqual({ opening: "24.62", overdrawn: "true" });
});

test("a saída leva o sinal, e a entrada, não", () => {
  const plain = (text: string) => text.replace(/\s/g, " ");
  expect(plain(signedAmount(line))).toBe("-R$ 500,00");
  expect(plain(signedAmount({ ...line, flow: "inflow" }))).toBe("R$ 500,00");
});

test("só a transferência que não é estorno nem foi estornada se estorna, e a linha diz o que ela é", () => {
  const settled = { ...line, transferId: null };
  const reversed = { ...line, reversedById: "m3" };
  const reversal = { ...line, reversesId: "m0" };
  expect([line, settled, reversed, reversal].map(canReverse)).toEqual([true, false, false, false]);
  expect([line, settled, reversed, reversal].map(lineText)).toEqual([
    "Reforço do caixa · Transferência",
    "Reforço do caixa",
    "Reforço do caixa · Estornada",
    "Reforço do caixa · Estorno",
  ]);
  // O estorno de uma liquidação não é transferência, e continua sendo estorno.
  expect(lineText({ ...reversal, transferId: null })).toBe("Reforço do caixa · Estorno");
});

test("o efeito do estorno diz para que lado o valor volta", () => {
  const plain = (...args: Parameters<typeof reversalEffect>) => reversalEffect(...args).replace(/\s/g, " ");
  const kept = "A transferência continua no extrato, com o estorno na data informada. O estorno não se desfaz.";
  expect(plain(line, "Caixa")).toBe(`R$ 500,00 voltam para Caixa e saem da outra conta. ${kept}`);
  expect(plain({ ...line, flow: "inflow" }, "Caixa")).toBe(
    `R$ 500,00 saem de Caixa e voltam para a outra conta. ${kept}`,
  );
  // O movimento pode estar numa página do extrato que ainda não foi lida.
  expect(plain(undefined, undefined)).toBe(`O valor volta para a conta de onde saiu. ${kept}`);
});

test("os caminhos levam só o período que há", () => {
  expect(financialAccountPath("c/1")).toBe("treasury/accounts/c%2F1");
  expect(transferReversalPath("t1")).toBe("treasury/transfers/t1/reversal");
  expect(statementPath("c1", {})).toBe("treasury/accounts/c1/statement");
  expect(statementPath("c1", { from: "2026-11-01" })).toBe("treasury/accounts/c1/statement?from=2026-11-01");
  expect(statementPath("c1", { from: "2026-11-01", until: "2026-11-30" })).toBe(
    "treasury/accounts/c1/statement?from=2026-11-01&until=2026-11-30",
  );
});

test("a página continua o extrato quando o saldo anterior dela é o da linha logo antes", () => {
  const page = (previous: string, items: StatementLine[]) => ({ previous, items }) as Statement;
  const [first, second, third] = ["1.00", "2.00", "3.00"].map((balance, id) => ({ ...line, id: "m" + id, balance }));
  expect(continuesStatement([first, second], page("9.00", [first, second]))).toBe(true);
  expect(continuesStatement([first, second, third], page("2.00", [third]))).toBe(true);
  expect(continuesStatement([first, second, third], page("1.00", [second, third]))).toBe(true);
  expect(continuesStatement([first, second, third], page("1.00", [third]))).toBe(false);
  expect(continuesStatement([first, second, third], page("2.50", [third]))).toBe(false);
});
