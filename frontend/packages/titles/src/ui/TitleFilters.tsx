import type { RefObject } from "react";
import { useAccountOptions } from "@finance/chart";
import { usePartyOptions } from "@finance/parties";
import { usePermission } from "@finance/shared/session/CompanySession";
import { FilterSelect } from "@finance/shared/ui/FilterSelect";
import { kinds, statusOptions, withChosen, type TitleFilter, type TitleKind } from "../domain/title";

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
  const badDates = refusal !== null && /data|período/i.test(refusal);
  return (
    <div role="search" className="filters">
      <label>
        Buscar por descrição ou documento
        <input
          ref={search}
          type="search"
          value={filter.search}
          aria-invalid={refusal !== null && !badDates}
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
      {parties && <PartyFilter kind={kind} filter={filter} change={change} />}
      {chart && <AccountFilter kind={kind} filter={filter} change={change} />}
    </div>
  );
}

function PartyFilter({ kind, filter, change }: Readonly<Change & { kind: TitleKind }>) {
  const { roles, party, searchParty } = kinds[kind];
  const { options, more, refusal } = usePartyOptions(roles, filter.partySearch);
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
        choose={(value) => change({ party: offered.find((o) => o.value === value) ?? { value: "", label: "" } })}
      />
    </>
  );
}

function AccountFilter({ kind, filter, change }: Readonly<Change & { kind: TitleKind }>) {
  const { options } = useAccountOptions(kinds[kind].nature);
  return (
    <FilterSelect
      label="Conta do plano"
      all="Todas"
      options={options ?? []}
      value={filter.account}
      choose={(account) => change({ account })}
    />
  );
}
