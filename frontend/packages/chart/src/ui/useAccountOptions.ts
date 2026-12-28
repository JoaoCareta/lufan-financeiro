import { useRead } from "@finance/shared/reads/useRead";
import { useApi, usePermission } from "@finance/shared/session/CompanySession";
import { accountOptions, type Chart, type Nature } from "../domain/chart";
import { CHART_PATH } from "../queries";

type AccountOptions = {
  /** `null` enquanto nenhuma resposta chegou, quando a leitura falha e para quem não consulta o Plano de contas. */
  options: { value: string; label: string }[] | null;
  failed: boolean;
  reload: () => void;
};

/**
 * As contas utilizáveis da natureza, "Grupo · Conta" com o código na frente quando há, para outra tela escolher uma. Para um
 * filtro ([all]), também as inativas, marcadas: o que já se gravou com elas continua lá.
 */
export function useAccountOptions(nature: Nature, all = false): AccountOptions {
  const { value, reload } = useRead<Chart>(useApi(), usePermission("chart.open") ? CHART_PATH : null);
  const failed = value === "error";
  return { options: value === null || failed ? null : accountOptions(value.groups, nature, all), failed, reload };
}
