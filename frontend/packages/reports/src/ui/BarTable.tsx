import type { CSSProperties } from "react";
import { figure } from "@finance/shared/format/money";
import type { Scale } from "@finance/shared/format/scale";
import type { NamedAmount } from "../domain/dashboard";
import { Bar, type BarKind } from "./Bar";
import { amountClass, ReportTable } from "./ReportTable";

type Props = {
  name: string;
  /** O que cada linha é: `Grupo`, `Cliente`. */
  column: string;
  rows: NamedAmount[];
  kind: BarKind;
  scale: Scale;
};

/** Uma lista de valores, do maior para o menor, com a barra de cada um embaixo do nome. */
export const BarTable = ({ name, column, rows, kind, scale }: Readonly<Props>) => (
  <ReportTable name={name} columns={[column, "Valor"]} amounts={rows.map(({ amount }) => amount)}>
    <tbody>
      {rows.map(({ name, amount }, at) => (
        <tr key={at}>
          <th scope="row">
            {name}
            <span
              aria-hidden="true"
              className="chart-track"
              style={{ "--zero": scale.place("0.00").from } as CSSProperties}
            >
              <Bar kind={kind} scale={scale} amount={amount} />
            </span>
          </th>
          <td className={amountClass(amount)}>{figure(amount)}</td>
        </tr>
      ))}
    </tbody>
  </ReportTable>
);
