import type { usePartyOptions } from "@finance/parties";
import type { EntryField, EntryValues } from "@finance/shared/ui/EntryForm";
import { orNull } from "@finance/shared/ui/entryValues";
import {
  accountOption,
  isPartlySettled,
  kinds,
  partyOption,
  withChosen,
  type Option,
  type Title,
  type TitleKind,
} from "../domain/title";

const MAX_DESCRIPTION = 160;
const MAX_DOCUMENT = 60;
const MAX_NOTE = 500;

type Parties = ReturnType<typeof usePartyOptions>;
type Context = {
  kind: TitleKind;
  title?: Title;
  today: string;
  parties: Parties;
  /** As contas do plano, nulas enquanto não chegam. */
  accounts: Option[] | null;
  search: string;
  setSearch: (text: string) => void;
};

/** O que dizer da busca de parceiro. */
function searchHint({ options, more, failed, refusal }: Parties) {
  if (failed) return refusal ?? undefined;
  if (options === null) return "Consultando…";
  if (options.length === 0) return "Nenhum encontrado.";
  return more ? "Há mais além destes. Busque pelo nome." : undefined;
}

/** Com o que os campos começam: o que está gravado ou, no lançamento, o mês de hoje na competência. */
const startOf = (today: string, title?: Title) =>
  title
    ? { ...title, document: title.document ?? "", note: title.note ?? "", locked: isPartlySettled(title) }
    : { ...NOTHING, competence: today.replace(/-\d\d$/, "") };
const NOTHING = { description: "", document: "", note: "", amount: "", dueDate: "", locked: false };

/** Os campos, com o que está gravado. A recusa do servidor aparece no campo que ela cita. */
export function titleFields({ kind, title, today, parties, accounts, search, setSearch }: Context) {
  const { party, partyRequired, searchParty } = kinds[kind];
  const cited = title && partyOption(title.party);
  const start = startOf(today, title);
  return [
    {
      name: "partyId",
      label: party,
      optional: !partyRequired,
      options: withChosen(parties.options, cited),
      search: { label: searchParty, value: search, change: setSearch, hint: searchHint(parties) },
      defaultValue: cited?.value,
      cited: /^Escolha um (cliente|parceiro)/,
    },
    {
      name: "accountId",
      label: "Conta do plano",
      options: withChosen(accounts, title && accountOption(title.account)),
      defaultValue: title?.account.id,
      cited: /^Escolha uma conta/,
    },
    {
      name: "description",
      label: "Descrição",
      maxLength: MAX_DESCRIPTION,
      defaultValue: start.description,
      cited: /^Informe uma descrição/,
    },
    {
      name: "document",
      label: "Documento",
      optional: true,
      maxLength: MAX_DOCUMENT,
      defaultValue: start.document,
      cited: /^Informe um documento/,
    },
    {
      name: "amount",
      label: "Valor",
      kind: "money",
      min: "0.01",
      // Com liquidação de pé, o servidor não aceita outro valor.
      hidden: start.locked,
      defaultValue: start.amount,
      cited: /^Informe um valor|^O valor não alcança|mudar o valor/,
    },
    {
      name: "dueDate",
      label: title ? "Vencimento" : "Primeiro vencimento",
      kind: "date",
      max: "2100-12-31",
      defaultValue: start.dueDate,
      cited: /vencimento/,
    },
    {
      name: "competence",
      label: "Competência",
      kind: "month",
      min: "2000-01",
      max: "2100-12",
      defaultValue: start.competence,
      cited: /competência/,
    },
    {
      name: "note",
      label: "Observação",
      optional: true,
      maxLength: MAX_NOTE,
      defaultValue: start.note,
      cited: /^Informe uma observação/,
    },
  ] as const satisfies readonly EntryField[];
}

export const installmentsField = {
  name: "installments",
  label: "Parcelas",
  kind: "integer",
  min: "1",
  max: "60",
  defaultValue: "1",
  cited: /parcela/,
} as const satisfies EntryField;

/** O que o lançamento e a edição gravam igual. */
export const titleBody = ({ partyId, document, note, ...values }: EntryValues<ReturnType<typeof titleFields>>) => ({
  ...values,
  partyId: orNull(partyId),
  document: orNull(document),
  note: orNull(note),
});
