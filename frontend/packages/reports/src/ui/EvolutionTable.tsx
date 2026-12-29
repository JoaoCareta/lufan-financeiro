import { formatMonth } from "@finance/shared/format/dates";
import { figure } from "@finance/shared/format/money";
import type { DashboardMonth } from "../domain/dashboard";
import { amountClass, ReportTable } from "./ReportTable";

const valuesOf = ({ received, paid, result }: DashboardMonth) => [received, paid, result];

/** Os números do gráfico dos meses, com o resultado de cada um. */
export const EvolutionTable = ({ evolution }: Readonly<{ evolution: DashboardMonth[] }>) => (
  <ReportTable
    name="Recebido e pago em cada mês"
    columns={["Mês", "Recebido", "Pago", "Resultado"]}
    amounts={evolution.flatMap(valuesOf)}
  >
    <tbody>
      {evolution.map((line) => (
        <tr key={line.month}>
          <th scope="row">
            <time dateTime={line.month}>{formatMonth(line.month)}</time>
          </th>
          {valuesOf(line).map((amount, at) => (
            <td key={at} className={amountClass(amount)}>
              {figure(amount)}
            </td>
          ))}
        </tr>
      ))}
    </tbody>
  </ReportTable>
);
