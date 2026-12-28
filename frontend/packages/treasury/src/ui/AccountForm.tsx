import { useApi } from "@finance/shared/session/CompanySession";
import { EntryForm, type EntryField, type EntryValues } from "@finance/shared/ui/EntryForm";
import { orNull, revisionField } from "@finance/shared/ui/entryValues";
import { editFinancialAccount, registerFinancialAccount } from "../commands";
import {
  kindOptions,
  openingSides,
  openingValues,
  OVERDRAWN,
  type AccountKind,
  type FinancialAccount,
} from "../domain/treasury";

const MAX_NAME = 160;
const MAX_BANK = 80;
const MAX_NUMBER = 20;

const blank = { name: "", kind: "", bank: null, branch: null, accountNumber: null, openedOn: "", opening: null };

/** Os campos, com o que está gravado. */
function accountFields(account?: FinancialAccount) {
  const { name, kind, bank, branch, accountNumber, openedOn, opening } = account ?? blank;
  // Quem grava vê os saldos: o inicial só vem nulo na conta nova.
  const start = openingValues(opening ?? "");
  return [
    { name: "name", label: "Nome", maxLength: MAX_NAME, defaultValue: name, cited: /nome/ },
    { name: "kind", label: "Tipo", options: kindOptions, defaultValue: kind },
    {
      name: "bank",
      label: "Banco",
      optional: "só na conta em banco",
      maxLength: MAX_BANK,
      defaultValue: bank ?? "",
      cited: /^Informe o banco|^Dados bancários/,
    },
    {
      name: "branch",
      label: "Agência",
      optional: true,
      maxLength: MAX_NUMBER,
      defaultValue: branch ?? "",
      cited: /^Informe agência/,
    },
    {
      name: "accountNumber",
      label: "Número da conta",
      optional: true,
      maxLength: MAX_NUMBER,
      defaultValue: accountNumber ?? "",
    },
    {
      name: "openedOn",
      label: "Data do saldo inicial",
      kind: "date",
      defaultValue: openedOn,
      cited: /uma data|primeiro movimento/,
    },
    {
      name: "opening",
      label: "Saldo inicial",
      kind: "money",
      defaultValue: start.opening,
      cited: /^Informe o saldo inicial|^Zere o saldo/,
    },
    {
      name: "overdrawn",
      label: "Situação do saldo inicial",
      options: openingSides,
      defaultValue: start.overdrawn,
    },
  ] as const satisfies readonly EntryField[];
}

const accountDetails = (values: EntryValues<ReturnType<typeof accountFields>>) => ({
  name: values.name,
  // A lista só tem os tipos do contrato.
  kind: values.kind as AccountKind,
  bank: orNull(values.bank),
  branch: orNull(values.branch),
  accountNumber: orNull(values.accountNumber),
  openedOn: values.openedOn,
  opening: values.opening,
  overdrawn: values.overdrawn === OVERDRAWN,
});

type Props = {
  /** A conta que se edita; sem ela, o formulário cadastra uma. */
  account?: FinancialAccount;
  saved: (text: string) => void;
  cancel: () => void;
  reload: () => void;
};

export function AccountForm({ account, saved, cancel, reload }: Readonly<Props>) {
  const api = useApi();
  if (!account)
    return (
      <EntryForm
        command="register-financial-account"
        title="Nova conta"
        label="Salvar conta"
        fields={accountFields()}
        submit={(requestId, values) => registerFinancialAccount(api, { ...accountDetails(values), requestId })}
        confirmed={() => saved("Conta cadastrada.")}
        cancel={cancel}
      />
    );
  const { id, active } = account;
  return (
    <EntryForm
      command={"edit-financial-account/" + id}
      title="Editar conta"
      label="Salvar alterações"
      fields={[...accountFields(account), revisionField(account)]}
      submit={(_requestId, { revision, ...values }) =>
        editFinancialAccount(api, id, { ...accountDetails(values), active, revision })
      }
      confirmed={() => saved("Alterações salvas.")}
      cancel={cancel}
      reload={reload}
    />
  );
}
