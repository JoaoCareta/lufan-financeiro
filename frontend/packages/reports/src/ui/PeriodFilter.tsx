import { useState } from "react";
import { isMonthly, monthlyPeriod, yearlyPeriod } from "../domain/incomeStatement";
import { FilterForm, MonthField } from "./FilterForm";

type Props = {
  /** O período da tela: um ano ou um mês. */
  asked: string;
  today: string;
  /** Por que o servidor recusou o período. */
  refusal: string | null;
  choose: (period: string) => void;
};

/** O ano ou o mês do relatório. */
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
    <FilterForm
      button="Mostrar período"
      refusal={refusal}
      choose={() => {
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
        <MonthField {...field} />
      ) : (
        <label>
          Ano
          <input type="number" {...field} />
        </label>
      )}
    </FilterForm>
  );
}
