import type { CSSProperties } from "react";
import { formatMonth } from "@finance/shared/format/dates";
import { money } from "@finance/shared/format/money";
import { scaleOf } from "@finance/shared/format/scale";
import type { DashboardMonth } from "../domain/dashboard";
import { Bar } from "./Bar";

/** `2026-12` como cabe embaixo das barras, também no celular: `12`. */
const monthNumber = (month: string) => month.split("-")[1];

/** O recebido e o pago de cada mês, lado a lado e na mesma escala. O mês sob o mouse diz os três valores dele. */
export function EvolutionChart({ evolution }: Readonly<{ evolution: DashboardMonth[] }>) {
  const scale = scaleOf(evolution.flatMap(({ received, paid }) => [received, paid]));
  return (
    <figure className="chart">
      <figcaption>
        <span className="chart-key chart-received">Recebido</span>
        <span className="chart-key chart-paid">Pago</span>
      </figcaption>
      <div
        role="img"
        aria-label="Gráfico do recebido e do pago em cada mês, com os mesmos números da tabela"
        className="chart-plot"
      >
        {scale.marks.map(({ label, at }) => (
          <data key={at} value={label} className="chart-mark" style={{ "--from": at } as CSSProperties}>
            {label}
          </data>
        ))}
        {evolution.map(({ month, received, paid, result }) => (
          <div
            key={month}
            className="chart-month"
            title={`${formatMonth(month)}: recebido ${money(received)}, pago ${money(paid)}, resultado ${money(result)}`}
          >
            <Bar kind="received" scale={scale} amount={received} />
            <Bar kind="paid" scale={scale} amount={paid} />
            <time dateTime={month}>{monthNumber(month)}</time>
          </div>
        ))}
      </div>
    </figure>
  );
}
