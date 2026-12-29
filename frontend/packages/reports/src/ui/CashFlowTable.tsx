import type { ReactNode } from "react";
import { formatDate } from "@finance/shared/format/dates";
import { figure, minorUnits } from "@finance/shared/format/money";
import { flowRows, isPast, openingWithoutOverdue, type CashFlow, type FlowRow, type Period } from "../domain/cashFlow";
import { amountClass, ReportTable } from "./ReportTable";

/** O fluxo dia a dia, do saldo inicial ao do fim do período, que é sempre o que o servidor mandou. */
export function CashFlowTable({ flow, period }: Readonly<{ flow: CashFlow; period: Period }>) {
  const { opening, closing, overduePayable, today } = flow;
  const rows = flowRows(flow);
  return (
    <ReportTable name="Fluxo de caixa dia a dia" amounts={[opening, closing, ...rows.flatMap(valuesOf)]}>
      <thead>
        <tr>
          <th scope="col">Dia</th>
          {["Entradas", "Saídas", "Saldo"].map((name) => (
            <th key={name} scope="col" className="amount">
              {name}
            </th>
          ))}
        </tr>
      </thead>
      <tbody>
        <BalanceRow name="Saldo inicial" balance={opening}>
          {openingWithoutOverdue(flow, period) && <Note amount={overduePayable}>Já descontado o vencido a pagar</Note>}
        </BalanceRow>
        {rows.map((row) => (
          <DayRow key={`${row.date} ${row.forecast}`} row={row} today={today} />
        ))}
        <BalanceRow name={isPast(flow, period) ? "Saldo final" : "Saldo previsto"} balance={closing} />
      </tbody>
    </ReportTable>
  );
}

const valuesOf = ({ inflow, outflow, balance }: FlowRow) => [inflow, outflow, balance];

/** O que explica um saldo que as entradas e as saídas não explicam. */
const Note = ({ amount, children }: Readonly<{ amount: string; children: string }>) => (
  <small className="report-note">
    {children}: <data value={amount}>{figure(amount)}</data>
  </small>
);

/** Um dia ou o vencido a pagar. O saldo inicial de uma conta aberta no dia não é entrada: vem dito à parte. */
const DayRow = ({ row, today }: Readonly<{ row: FlowRow; today: string }>) => (
  <tr>
    <th scope="row">
      {row.date === null ? (
        "Vencido a pagar"
      ) : (
        <time dateTime={row.date}>{formatDate(row.date) + (row.date === today ? ", hoje" : "")}</time>
      )}{" "}
      <small>{row.forecast ? "Previsto" : "Realizado"}</small>
      {minorUnits(row.opened) !== 0n && <Note amount={row.opened}>Saldo inicial de contas novas</Note>}
    </th>
    {valuesOf(row).map((amount, at) => (
      <td key={at} className={amountClass(amount)}>
        {figure(amount)}
      </td>
    ))}
  </tr>
);

type BalanceProps = { name: string; balance: string; children?: ReactNode };

/** Uma linha só de saldo, sem entrada nem saída. */
const BalanceRow = ({ name, balance, children }: Readonly<BalanceProps>) => (
  <tr className="report-total">
    <th scope="row">
      {name}
      {children}
    </th>
    <td />
    <td />
    <td className={amountClass(balance)}>{figure(balance)}</td>
  </tr>
);
