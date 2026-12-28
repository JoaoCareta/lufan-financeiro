import { useRead } from "@finance/shared/reads/useRead";
import { useApi, usePermission } from "@finance/shared/session/CompanySession";
import { accountOptions, type FinancialAccounts } from "../domain/treasury";
import { FINANCIAL_ACCOUNTS_PATH } from "../queries";

type AccountOptions = {
  /** `null` enquanto nenhuma resposta chegou, quando a leitura falha e para quem não consulta a Tesouraria. */
  options: { value: string; label: string }[] | null;
  failed: boolean;
  reload: () => void;
};

/** As contas financeiras ativas, para outra tela escolher uma. */
export function useFinancialAccountOptions(): AccountOptions {
  const { value, reload } = useRead<FinancialAccounts>(
    useApi(),
    usePermission("treasury.open") ? FINANCIAL_ACCOUNTS_PATH : null,
  );
  const failed = value === "error";
  return { options: value === null || failed ? null : accountOptions(value.items), failed, reload };
}
