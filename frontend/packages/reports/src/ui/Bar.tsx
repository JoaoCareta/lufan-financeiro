import type { CSSProperties } from "react";
import type { Scale } from "@finance/shared/format/scale";

/** O recebido e o pago têm a mesma cor e a mesma textura em todo gráfico. */
export type BarKind = "received" | "paid";
const looks: Record<BarKind, string> = { received: "chart-bar chart-received", paid: "chart-bar chart-paid" };

/** A barra de um valor, do zero para o lado do sinal. O CSS do gráfico diz se ela sobe ou se corre de lado. */
export function Bar({ kind, scale, amount }: Readonly<{ kind: BarKind; scale: Scale; amount: string }>) {
  const { from, size } = scale.place(amount);
  return (
    <span
      className={looks[kind] + (amount.startsWith("-") ? " chart-below" : "")}
      style={{ "--from": from, "--size": size } as CSSProperties}
    />
  );
}
