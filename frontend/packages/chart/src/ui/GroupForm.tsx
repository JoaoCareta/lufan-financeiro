import { useApi } from "@finance/shared/session/CompanySession";
import { EntryForm, type EntryField } from "@finance/shared/ui/EntryForm";
import { revisionField } from "@finance/shared/ui/entryValues";
import { editGroup, registerGroup } from "../commands";
import { natureNames, natureOptions, type ChartGroup, type Nature } from "../domain/chart";

/** O limite é o do servidor, que também o confere; a tela avisa antes de enviar. */
export const MAX_NAME = 160;

const nameField = (group?: ChartGroup) =>
  ({
    name: "name",
    label: "Nome",
    maxLength: MAX_NAME,
    defaultValue: group?.name,
    cited: /nome/i,
  }) as const satisfies EntryField;

type Props = {
  /** O grupo que se edita; sem ele, o formulário cadastra um. */
  group?: ChartGroup;
  saved: (text: string) => void;
  cancel: () => void;
  reload: () => void;
};

export function GroupForm({ group, saved, cancel, reload }: Readonly<Props>) {
  const api = useApi();
  if (!group)
    return (
      <EntryForm
        command="register-chart-group"
        title="Novo grupo"
        label="Salvar grupo"
        fields={[{ name: "nature", label: "Natureza", options: natureOptions }, nameField()]}
        submit={(requestId, { nature, name }) => registerGroup(api, { requestId, nature: nature as Nature, name })}
        confirmed={() => saved("Grupo cadastrado.")}
        cancel={cancel}
      />
    );
  const { id, active, nature } = group;
  return (
    <EntryForm
      command={"edit-chart-group/" + id}
      // A natureza não muda, e por isso não é um campo.
      title={"Editar grupo de " + natureNames[nature].toLowerCase()}
      label="Salvar alterações"
      fields={[nameField(group), revisionField(group)]}
      submit={(_requestId, { name, revision }) => editGroup(api, id, { name, active, revision })}
      confirmed={() => saved("Alterações salvas.")}
      cancel={cancel}
      reload={reload}
    />
  );
}
