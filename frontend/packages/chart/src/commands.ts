import type { ApiClient } from "@finance/shared/api/http";
import type { components } from "@finance/shared/api/schema";
import type { ChartAccount, ChartGroup } from "./domain/chart";
import { chartAccountPath, chartGroupPath } from "./queries";

type Bodies = components["schemas"];

/** O mesmo `requestId` enviado de novo devolve o grupo que já criou. */
export const registerGroup = (api: ApiClient, group: Bodies["CreateChartGroup"]) =>
  api<ChartGroup>("chart/groups", "POST", group);

/** Grava o nome e a situação, da revisão que a pessoa leu. */
export const editGroup = (api: ApiClient, id: string, group: Bodies["UpdateChartGroup"]) =>
  api<ChartGroup>(chartGroupPath(id), "PUT", group);

/** O mesmo `requestId` enviado de novo devolve a conta que já criou. */
export const registerAccount = (api: ApiClient, account: Bodies["CreateChartAccount"]) =>
  api<ChartAccount>("chart/accounts", "POST", account);

/** Grava o cadastro inteiro por cima, da revisão que a pessoa leu. */
export const editAccount = (api: ApiClient, id: string, account: Bodies["UpdateChartAccount"]) =>
  api<ChartAccount>(chartAccountPath(id), "PUT", account);
