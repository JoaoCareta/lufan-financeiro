import { ApiError, Status } from "@finance/shared/api/http";
import { todayIn } from "@finance/shared/format/dates";
import { useApi, useTimeZone } from "@finance/shared/session/CompanySession";
import { EntryForm } from "@finance/shared/ui/EntryForm";
import { transferBetweenAccounts } from "../commands";
import { accountOptions, type FinancialAccount } from "../domain/treasury";

const MAX_DESCRIPTION = 160;

type Props = { accounts: FinancialAccount[]; saved: (text: string) => void; cancel: () => void };

/** Uma transferência entre duas contas ativas. */
export function TransferForm({ accounts, saved, cancel }: Readonly<Props>) {
  const api = useApi();
  const today = todayIn(useTimeZone());
  const options = accountOptions(accounts);
  return (
    <EntryForm
      command="transfer-between-accounts"
      title="Nova transferência"
      label="Transferir"
      fields={[
        // Antes das contas: a recusa da data também traz o nome de uma delas.
        {
          name: "date",
          label: "Data",
          kind: "date",
          defaultValue: today,
          cited: /^A data|^Informe uma data/,
        },
        { name: "fromAccountId", label: "De qual conta", options, cited: /^A conta|^Escolha uma/ },
        { name: "toAccountId", label: "Para qual conta", options, cited: /^Escolha duas/ },
        { name: "amount", label: "Valor", kind: "money", min: "0.01", cited: /^Informe um valor/ },
        { name: "description", label: "Descrição", maxLength: MAX_DESCRIPTION, cited: /^Informe uma descrição/ },
      ]}
      submit={async (requestId, values) => {
        // A mesma recusa do servidor, sem ir até ele.
        if (values.fromAccountId === values.toAccountId)
          throw new ApiError(Status.BAD_REQUEST, "Escolha duas contas diferentes.");
        return transferBetweenAccounts(api, { ...values, requestId });
      }}
      confirmed={() => saved("Transferência registrada.")}
      cancel={cancel}
    />
  );
}
