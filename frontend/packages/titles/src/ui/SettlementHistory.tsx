import { formatDate } from "@finance/shared/format/dates";
import { money } from "@finance/shared/format/money";
import { useCompanySession } from "@finance/shared/session/CompanySession";
import { methodText, settlementSituation, type Settlement } from "../domain/settlement";
import { kinds, type TitleKind } from "../domain/title";
import { useTitleRights } from "./useTitleRights";

type Props = { kind: TitleKind; titleId: string; settlements: Settlement[] };

const AMOUNTS = ["Principal", "Juros", "Multa", "Desconto", "No caixa"];

/** Todas as liquidações do título. A estornada continua, marcada, com a data e o motivo do estorno. */
export function SettlementHistory({ kind, titleId, settlements }: Readonly<Props>) {
  const { settles } = useTitleRights(kind);
  if (settlements.length === 0) return null;
  return (
    <>
      <h2>Liquidações</h2>
      <div className="table-scroll" role="region" aria-label="Liquidações" tabIndex={0}>
        <table>
          <thead>
            <tr>
              <th scope="col">Data</th>
              <th scope="col">Conta</th>
              <th scope="col">Meio</th>
              {AMOUNTS.map((name) => (
                <th key={name} scope="col" className="amount">
                  {name}
                </th>
              ))}
              <th scope="col">Situação</th>
              {settles && <th scope="col">Ações</th>}
            </tr>
          </thead>
          <tbody>
            {settlements.map((settlement) => (
              <tr key={settlement.id}>
                <td className="nowrap">{formatDate(settlement.date)}</td>
                <td className="text">{settlement.account.name}</td>
                <td>{methodText(settlement.method)}</td>
                <td className="amount">{money(settlement.principal)}</td>
                <td className="amount">{money(settlement.interest)}</td>
                <td className="amount">{money(settlement.fine)}</td>
                <td className="amount">{money(settlement.discount)}</td>
                <td className="amount">{money(settlement.cash)}</td>
                <td className="text">{settlementSituation(settlement)}</td>
                {settles && (
                  <td>
                    {settlement.reversal === null && (
                      <ReversalButton kind={kind} titleId={titleId} settlement={settlement} />
                    )}
                  </td>
                )}
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </>
  );
}

function ReversalButton({
  kind,
  titleId,
  settlement,
}: Readonly<Omit<Props, "settlements"> & { settlement: Settlement }>) {
  const { navigate } = useCompanySession();
  const { id, date, cash } = settlement;
  return (
    <button
      type="button"
      aria-label={`Estornar a liquidação de ${money(cash)} em ${formatDate(date)}`}
      onClick={() => navigate({ page: kinds[kind].page, titleId, form: "reversal", settlementId: id })}
    >
      Estornar
    </button>
  );
}
