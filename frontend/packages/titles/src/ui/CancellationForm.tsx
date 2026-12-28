import { useApi } from "@finance/shared/session/CompanySession";
import { EntryForm } from "@finance/shared/ui/EntryForm";
import { revisionField } from "@finance/shared/ui/entryValues";
import { cancelTitle } from "../commands";
import { cancellationEffect, type Title, type TitleDetails, type TitleKind } from "../domain/title";

const MAX_REASON = 500;

type Props = {
  kind: TitleKind;
  title: Title;
  saved: (text: string, details: TitleDetails) => void;
  cancel: () => void;
};

/** O cancelamento de um título, com o motivo. Outra pessoa o mudou: volta-se à ficha, que lê o de agora. */
export function CancellationForm({ kind, title, saved, cancel }: Readonly<Props>) {
  const api = useApi();
  return (
    <EntryForm
      command={"cancel-title/" + title.id}
      title={"Cancelar título: " + title.description}
      label="Cancelar título"
      dismiss="Voltar"
      fields={[
        { name: "reason", label: "Motivo", maxLength: MAX_REASON, cited: /^Informe o motivo/ },
        revisionField(title),
      ]}
      ask={{ title: "Cancelar o título?", text: cancellationEffect(title) }}
      submit={(_requestId, cancellation) => cancelTitle(api, kind, title.id, cancellation)}
      confirmed={(details) => saved("Título cancelado.", details)}
      cancel={cancel}
      reload={cancel}
    />
  );
}
