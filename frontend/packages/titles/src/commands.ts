import type { ApiClient } from "@finance/shared/api/http";
import type { components } from "@finance/shared/api/schema";
import type { TitleKind, TitleDetails } from "./domain/title";
import { cancellationPath, settlementReversalPath, settlementsPath, titlePath, titlesPath } from "./queries";

type Bodies = components["schemas"];

/** Lança uma ou mais parcelas e devolve a ficha da primeira. O mesmo `requestId` enviado de novo devolve as que já lançou. */
export const issueTitle = (api: ApiClient, kind: TitleKind, title: Bodies["CreateTitle"]) =>
  api<TitleDetails>(titlesPath(kind), "POST", title);

/** Grava o título inteiro por cima, da revisão que a pessoa leu. As outras parcelas não mudam. */
export const editTitle = (api: ApiClient, kind: TitleKind, id: string, title: Bodies["UpdateTitle"]) =>
  api<TitleDetails>(titlePath(kind, id), "PUT", title);

/** O mesmo motivo enviado de novo devolve o título já cancelado. */
export const cancelTitle = (api: ApiClient, kind: TitleKind, id: string, cancellation: Bodies["CancelTitle"]) =>
  api<TitleDetails>(cancellationPath(kind, id), "POST", cancellation);

/** Baixa o principal do título e movimenta o caixa, na mesma gravação. */
export const settleTitle = (api: ApiClient, kind: TitleKind, id: string, settlement: Bodies["CreateSettlement"]) =>
  api<TitleDetails>(settlementsPath(kind, id), "POST", settlement);

/** De que liquidação, e de que título, é o estorno. */
type Settled = { titleId: string; settlementId: string };

/** Devolve o principal ao saldo do título e desfaz o movimento do caixa. */
export const reverseSettlement = (
  api: ApiClient,
  kind: TitleKind,
  { titleId, settlementId }: Settled,
  reversal: Bodies["CreateSettlementReversal"],
) => api<TitleDetails>(settlementReversalPath(kind, titleId, settlementId), "POST", reversal);
