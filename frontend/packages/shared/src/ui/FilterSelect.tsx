import React from "react";

type Props = {
  label: string;
  options: readonly { value: string; label: string }[];
  value: string;
  choose: (value: string) => void;
  /** A opção que não filtra. */
  all?: string;
};

/** Um filtro de lista, em que o valor em branco não filtra. */
export function FilterSelect({ label, options, value, choose, all = "Todos" }: Readonly<Props>) {
  return (
    <label>
      {label}
      <select value={value} onChange={(e) => choose(e.target.value)}>
        <option value="">{all}</option>
        {options.map((o) => (
          <option key={o.value} value={o.value}>
            {o.label}
          </option>
        ))}
      </select>
    </label>
  );
}
