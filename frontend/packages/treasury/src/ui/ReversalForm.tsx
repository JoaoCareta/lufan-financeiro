import { todayIn } from "@finance/shared/format/dates";
import { useApi, useTimeZone } from "@finance/shared/session/CompanySession";
import { EntryForm } from "@finance/shared/ui/EntryForm";
import { reverseTransfer } from "../commands";
import { reversalEffect, transferText, type StatementLine } from "../domain/treasury";

type Props = {
  transferId: string;
  /** O lado da transferência que o extrato mostra; sem ele, a tela ainda não o leu. */
  line?: StatementLine;
  /** O nome da conta do extrato. */
  account?: string;
  saved: (text: string) => void;
  cancel: () => void;
  reload: () => void;
};

/** O estorno de uma transferência inteira, na data que a pessoa informa. */
export function ReversalForm({ transferId, line, account, saved, cancel, reload }: Readonly<Props>) {
  const api = useApi();
  const today = todayIn(useTimeZone());
  return (
    <>
      {line && (
        <p>
          <data value={transferId}>{transferText(line)}</data>
        </p>
      )}
      <EntryForm
        command={"reverse-transfer/" + transferId}
        label="Estornar transferência"
        fields={[
          {
            name: "date",
            label: "Data do estorno",
            kind: "date",
            min: line?.date,
            defaultValue: today,
            cited: /^Informe uma data|^O estorno/,
          },
        ]}
        ask={{ title: "Estornar a transferência?", text: reversalEffect(line, account) }}
        submit={(requestId, { date }) => reverseTransfer(api, transferId, { requestId, date })}
        confirmed={() => saved("Transferência estornada.")}
        cancel={cancel}
        reload={reload}
      />
    </>
  );
}
