import { useApi } from "@finance/shared/session/CompanySession";
import { EntryForm, type EntryField, type EntryValues } from "@finance/shared/ui/EntryForm";
import { orNull, revisionField } from "@finance/shared/ui/entryValues";
import { editAccount, registerAccount } from "../commands";
import { groupOptions, type ChartAccount, type ChartBranch } from "../domain/chart";
import { MAX_NAME } from "./GroupForm";

const MAX_CODE = 20;

/** Os campos, com o que está gravado. A recusa do nome repetido também fala do grupo: a do campo dele é mais estrita. */
const accountFields = (branches: ChartBranch[], account?: ChartAccount) =>
  [
    {
      name: "groupId",
      label: "Grupo",
      options: groupOptions(branches, branches.find(({ group }) => group.id === account?.groupId)?.group),
      defaultValue: account?.groupId,
      cited: /grupo ativo|mesma natureza/i,
    },
    {
      name: "code",
      label: "Código",
      optional: true,
      maxLength: MAX_CODE,
      defaultValue: account?.code ?? "",
      cited: /código/i,
    },
    { name: "name", label: "Nome", maxLength: MAX_NAME, defaultValue: account?.name, cited: /nome/i },
  ] as const satisfies readonly EntryField[];

const accountDetails = ({ groupId, code, name }: EntryValues<ReturnType<typeof accountFields>>) => ({
  groupId,
  code: orNull(code),
  name,
});

type Props = {
  branches: ChartBranch[];
  /** A conta que se edita; sem ela, o formulário cadastra uma. */
  account?: ChartAccount;
  saved: (text: string) => void;
  cancel: () => void;
  reload: () => void;
};

export function AccountForm({ branches, account, saved, cancel, reload }: Readonly<Props>) {
  const api = useApi();
  if (!account)
    return (
      <EntryForm
        command="register-chart-account"
        title="Nova conta"
        label="Salvar conta"
        fields={accountFields(branches)}
        submit={(requestId, values) => registerAccount(api, { ...accountDetails(values), requestId })}
        confirmed={() => saved("Conta cadastrada.")}
        cancel={cancel}
      />
    );
  const { id, active } = account;
  return (
    <EntryForm
      command={"edit-chart-account/" + id}
      title="Editar conta"
      label="Salvar alterações"
      fields={[...accountFields(branches, account), revisionField(account)]}
      submit={(_requestId, { revision, ...values }) =>
        editAccount(api, id, { ...accountDetails(values), active, revision })
      }
      confirmed={() => saved("Alterações salvas.")}
      cancel={cancel}
      reload={reload}
    />
  );
}
