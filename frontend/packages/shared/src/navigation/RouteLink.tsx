import React, { type ReactNode } from "react";
import { useCompanySession } from "../session/CompanySession";
import { toSearch, type Route } from "./routes";

/** O link de uma tela: troca de tela sem recarregar a página e, com a tecla que abre outra aba, é um link comum. */
export function RouteLink({ to, children }: Readonly<{ to: Route; children: ReactNode }>) {
  const { navigate } = useCompanySession();
  return (
    <a
      href={toSearch(to)}
      onClick={(e) => {
        if (e.ctrlKey || e.metaKey || e.shiftKey) return;
        e.preventDefault();
        navigate(to);
      }}
    >
      {children}
    </a>
  );
}
