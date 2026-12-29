import { regimeOptions, type Regime } from "../domain/incomeStatement";

type Props = { regime: Regime; choose: (regime: Regime) => void };

/** Os dois regimes por extenso, com o escolhido marcado. */
export const RegimeSwitch = ({ regime, choose }: Readonly<Props>) => (
  <div className="row" role="group" aria-label="Regime">
    {regimeOptions.map(({ value, label }) => (
      <button key={value} type="button" aria-pressed={value === regime} onClick={() => choose(value)}>
        {label}
      </button>
    ))}
  </div>
);
