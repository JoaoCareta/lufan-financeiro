import React, { type ReactNode } from "react";

const focus = (element: HTMLDivElement | null) => element?.focus();

/** O resultado do último comando. Recebe o foco, porque o formulário que o pediu costuma sair da tela com o botão. */
export function Feedback({ children, fault = false }: Readonly<{ children: ReactNode; fault?: boolean }>) {
  return (
    <div className="feedback" role={fault ? "alert" : "status"} tabIndex={-1} ref={focus}>
      {children}
    </div>
  );
}
