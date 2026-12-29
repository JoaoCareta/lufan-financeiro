import type { components } from "@finance/shared/api/schema";
import { formatDate } from "@finance/shared/format/dates";
import { money } from "@finance/shared/format/money";
import { kinds, type Option, type TitleKind } from "./title";

export type Settlement = components["schemas"]["Settlement"];
export type PaymentMethod = components["schemas"]["PaymentMethod"];

/** O meio novo do contrato não compila até ter nome aqui. */
const methodNames: Record<PaymentMethod, string> = {
  cash: "Dinheiro",
  pix: "Pix",
  card: "Cartão",
  boleto: "Boleto",
  transfer: "Transferência bancária",
};

export const methodOptions: Option[] = Object.entries(methodNames).map(([value, label]) => ({ value, label }));

export const methodText = (method: PaymentMethod) => methodNames[method];

/** A liquidação que se vai estornar. */
export const settlementText = ({ cash, date, method, account }: Settlement) =>
  `Liquidação de ${money(cash)} em ${formatDate(date)}, por ${methodNames[method]}, na conta ${account.name}`;

/** O que o estorno faz com o caixa e com o título. */
export const reversalEffect = (kind: TitleKind, { cash, principal, account }: Settlement) =>
  `${money(cash)} ${kinds[kind].returned} ${account.name}, e o saldo do título aumenta ${money(principal)}. ` +
  "A liquidação continua no histórico, marcada como estornada. O estorno não se desfaz.";

/** A situação da liquidação no histórico. */
export const settlementSituation = ({ reversal }: Settlement) =>
  reversal ? `Estornada em ${formatDate(reversal.date)}: ${reversal.reason}` : "Liquidada";
