import { useId, type CSSProperties, type ReactNode } from "react";
import { figure, minorUnits } from "@finance/shared/format/money";
import "./reports.css";

/** Quanto ocupa cada caractere de um valor em negrito, na medida `ch`, a do algarismo comum. O ponto, a vírgula e o sinal são estreitos. */
const DIGIT = 1.1;
const SEPARATOR = 0.55;

const widthOf = (text: string) => {
  const digits = text.replace(/\D/g, "").length;
  return digits * DIGIT + (text.length - digits) * SEPARATOR;
};

type Props = {
  name: string;
  /** Todo valor que a tabela pode mostrar: o mais comprido dá a largura de todas as colunas. */
  amounts: string[];
  children: ReactNode;
};

/** A tabela de um relatório, com a moeda dita uma vez, em cima, e o nome de cada linha fixo enquanto as colunas rolam. */
export function ReportTable({ name, amounts, children }: Readonly<Props>) {
  const unit = useId();
  const widest = Math.max(...amounts.map((amount) => widthOf(figure(amount))));
  return (
    <div className="report-box" style={{ "--widest": widest } as CSSProperties}>
      <p id={unit}>Valores em reais</p>
      <div className="table-scroll" role="region" aria-label={name} tabIndex={0}>
        <table className="report-table" aria-describedby={unit}>
          {children}
        </table>
      </div>
    </div>
  );
}

/** O zero recua, e o negativo tem cor, além do sinal. */
export function amountClass(amount: string) {
  const units = minorUnits(amount);
  if (units === 0n) return "amount report-zero";
  return units < 0n ? "amount report-negative" : "amount";
}
