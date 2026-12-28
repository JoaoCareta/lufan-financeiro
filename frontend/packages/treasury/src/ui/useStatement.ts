import { useState } from "react";
import { usePagedRead } from "@finance/shared/reads/usePagedRead";
import { useApi } from "@finance/shared/session/CompanySession";
import { continuesStatement, type Statement, type StatementLine } from "../domain/treasury";
import { statementPath, type Period } from "../queries";

/** O extrato de uma conta, página por página, e a leitura dele desde o começo quando as páginas não se encaixam mais. */
export function useStatement(accountId: string, period: Period) {
  const path = statementPath(accountId, period);
  const [version, setVersion] = useState(0);
  const list = usePagedRead<StatementLine, Statement>(useApi(), path, version);
  const { items, page } = list;
  const lines = Array.isArray(items) ? items : [];
  // O saldo anterior de uma página seguinte é o do meio da lista: o do período é o da primeira, a única que tem todas as linhas.
  const [first, setFirst] = useState<Statement | null>(null);
  if (page && page !== first && page.items.length === lines.length) setFirst(page);
  /** A página que não continuou as anteriores, e a leitura que ela pediu. */
  const [broken, setBroken] = useState<{ page: Statement; path: string; version: number } | null>(null);
  const readAgain = () => setVersion(version + 1);
  if (page && page !== broken?.page && !continuesStatement(lines, page)) {
    setBroken({ page, path, version: version + 1 });
    readAgain();
  }
  /** Esta leitura recomeçou sozinha: a tela diz por quê. */
  const updated = broken?.path === path && broken.version === version;
  return { list, lines, first, updated, readAgain };
}
