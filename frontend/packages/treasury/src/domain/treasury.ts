import type { components } from "@finance/shared/api/schema";
import { formatDate } from "@finance/shared/format/dates";
import { minorUnits, money } from "@finance/shared/format/money";

export type AccountKind = components["schemas"]["FinancialAccountKind"];
export type FinancialAccount = components["schemas"]["FinancialAccount"];
/** As contas da empresa e o saldo de todas, que é nulo para quem não vê os saldos. */
export type FinancialAccounts = components["schemas"]["FinancialAccounts"];
/** Uma página do extrato. */
export type Statement = components["schemas"]["Statement"];
export type StatementLine = components["schemas"]["StatementLine"];
export type Transfer = components["schemas"]["Transfer"];

/** O tipo novo do contrato não compila até ter nome aqui. */
const kindNames: Record<AccountKind, string> = { bank: "Conta em banco", cash: "Dinheiro em caixa" };

export const kindOptions = (Object.keys(kindNames) as AccountKind[]).map((value) => ({
  value,
  label: kindNames[value],
}));

/** Onde o dinheiro está: o banco, com a agência e o número que houver, ou o caixa. */
export const bankText = ({ kind, bank, branch, accountNumber }: FinancialAccount) =>
  [bank ?? kindNames[kind], branch && "agência " + branch, accountNumber && "conta " + accountNumber]
    .filter(Boolean)
    .join(" · ");

/** As contas da lista. A inativa que voltou a ter saldo, por um estorno, aparece sempre: o total a soma. */
export const shownAccounts = (accounts: FinancialAccount[], inactive: boolean) =>
  accounts.filter(({ active, balance }) => inactive || active || minorUnits(balance ?? "0") !== 0n);

/** As contas que recebem lançamento: só as ativas. */
export const accountOptions = (accounts: FinancialAccount[]) =>
  accounts.filter(({ active }) => active).map(({ id, name }) => ({ value: id, label: name }));

export const OVERDRAWN = "true";
/** O saldo inicial se digita sem sinal, e estas opções dizem de que lado do zero ele está. */
export const openingSides = [
  { value: "false", label: "Positivo ou zero" },
  { value: OVERDRAWN, label: "Negativo (cheque especial)" },
];

/** O saldo inicial gravado, nos dois campos do formulário. */
export const openingValues = (opening: string) => ({
  opening: opening.replace("-", ""),
  overdrawn: String(opening.startsWith("-")),
});

/** O valor do movimento, com o sinal na saída. */
export const signedAmount = ({ flow, amount }: StatementLine) => money(flow === "outflow" ? "-" + amount : amount);

/**
 * A página recebida continua as [lines] da tela, que já a incluem: o saldo anterior dela é o da linha logo antes. Quando não é,
 * alguém gravou um movimento entre uma leitura e outra.
 */
export function continuesStatement(lines: StatementLine[], { items, previous }: Statement) {
  const before = lines.slice(0, lines.length - items.length).at(-1);
  return before === undefined || before.balance === previous;
}

/** Só a transferência se estorna aqui, uma vez, e o estorno não se estorna. */
export const canReverse = (line: StatementLine): line is StatementLine & { transferId: string } =>
  line.transferId !== null && line.reversesId === null && line.reversedById === null;

function lineKind({ transferId, reversesId, reversedById }: StatementLine) {
  if (reversesId !== null) return " · Estorno";
  if (reversedById !== null) return " · Estornada";
  return transferId === null ? "" : " · Transferência";
}

export const lineText = (line: StatementLine) => line.description + lineKind(line);

/** A transferência que se vai estornar. */
export const transferText = ({ amount, date, description }: StatementLine) =>
  `Transferência de ${money(amount)} em ${formatDate(date)}: ${description}`;

/** O que o estorno faz, visto da conta [account]. Sem a linha, que pode estar numa página não lida, diz só o sentido. */
export function reversalEffect(line: StatementLine | undefined, account = "") {
  const kept = " A transferência continua no extrato, com o estorno na data informada. O estorno não se desfaz.";
  if (!line) return "O valor volta para a conta de onde saiu." + kept;
  const [there, back] = line.flow === "outflow" ? ["voltam para", "saem da"] : ["saem de", "voltam para a"];
  return `${money(line.amount)} ${there} ${account} e ${back} outra conta.` + kept;
}
