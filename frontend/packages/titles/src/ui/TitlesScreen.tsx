import { useState } from "react";
import type { Route } from "@finance/shared/navigation/routes";
import { useCompanySession } from "@finance/shared/session/CompanySession";
import { Feedback } from "@finance/shared/ui/Feedback";
import { ALREADY_ISSUED, kinds, OPEN_TITLES, type TitleDetails, type TitleKind } from "../domain/title";
import { TitleForm } from "./TitleForm";
import { TitleList } from "./TitleList";
import { TitleRecord } from "./TitleRecord";
import { useTitleRights } from "./useTitleRights";

export type TitlesRoute = Extract<Route, { page: "payables" | "receivables" }>;
type Props = { kind: TitleKind; route: Omit<TitlesRoute, "page"> };

/** Contas a pagar ou a receber: a lista, a ficha de um título e os formulários, cada um no próprio endereço. */
export function TitlesScreen({ kind, route }: Readonly<Props>) {
  const { navigate } = useCompanySession();
  const { writes, settles } = useTitleRights(kind);
  const { page } = kinds[kind];
  const { titleId } = route;
  const allowed = { title: writes, cancellation: writes, settlement: settles, reversal: settles };
  const form = route.form && allowed[route.form] ? route.form : undefined;
  // Aqui, e não na lista: quem volta da ficha encontra os filtros como deixou.
  const [filter, setFilter] = useState(OPEN_TITLES);
  const [notice, setNotice] = useState<{ text: string; titleId?: string; fault?: boolean } | null>(null);
  // O aviso é da ficha em que o comando terminou: sair dela o apaga, e começar outro comando também.
  if (notice && (notice.titleId !== titleId || form)) setNotice(null);
  const close = () => navigate({ page, titleId }, true);
  const saved = (text: string, { title }: TitleDetails, fault = false) => {
    setNotice({ text, titleId: title.id, fault });
    navigate({ page, titleId: title.id }, true);
  };
  /** Cancelado, o título já lançado só aparece entre todos. */
  const check = () => {
    setFilter({ ...OPEN_TITLES, status: "" });
    setNotice({ text: ALREADY_ISSUED, fault: true });
    navigate({ page }, true);
  };
  return (
    <div className="stack" onSubmit={() => setNotice(null)}>
      {notice && <Feedback fault={notice.fault}>{notice.text}</Feedback>}
      {titleId !== undefined && (
        <TitleRecord
          // Cada tela lê o título de agora.
          key={`${titleId}/${form}`}
          kind={kind}
          titleId={titleId}
          form={form}
          settlementId={route.settlementId}
          saved={saved}
          close={close}
        />
      )}
      {titleId === undefined && form === "title" && (
        <TitleForm kind={kind} saved={saved} cancel={close} check={check} />
      )}
      {titleId === undefined && form !== "title" && <TitleList kind={kind} filter={filter} setFilter={setFilter} />}
    </div>
  );
}
