import { useState } from "react";
import { isMonthly, monthlyPeriod, yearlyPeriod } from "../domain/incomeStatement";

type Props = {
  /** O período da tela: um ano ou um mês. */
  asked: string;
  today: string;
  /** Por que o servidor recusou o período. */
  refusal: string | null;
  choose: (period: string) => void;
};

/** O ano ou o mês do relatório. Só vale no botão: o ano digitado pela metade não é consulta. */
export function PeriodFilter({ asked, today, refusal, choose }: Readonly<Props>) {
  const [typed, setTyped] = useState<{ monthly: boolean; period: string } | null>(null);
  const { monthly, period } = typed ?? { monthly: isMonthly(asked), period: asked };
  const field = {
    required: true,
    value: period,
    "aria-invalid": refusal !== null,
    onChange: (e: React.ChangeEvent<HTMLInputElement>) => setTyped({ monthly, period: e.target.value }),
  };
  return (
    <form
      role="search"
      className="filters"
      // A consulta não é um cadastro por salvar: a pergunta de quem sai não vale para ela.
      onChange={(e) => e.stopPropagation()}
      onSubmit={(e) => {
        e.preventDefault();
        setTyped(null);
        choose(period);
      }}
    >
      <label>
        Ver por
        <select
          value={monthly ? "month" : "year"}
          onChange={(e) =>
            setTyped(
              e.target.value === "month"
                ? { monthly: true, period: monthlyPeriod(period, today) }
                : { monthly: false, period: yearlyPeriod(period) },
            )
          }
        >
          <option value="year">Ano</option>
          <option value="month">Mês</option>
        </select>
      </label>
      {monthly ? (
        // O navegador sem campo de mês o mostra como texto, e o título diz como escrevê-lo.
        <label>
          Mês
          <input type="month" pattern="\d{4}-\d{2}" title="Escreva o mês como 2026-11" {...field} />
        </label>
      ) : (
        <label>
          Ano
          <input type="number" {...field} />
        </label>
      )}
      <button type="submit">Mostrar período</button>
      {refusal !== null && (
        <p role="alert" className="field-refusal">
          {refusal}
        </p>
      )}
    </form>
  );
}
