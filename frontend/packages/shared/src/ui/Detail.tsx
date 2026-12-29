import React, { type ReactNode } from "react";

/** Um dado de um registro, dentro de um `<dl className="details">`. */
export function Detail({ name, children }: Readonly<{ name: string; children: ReactNode }>) {
  return (
    <div>
      <dt>{name}</dt>
      <dd>{children ?? "Não informado"}</dd>
    </div>
  );
}
