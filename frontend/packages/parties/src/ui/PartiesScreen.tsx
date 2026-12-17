import { useState } from "react";
import { useCompanySession, usePermission } from "@finance/shared/session/CompanySession";
import { Feedback } from "@finance/shared/ui/Feedback";
import { NO_FILTER, type Party } from "../domain/party";
import { PartyForm } from "./PartyForm";
import { PartyList } from "./PartyList";
import { PartyRecord } from "./PartyRecord";

type Props = {
  /** O parceiro aberto; sem ele, a lista. */
  partyId?: string;
  /** O formulário aberto: o do parceiro ou, sem ele, o de um novo. Quem não grava vê só a consulta. */
  editing?: boolean;
};

/** O cadastro de parceiros: a lista, a ficha de um e o formulário, cada um no próprio endereço. */
export function PartiesScreen({ partyId, editing = false }: Readonly<Props>) {
  const { navigate } = useCompanySession();
  const writing = usePermission("parties.write") && editing;
  // Aqui, e não na lista: quem volta da ficha encontra a busca como deixou.
  const [filter, setFilter] = useState(NO_FILTER);
  const [notice, setNotice] = useState<{ text: string; partyId: string } | null>(null);
  // O aviso é da ficha em que o comando terminou: sair dela o apaga, e começar outro comando também.
  if (notice && (notice.partyId !== partyId || writing)) setNotice(null);
  const close = () => navigate({ page: "parties", partyId }, true);
  const saved = (text: string, party: Party) => {
    setNotice({ text, partyId: party.id });
    navigate({ page: "parties", partyId: party.id }, true);
  };

  return (
    <div className="stack" onSubmit={() => setNotice(null)}>
      {notice && <Feedback>{notice.text}</Feedback>}
      {partyId !== undefined && (
        <PartyRecord key={partyId + writing} partyId={partyId} editing={writing} saved={saved} cancel={close} />
      )}
      {partyId === undefined && writing && <PartyForm saved={saved} cancel={close} />}
      {partyId === undefined && !writing && <PartyList filter={filter} setFilter={setFilter} />}
    </div>
  );
}
