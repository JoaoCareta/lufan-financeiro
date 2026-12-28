import type { ApiClient } from "@finance/shared/api/http";
import type { components } from "@finance/shared/api/schema";
import type { FinancialAccount, Transfer } from "./domain/treasury";
import { FINANCIAL_ACCOUNTS_PATH, financialAccountPath, transferReversalPath, TRANSFERS_PATH } from "./queries";

type Bodies = components["schemas"];

/** O mesmo `requestId` enviado de novo devolve a conta que já criou. */
export const registerFinancialAccount = (api: ApiClient, account: Bodies["CreateFinancialAccount"]) =>
  api<FinancialAccount>(FINANCIAL_ACCOUNTS_PATH, "POST", account);

/** Grava o cadastro inteiro por cima, da revisão que a pessoa leu. */
export const editFinancialAccount = (api: ApiClient, id: string, account: Bodies["UpdateFinancialAccount"]) =>
  api<FinancialAccount>(financialAccountPath(id), "PUT", account);

/** O mesmo `requestId` enviado de novo devolve a transferência já feita. */
export const transferBetweenAccounts = (api: ApiClient, transfer: Bodies["CreateTransfer"]) =>
  api<Transfer>(TRANSFERS_PATH, "POST", transfer);

/** Devolve o valor à conta de origem, por outra transferência no sentido contrário. */
export const reverseTransfer = (api: ApiClient, id: string, reversal: Bodies["CreateTransferReversal"]) =>
  api<Transfer>(transferReversalPath(id), "POST", reversal);
