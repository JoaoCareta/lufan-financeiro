import { useId, useLayoutEffect, useRef, type ReactNode } from "react";
import { formatMonth } from "@finance/shared/format/dates";
import { figure, minorUnits } from "@finance/shared/format/money";
import "./reports.css";

type Props = {
  name: string;
  /** Os títulos das colunas: a do nome da linha e as de valor. Um mês vem como `2026-11`. */
  columns: [string, ...string[]];
  /** Todo valor que a tabela pode mostrar: o mais comprido dá a largura de todas as colunas. */
  amounts: string[];
  children: ReactNode;
};

/** A tabela de um relatório, com a moeda dita uma vez, em cima, e o nome de cada linha fixo enquanto as colunas rolam. */
export function ReportTable({ name, columns, amounts, children }: Readonly<Props>) {
  const unit = useId();
  const [first, ...others] = columns;
  const texts = new Set([...others.map(formatMonth), ...amounts.map(figure)]);
  return (
    <div className="report-box">
      <p id={unit}>Valores em reais</p>
      <div className="table-scroll" role="region" aria-label={name} tabIndex={0}>
        <table className="report-table" aria-describedby={unit}>
          <thead>
            <tr>
              <th scope="col">{first}</th>
              {others.map((column) => (
                <th key={column} scope="col" className="amount">
                  {/^\d/.test(column) ? <time dateTime={column}>{formatMonth(column)}</time> : column}
                </th>
              ))}
            </tr>
          </thead>
          {children}
        </table>
      </div>
      <Ruler texts={[...texts]} />
    </div>
  );
}

/**
 * Os textos das colunas, um por linha e invisíveis, com a letra da tabela: a largura deles é a do mais comprido, na fonte que o
 * navegador usou. Ela muda quando a fonte chega ou quando a pessoa aumenta a letra, e a tabela acompanha.
 */
function Ruler({ texts }: Readonly<{ texts: string[] }>) {
  const ruler = useRef<HTMLSpanElement>(null);
  useLayoutEffect(() => {
    const observer = new ResizeObserver(([{ target }]) =>
      target.parentElement?.style.setProperty("--widest", target.getBoundingClientRect().width + "px"),
    );
    if (ruler.current) observer.observe(ruler.current);
    return () => observer.disconnect();
  }, []);
  return <span ref={ruler} aria-hidden="true" className="report-ruler" data-texts={texts.join("\n")} />;
}

/** O zero recua, e o negativo tem cor, além do sinal. */
export function amountClass(amount: string) {
  const units = minorUnits(amount);
  if (units === 0n) return "amount report-zero";
  return units < 0n ? "amount report-negative" : "amount";
}
