import React, { createContext, useCallback, useContext, useState, type ReactNode } from "react";
import { StatusLine } from "./StatusLine";

const Reported = createContext<(message: string) => void>(() => undefined);

/** Cada formulário também entrega a sua mensagem à área em volta dele, quando há uma ([EntryArea]). */
export const useAreaReport = () => useContext(Reported);

/**
 * Formulários que saem da tela quando a última ação não deixa nada a fazer. Enquanto `open` valer, a área desenha os
 * formulários; depois, a mensagem da última ação fica no lugar deles. Ao reabrir, a área começa sem mensagem.
 */
export function EntryArea({ open, children }: Readonly<{ open: boolean; children: ReactNode }>) {
  const [last, setLast] = useState({ open, message: "" });
  const report = useCallback((message: string) => setLast({ open, message }), [open]);
  if (last.open !== open) setLast({ open, message: open ? "" : last.message });
  if (open) return <Reported.Provider value={report}>{children}</Reported.Provider>;
  return last.message ? <StatusLine>{last.message}</StatusLine> : null;
}
