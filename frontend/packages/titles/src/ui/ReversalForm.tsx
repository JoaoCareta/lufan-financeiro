import { todayIn } from "@finance/shared/format/dates";
import { useApi, useTimeZone } from "@finance/shared/session/CompanySession";
import { EntryForm } from "@finance/shared/ui/EntryForm";
import { reverseSettlement } from "../commands";
import { reversalEffect, settlementText, type Settlement } from "../domain/settlement";
import type { Title, TitleDetails, TitleKind } from "../domain/title";

const MAX_REASON = 500;

type Props = {
  kind: TitleKind;
  title: Title;
  settlement: Settlement;
  saved: (text: string, details: TitleDetails) => void;
  cancel: () => void;
};

/** O estorno de uma liquidação inteira, na data e com o motivo que a pessoa informa. */
export function ReversalForm({ kind, title, settlement, saved, cancel }: Readonly<Props>) {
  const api = useApi();
  const today = todayIn(useTimeZone());
  const { id, date } = settlement;
  return (
    <>
      <p>
        <data value={id}>{settlementText(settlement)}</data>
      </p>
      <EntryForm
        command={"reverse-settlement/" + id}
        label="Estornar liquidação"
        fields={[
          {
            name: "date",
            label: "Data do estorno",
            kind: "date",
            min: date,
            defaultValue: today,
            cited: /^Informe uma data|^O estorno/,
          },
          { name: "reason", label: "Motivo", maxLength: MAX_REASON, cited: /^Informe o motivo/ },
        ]}
        ask={{ title: "Estornar a liquidação?", text: reversalEffect(kind, settlement) }}
        submit={(requestId, values) =>
          reverseSettlement(api, kind, { titleId: title.id, settlementId: id }, { ...values, requestId })
        }
        confirmed={(details) => saved("Liquidação estornada.", details)}
        cancel={cancel}
        reload={cancel}
      />
    </>
  );
}
