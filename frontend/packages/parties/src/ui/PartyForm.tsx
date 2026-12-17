import { useApi } from "@finance/shared/session/CompanySession";
import { EntryForm, type EntryField, type EntryValues } from "@finance/shared/ui/EntryForm";
import { editParty, registerParty, type PartyDetails } from "../commands";
import { documentText, roleOptions, type Party } from "../domain/party";

/** Os limites são os do servidor, que também os confere; a tela avisa antes de enviar. */
const MAX_NAME = 160;
const MAX_PHONE = 40;
const MAX_ADDRESS = 255;

/** Os campos, com o que está gravado. A recusa do servidor aparece no campo que ela cita. */
const partyFields = (party?: Party) =>
  [
    { name: "name", label: "Nome", maxLength: MAX_NAME, defaultValue: party?.name, cited: /nome/i },
    {
      name: "document",
      label: "CPF ou CNPJ",
      optional: true,
      defaultValue: documentText(party?.document ?? ""),
      cited: /documento|CPF/i,
    },
    {
      name: "roles",
      label: "Papéis",
      options: roleOptions,
      several: true,
      defaultValue: party?.roles.join(),
      cited: /papel/i,
    },
    {
      name: "email",
      label: "E-mail",
      optional: true,
      inputMode: "email",
      defaultValue: party?.email ?? "",
      cited: /e-mail/i,
    },
    {
      name: "phone",
      label: "Telefone",
      optional: true,
      inputMode: "tel",
      maxLength: MAX_PHONE,
      defaultValue: party?.phone ?? "",
      cited: /telefone/i,
    },
    {
      name: "address",
      label: "Endereço",
      optional: true,
      maxLength: MAX_ADDRESS,
      defaultValue: party?.address ?? "",
      cited: /endereço/i,
    },
  ] as const satisfies readonly EntryField[];

/** A revisão que a pessoa leu. Vai escondida, para o envio pendente não a trocar pela de outra leitura. */
export const revisionField = ({ revision }: Party) =>
  ({
    name: "revision",
    label: "Revisão",
    kind: "integer",
    hidden: true,
    defaultValue: String(revision),
  }) as const satisfies EntryField;

/** O campo deixado em branco vai nulo. */
const orNull = (text: string) => text.trim() || null;

function partyDetails(values: EntryValues<ReturnType<typeof partyFields>>): PartyDetails {
  const { name, roles, document, email, phone, address } = values;
  return {
    name,
    roles,
    document: orNull(document),
    email: orNull(email),
    phone: orNull(phone),
    address: orNull(address),
  };
}

type Props = {
  /** O parceiro que se edita; sem ele, o formulário cadastra um. */
  party?: Party;
  saved: (text: string, party: Party) => void;
  cancel: () => void;
  reload?: () => void;
};

export function PartyForm({ party, saved, cancel, reload }: Readonly<Props>) {
  const api = useApi();
  if (!party)
    return (
      <EntryForm
        command="register-party"
        title="Novo parceiro"
        label="Salvar parceiro"
        fields={partyFields()}
        submit={(requestId, values) => registerParty(api, { ...partyDetails(values), requestId })}
        confirmed={(created) => saved("Parceiro cadastrado.", created)}
        cancel={cancel}
      />
    );
  const { id, active } = party;
  return (
    <EntryForm
      command={"edit-party/" + id}
      title="Editar parceiro"
      label="Salvar alterações"
      fields={[...partyFields(party), revisionField(party)]}
      submit={(_requestId, { revision, ...values }) =>
        editParty(api, id, { ...partyDetails(values), active, revision })
      }
      confirmed={(edited) => saved("Alterações salvas.", edited)}
      cancel={cancel}
      reload={reload}
    />
  );
}
