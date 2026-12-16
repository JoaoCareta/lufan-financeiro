import { useApi } from "@finance/shared/session/CompanySession";
import { EntryForm, type EntryField, type EntryValues } from "@finance/shared/ui/EntryForm";
import { editParty, registerParty, type PartyDetails } from "../commands";
import { documentText, roleOptions, type Party, type PartyRole } from "../domain/party";

/** Os limites são os do servidor, que também os confere; a tela avisa antes de enviar. */
const MAX_NAME = 160;
const MAX_PHONE = 40;
const MAX_ADDRESS = 255;

/** Os campos, com o que está gravado. A recusa do servidor aparece no campo que ela cita. */
function partyFields(party?: Party): EntryField[] {
  const fields: EntryField[] = [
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
  ];
  if (party)
    fields.push({
      name: "revision",
      label: "Revisão",
      kind: "integer",
      hidden: true,
      defaultValue: `${party.revision}`,
    });
  return fields;
}

/** O campo deixado em branco vai nulo. */
function partyDetails(values: EntryValues): PartyDetails {
  const optional = (name: string) => String(values[name]).trim() || null;
  return {
    name: String(values.name),
    roles: values.roles as PartyRole[],
    document: optional("document"),
    email: optional("email"),
    phone: optional("phone"),
    address: optional("address"),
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
  return (
    <EntryForm
      command={party ? "parties.edit." + party.id : "parties.register"}
      title={party ? "Editar parceiro" : "Novo parceiro"}
      label={party ? "Salvar alterações" : "Salvar parceiro"}
      fields={partyFields(party)}
      submit={(requestId, values) =>
        party
          ? editParty(api, party.id, {
              ...partyDetails(values),
              active: party.active,
              revision: Number(values.revision),
            })
          : registerParty(api, { ...partyDetails(values), requestId })
      }
      confirmed={(result) => saved(party ? "Alterações salvas." : "Parceiro cadastrado.", result)}
      reload={reload}
    >
      <button type="button" onClick={cancel}>
        Cancelar
      </button>
    </EntryForm>
  );
}
