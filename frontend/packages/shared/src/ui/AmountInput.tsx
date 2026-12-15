import React from "react";
import { moneyText } from "../format/money";

/** Todo campo em reais: troca ponto por vírgula e corta além de duas casas enquanto a pessoa digita. */
export function AmountInput(
  props: Readonly<Omit<React.InputHTMLAttributes<HTMLInputElement>, "type" | "onChange" | "value">>,
) {
  return (
    <input
      pattern="\d+(,\d{1,2})?"
      title="Use até duas casas decimais, com vírgula"
      {...props}
      type="text"
      inputMode="decimal"
      autoComplete="off"
      onChange={(e) => {
        e.target.value = moneyText(e.target.value);
      }}
    />
  );
}
