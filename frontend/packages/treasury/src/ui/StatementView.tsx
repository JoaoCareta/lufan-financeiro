import { useState, type ReactNode } from "react";
import { formatDate } from "@finance/shared/format/dates";
import { money } from "@finance/shared/format/money";
import { RouteLink } from "@finance/shared/navigation/RouteLink";
import type { Route } from "@finance/shared/navigation/routes";
import { usePagedRead } from "@finance/shared/reads/usePagedRead";
import { useApi, useCompanySession } from "@finance/shared/session/CompanySession";
import { ReadError } from "@finance/shared/ui/ReadError";
import { canReverse, lineText, signedAmount, type Statement, type StatementLine } from "../domain/treasury";
import { statementPath, type Period } from "../queries";
import { ReversalForm } from "./ReversalForm";
import { useTreasuryRights } from "./useTreasuryRights";

type Props = {
  accountId: string;
  period: Period;
  /** A transferência que se estorna: o formulário fica no lugar do extrato, que continua lido. */
  reversing?: string;
  saved: (text: string) => void;
};

/** O extrato de uma conta num período, do dia mais antigo para o mais novo, e o estorno das transferências dele. */
export function StatementView({ accountId, period, reversing, saved }: Readonly<Props>) {
  const { navigate } = useCompanySession();
  const [version, setVersion] = useState(0);
  const list = usePagedRead<StatementLine, Statement>(useApi(), statementPath(accountId, period), version);
  const { items, page } = list;
  const lines = Array.isArray(items) ? items : [];
  // O saldo anterior de uma página seguinte é o do meio da lista: o do período é o da primeira, a única que tem todas as linhas.
  const [first, setFirst] = useState<Statement | null>(null);
  if (page && page !== first && page.items.length === lines.length) setFirst(page);
  const here: Extract<Route, { page: "treasury" }> = { page: "treasury", accountId, ...period };
  const close = () => navigate(here, true);
  const readAgain = () => {
    setVersion(version + 1);
    close();
  };
  if (reversing !== undefined)
    return (
      <ReversalForm
        transferId={reversing}
        line={lines.find(({ transferId }) => transferId === reversing)}
        account={page?.account.name}
        saved={(text) => {
          saved(text);
          readAgain();
        }}
        cancel={close}
        reload={readAgain}
      />
    );
  return (
    <>
      <RouteLink to={{ page: "treasury" }}>Voltar às contas</RouteLink>
      <h2>Extrato{first && <AccountName {...first.account} />}</h2>
      <PeriodFilter
        asked={period}
        page={page}
        refused={list.refusal !== null}
        choose={(chosen) => navigate({ page: "treasury", accountId, ...chosen }, true)}
      />
      {page && first && <Balances page={page} previous={first.previous} />}
      <Lines list={list} reverse={(transferId) => navigate({ ...here, form: "reversal", transferId })} />
      {list.nav}
    </>
  );
}

const AccountName = ({ id, name, active }: Statement["account"]) => (
  <>
    {" de "}
    {/* O nome é dado, e não texto da tela: o retrato das telas não o guarda. */}
    <data value={id}>{name}</data>
    {!active && " (inativa)"}
  </>
);

type FilterProps = {
  asked: Period;
  page: Statement | null;
  refused: boolean;
  choose: (period: Period) => void;
};

/** O período só vale no botão: a data digitada pela metade não é consulta. Sem escolha, os campos dizem o que o servidor usou. */
function PeriodFilter({ asked, page, refused, choose }: Readonly<FilterProps>) {
  const [typed, setTyped] = useState<Period>({});
  const { from = page?.from ?? "", until = page?.until ?? "" } = { ...asked, ...typed };
  return (
    <form
      role="search"
      className="filters"
      // A consulta não é um cadastro por salvar: a pergunta de quem sai não vale para ela.
      onChange={(e) => e.stopPropagation()}
      onSubmit={(e) => {
        e.preventDefault();
        setTyped({});
        choose({ from: from || undefined, until: until || undefined });
      }}
    >
      <label>
        De
        <input
          type="date"
          value={from}
          aria-invalid={refused}
          onChange={(e) => setTyped({ ...typed, from: e.target.value })}
        />
      </label>
      <label>
        Até
        <input
          type="date"
          value={until}
          aria-invalid={refused}
          onChange={(e) => setTyped({ ...typed, until: e.target.value })}
        />
      </label>
      <button type="submit">Mostrar período</button>
    </form>
  );
}

const Balance = ({ name, children }: Readonly<{ name: string; children: ReactNode }>) => (
  <div>
    <dt>{name}</dt>
    <dd>
      <data>{children}</data>
    </dd>
  </div>
);

const Balances = ({ page, previous }: Readonly<{ page: Statement; previous: string }>) => (
  <dl className="details">
    <Balance name="Período">{`${formatDate(page.from)} a ${formatDate(page.until)}`}</Balance>
    <Balance name="Saldo anterior">{money(previous)}</Balance>
    <Balance name="Saldo final">{money(page.closing)}</Balance>
  </dl>
);

type LinesProps = {
  list: ReturnType<typeof usePagedRead<StatementLine, Statement>>;
  reverse: (transferId: string) => void;
};

/** Os movimentos ou, no lugar deles, o que há a dizer. */
function Lines({ list, reverse }: Readonly<LinesProps>) {
  const { items, loading, refusal, reload } = list;
  if (items === "error") return <ReadError message="Extrato indisponível." retry={reload} />;
  const none = items === null || items.length === 0;
  // O período recusado não é um período vazio: o motivo está abaixo.
  const answered = none && !loading && refusal === null;
  return (
    <div>
      {/* Fica na tela também calada: o leitor de tela só anuncia o que muda numa região que já estava lá. */}
      <div role="status" className={answered ? "empty" : undefined}>
        {answered && <p>Nenhum movimento neste período.</p>}
        {none && loading && <p>Consultando o extrato…</p>}
      </div>
      {!none && <LineTable lines={items} loading={loading} reverse={reverse} />}
    </div>
  );
}

type TableProps = { lines: StatementLine[]; loading: boolean; reverse: (transferId: string) => void };

function LineTable({ lines, loading, reverse }: Readonly<TableProps>) {
  const transfers = useTreasuryRights().transfers && lines.some(canReverse);
  return (
    <div className="table-scroll" role="region" aria-label="Movimentos" aria-busy={loading} tabIndex={0}>
      <table>
        <thead>
          <tr>
            <th scope="col">Data</th>
            <th scope="col">Descrição</th>
            <th scope="col" className="amount">
              Valor
            </th>
            <th scope="col" className="amount">
              Saldo
            </th>
            {transfers && <th scope="col">Ações</th>}
          </tr>
        </thead>
        <tbody>
          {lines.map((line) => (
            <tr key={line.id}>
              <td className="nowrap">{formatDate(line.date)}</td>
              <td className="text">{lineText(line)}</td>
              <td className="amount">{signedAmount(line)}</td>
              <td className="amount">{money(line.balance)}</td>
              {transfers && (
                <td>
                  {canReverse(line) && (
                    <button
                      type="button"
                      aria-label={"Estornar " + line.description}
                      onClick={() => reverse(line.transferId)}
                    >
                      Estornar
                    </button>
                  )}
                </td>
              )}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
