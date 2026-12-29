import { useRef, type ReactNode } from "react";
import { formatDate } from "@finance/shared/format/dates";
import { money } from "@finance/shared/format/money";
import { RouteLink } from "@finance/shared/navigation/RouteLink";
import { useDebounced, usePagedRead } from "@finance/shared/reads/usePagedRead";
import { useApi, useCompanySession } from "@finance/shared/session/CompanySession";
import { Detail } from "@finance/shared/ui/Detail";
import { ReadError } from "@finance/shared/ui/ReadError";
import {
  balanceText,
  installmentText,
  isFiltered,
  kinds,
  OPEN_TITLES,
  statusText,
  type Title,
  type TitleFilter,
  type TitleKind,
  type TitlePage,
  type TitleTotals,
} from "../domain/title";
import { titleListPath } from "../queries";
import { TitleFilters } from "./TitleFilters";
import { useTitleRights } from "./useTitleRights";

type Props = { kind: TitleKind; filter: TitleFilter; setFilter: (filter: TitleFilter) => void };

/** Os títulos da natureza, do vencimento mais antigo para o mais novo, com a busca, os filtros e os totais do servidor. */
export function TitleList({ kind, filter, setFilter }: Readonly<Props>) {
  const { navigate } = useCompanySession();
  const { writes } = useTitleRights(kind);
  const { page, issue, nothingOpen } = kinds[kind];
  const search = useRef<HTMLInputElement>(null);
  const asked = useDebounced(filter);
  const list = usePagedRead<Title, TitlePage>(useApi(), titleListPath(kind, asked));
  /** O botão sai da tela com o resultado vazio, e o foco volta à busca. */
  const clear = () => {
    setFilter(OPEN_TITLES);
    search.current?.focus();
  };
  return (
    <>
      {writes && (
        <div className="row">
          <button type="button" className="primary" onClick={() => navigate({ page, form: "title" })}>
            {issue}
          </button>
        </div>
      )}
      <TitleFilters
        kind={kind}
        filter={filter}
        change={(part) => setFilter({ ...filter, ...part })}
        refusal={list.refusal}
        search={search}
      />
      <TitleRows
        kind={kind}
        list={list}
        empty={
          isFiltered(asked) ? (
            <>
              <p>Nenhum título encontrado com estes filtros.</p>
              <button type="button" onClick={clear}>
                Limpar filtros
              </button>
            </>
          ) : (
            <p>
              {nothingOpen}
              {writes && ` Use “${issue}” para incluir uma.`}
            </p>
          )
        }
      />
      {list.nav}
    </>
  );
}

type RowsProps = { kind: TitleKind; list: ReturnType<typeof usePagedRead<Title, TitlePage>>; empty: ReactNode };

/** As linhas com os totais ou, no lugar delas, o que há a dizer. */
function TitleRows({ kind, list, empty }: Readonly<RowsProps>) {
  const { items, page, loading, refusal, reload } = list;
  if (items === "error") return <ReadError message="Lista de títulos indisponível." retry={reload} />;
  const none = items === null || items.length === 0;
  // O vazio só é dito pela resposta: o da leitura anterior não vale para o filtro novo, nem o do filtro recusado.
  const answered = none && !loading && refusal === null;
  return (
    <div>
      {/* Fica na tela também calada: o leitor de tela só anuncia o que muda numa região que já estava lá. */}
      <div role="status" className={answered ? "empty" : undefined}>
        {answered && empty}
        {none && loading && <p>Consultando títulos…</p>}
      </div>
      {!none && page && <Totals {...page.totals} />}
      {!none && <TitleTable kind={kind} titles={items} loading={loading} />}
    </div>
  );
}

/** Os totais são de todo o filtro, e não só das páginas lidas. */
const Totals = ({ count, amount, balance }: TitleTotals) => (
  <dl className="details totals">
    <Detail name="Títulos">{count}</Detail>
    <Detail name="Valor total">{money(amount)}</Detail>
    <Detail name="Saldo em aberto">{money(balance)}</Detail>
  </dl>
);

function TitleTable({ kind, titles, loading }: Readonly<{ kind: TitleKind; titles: Title[]; loading: boolean }>) {
  const { page, party } = kinds[kind];
  return (
    <div className="table-scroll" role="region" aria-label="Lista de títulos" aria-busy={loading} tabIndex={0}>
      <table>
        <thead>
          <tr>
            <th scope="col">Vencimento</th>
            <th scope="col">Descrição</th>
            <th scope="col">{party}</th>
            <th scope="col">Parcela</th>
            <th scope="col">Situação</th>
            <th scope="col" className="amount">
              Valor
            </th>
            <th scope="col" className="amount">
              Saldo
            </th>
          </tr>
        </thead>
        <tbody>
          {titles.map((title) => (
            <tr key={title.id}>
              <td className="nowrap">{formatDate(title.dueDate)}</td>
              <td>
                <RouteLink to={{ page, titleId: title.id }}>{title.description}</RouteLink>
                {title.document && <small>{title.document}</small>}
              </td>
              <td className="text">{title.party?.name ?? "Não informado"}</td>
              <td className="nowrap">{installmentText(title)}</td>
              <td className={title.overdue ? "overdue nowrap" : "nowrap"}>{statusText(title)}</td>
              <td className="amount">{money(title.amount)}</td>
              <td className="amount">{balanceText(title)}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
