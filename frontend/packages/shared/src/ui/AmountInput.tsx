import React from "react";
import { TYPED_PATTERN } from "../domain/decimal";

/** Todo campo em reais. O texto fica como a pessoa escreveu; quem lê o valor é `parseDecimal`, e o que ele não lê é recusado. */
export function AmountInput(props: Readonly<Omit<React.ComponentProps<"input">, "type">>) {
  return (
    <input
      pattern={TYPED_PATTERN}
      title="Use vírgula nos centavos, como 1.234,56"
      {...props}
      type="text"
      inputMode="decimal"
      autoComplete="off"
    />
  );
}
