import { figure } from "@finance/shared/format/money";
import type { Dashboard } from "../domain/dashboard";
import { amountClass, ReportTable } from "./ReportTable";

/** O saldo de cada conta hoje, também o das inativas, que estão no total. */
export const BalanceTable = ({ items, total }: Readonly<NonNullable<Dashboard["balances"]>>) => (
  <ReportTable
    name="Saldo das contas"
    columns={["Conta", "Saldo"]}
    amounts={[total, ...items.map(({ balance }) => balance)]}
  >
    <tbody>
      {items.map(({ account, balance }) => (
        <tr key={account.id}>
          <th scope="row">
            {account.name}
            {!account.active && <small> Inativa</small>}
          </th>
          <td className={amountClass(balance)}>{figure(balance)}</td>
        </tr>
      ))}
      <tr className="report-total">
        <th scope="row">Total</th>
        <td className={amountClass(total)}>{figure(total)}</td>
      </tr>
    </tbody>
  </ReportTable>
);
