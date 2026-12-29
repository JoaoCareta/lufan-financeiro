import { Fragment, type ReactNode } from "react";
import { formatMonth } from "@finance/shared/format/dates";
import { minorUnits, money } from "@finance/shared/format/money";
import {
  regimeTexts,
  type IncomeStatement,
  type StatementGroup,
  type StatementSection,
} from "../domain/incomeStatement";
import "./reports.css";

type Groups = { opened: string[]; setOpened: (opened: string[]) => void };

/** As receitas, as despesas e o resultado de cada mês. O total de cada parte vem na linha dela, acima do que a compõe. */
export function IncomeStatementTable({ statement, ...groups }: Readonly<{ statement: IncomeStatement } & Groups>) {
  const { regime, months, revenues, expenses, result, total } = statement;
  return (
    <div className="table-scroll" role="region" aria-label={regimeTexts[regime].title} tabIndex={0}>
      <table className="report-table">
        <thead>
          <tr>
            <th scope="col">Conta</th>
            {months.map((month) => (
              <th key={month} scope="col" className="amount">
                <time dateTime={month}>{formatMonth(month)}</time>
              </th>
            ))}
            {months.length > 1 && (
              <th scope="col" className="amount">
                Total
              </th>
            )}
          </tr>
        </thead>
        <SectionRows name="Receitas" section={revenues} {...groups} />
        <SectionRows name="Despesas" section={expenses} {...groups} />
        <tbody>
          <Row kind="report-total" name="Resultado" amounts={result} total={total} />
        </tbody>
      </table>
    </div>
  );
}

function SectionRows({
  name,
  section,
  opened,
  setOpened,
}: Readonly<{ name: string; section: StatementSection } & Groups>) {
  return (
    <tbody>
      <Row kind="report-total" name={name} amounts={section.totals} total={section.total} />
      {section.groups.map((group) => {
        // Uma receita e uma despesa podem ter grupos com o mesmo nome.
        const key = name + "/" + group.name;
        const open = opened.includes(key);
        const toggle = () => setOpened(open ? opened.filter((other) => other !== key) : [...opened, key]);
        return <GroupRows key={key} group={group} open={open} toggle={toggle} />;
      })}
      {section.financial.map((line) => (
        <Row key={line.name} name={line.name} amounts={line.amounts} total={line.total} />
      ))}
    </tbody>
  );
}

type GroupProps = { group: StatementGroup; open: boolean; toggle: () => void };

/** A linha do grupo e, com ele aberto, as das contas dele. */
const GroupRows = ({ group, open, toggle }: Readonly<GroupProps>) => (
  <Fragment>
    <Row
      name={
        <button type="button" className="report-group" aria-expanded={open} onClick={toggle}>
          {group.name}
        </button>
      }
      amounts={group.totals}
      total={group.total}
    />
    {open &&
      group.accounts.map(({ code, name, amounts, total }, at) => (
        <Row
          key={at}
          kind="report-account"
          name={code === null ? name : code + " " + name}
          amounts={amounts}
          total={total}
        />
      ))}
  </Fragment>
);

type RowProps = { kind?: "report-total" | "report-account"; name: ReactNode; amounts: string[]; total: string };

function amountClass(amount: string) {
  const units = minorUnits(amount);
  if (units === 0n) return "amount report-zero";
  return units < 0n ? "amount report-negative" : "amount";
}

/** O valor de cada mês e, quando há mais de um, o total do período. */
const Row = ({ kind, name, amounts, total }: Readonly<RowProps>) => (
  <tr className={kind}>
    <th scope="row">{name}</th>
    {(amounts.length > 1 ? [...amounts, total] : amounts).map((amount, at) => (
      <td key={at} className={amountClass(amount)}>
        {money(amount)}
      </td>
    ))}
  </tr>
);
