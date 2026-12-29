import { useRef, type ReactNode } from "react";
import type { useRead } from "@finance/shared/reads/useRead";
import { ReadError } from "@finance/shared/ui/ReadError";

type Props<T> = {
  read: ReturnType<typeof useRead<T>>;
  /** O que a tela diz enquanto lê, quando a leitura falha e, num relatório sem nada, o que falta nele. */
  says: { reading: string; failed: string; empty: (report: T) => string | null };
  filters: ReactNode;
  heading: (report: T) => ReactNode;
  children: (report: T) => ReactNode;
};

/** Um relatório: os filtros em cima e, embaixo deles, o que o servidor respondeu ou por que não respondeu. */
export function ReportPage<T>({ read, says, filters, heading, children }: Readonly<Props<T>>) {
  const { value, refusal, reload } = read;
  const page = useRef<HTMLDivElement>(null);
  /** O botão que lê de novo sai da tela com o foco: ele espera aqui, onde o relatório vai aparecer. */
  const retry = () => {
    reload();
    page.current?.focus();
  };
  const report = value === "error" ? null : value;
  const empty = report && says.empty(report);
  return (
    <div className="stack" tabIndex={-1} ref={page}>
      {filters}
      {value === "error" && refusal === null && <ReadError message={says.failed} retry={retry} />}
      {report && heading(report)}
      {/* Fica na tela também calada: o leitor de tela só anuncia o que muda numa região que já estava lá. */}
      <div role="status" className={empty ? "empty" : undefined}>
        {value === null && <p>{says.reading}</p>}
        {empty && <p>{empty}</p>}
      </div>
      {report && children(report)}
    </div>
  );
}
