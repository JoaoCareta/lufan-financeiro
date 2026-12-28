import type { RefObject } from "react";
import { useAccountOptions } from "@finance/chart";
import { usePartyOptions } from "@finance/parties";
import { usePermission } from "@finance/shared/session/CompanySession";
import { FilterSelect } from "@finance/shared/ui/FilterSelect";
import { ReadError } from "@finance/shared/ui/ReadError";
import { kinds, optionOf, statusOptions, withChosen, type TitleFilter, type TitleKind } from "../domain/title";

type Change = { filter: TitleFilter; change: (part: Partial<TitleFilter>) => void };
type Props = Change & {
  kind: TitleKind;
  /** Por que o servidor recusou o filtro. */
  refusal: string | null;
  search: RefObject<HTMLInputElement | null>;
};

/** A busca e os filtros da lista. O de parceiro e o de conta só aparecem para quem consulta aqueles cadastros. */
export function TitleFilters({ kind, filter, change, refusal, search }: Readonly<Props>) {
  const parties = usePermission("parties.open");
  const chart = usePermission("chart.open");
  // Só a recusa da busca tem um texto único: as datas têm várias, e as outras escolhas não erram.
  const badSearch = refusal !== null && /^Busque/.test(refusal);
  const badDates = refusal !== null && !badSearch;
  /** O botão que lê de novo sai da tela com o foco, que volta à busca. */
  const retry = (read: () => void) => () => {
    read();
    search.current?.focus();
  };
  return (
    <div role="search" className="filters">
      <label>
        Buscar por descrição ou documento
        <input
          ref={search}
          type="search"
          value={filter.search}
          aria-invalid={badSearch}
          onChange={(e) => change({ search: e.target.value })}
        />
      </label>
      <label>
        Vence de
        <input
          type="date"
          value={filter.from}
          aria-invalid={badDates}
          onChange={(e) => change({ from: e.target.value })}
        />
      </label>
      <label>
        Vence até
        <input
          type="date"
          value={filter.until}
          aria-invalid={badDates}
          onChange={(e) => change({ until: e.target.value })}
        />
      </label>
      <FilterSelect
        label="Situação"
        options={statusOptions}
        value={filter.status}
        choose={(status) => change({ status })}
      />
      {parties && <PartyFilter kind={kind} filter={filter} change={change} retry={retry} />}
      {chart && <AccountFilter kind={kind} filter={filter} change={change} retry={retry} />}
    </div>
  );
}

type ReadFilter = Change & { kind: TitleKind; retry: (read: () => void) => () => void };

function PartyFilter({ kind, filter, change, retry }: Readonly<ReadFilter>) {
  const { roles, party, searchParty } = kinds[kind];
  const { options, more, failed, refusal, reload } = usePartyOptions(roles, filter.partySearch, true);
  const offered = withChosen(options, filter.party);
  return (
    <>
      {/* Só quem tem mais parceiros do que cabem na lista precisa da busca. */}
      {(more || filter.partySearch !== "") && (
        <label>
          {searchParty}
          <input
            type="search"
            value={filter.partySearch}
            aria-invalid={refusal !== null}
            onChange={(e) => change({ partySearch: e.target.value })}
          />
          {refusal !== null && <span className="field-refusal">{refusal}</span>}
        </label>
      )}
      <FilterSelect
        label={party}
        options={offered}
        value={filter.party.value}
        choose={(value) => change({ party: optionOf(offered, value) })}
      />
      {failed && refusal === null && <ReadError message="Lista de parceiros indisponível." retry={retry(reload)} />}
    </>
  );
}

function AccountFilter({ kind, filter, change, retry }: Readonly<ReadFilter>) {
  const { options, failed, reload } = useAccountOptions(kinds[kind].nature, true);
  const offered = withChosen(options, filter.account);
  return (
    <>
      <FilterSelect
        label="Conta do plano"
        all="Todas"
        options={offered}
        value={filter.account.value}
        choose={(value) => change({ account: optionOf(offered, value) })}
      />
      {failed && <ReadError message="Plano de contas indisponível." retry={retry(reload)} />}
    </>
  );
}
