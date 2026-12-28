import { useState } from "react";
import { usePagedRead } from "@finance/shared/reads/usePagedRead";
import { useApi } from "@finance/shared/session/CompanySession";
import { continuesStatement, type Statement, type StatementLine } from "../domain/treasury";
import { statementPath, type Period } from "../queries";

/** O extrato de uma conta, página por página: quando uma não continua a conta das anteriores, ele recomeça da primeira. */
export function useStatement(accountId: string, period: Period) {
  const [version, setVersion] = useState(0);
  const list = usePagedRead<StatementLine, Statement>(
    useApi(),
    statementPath(accountId, period),
    version,
    continuesStatement,
  );
  const { items, page } = list;
  const lines = Array.isArray(items) ? items : [];
  // O saldo anterior de uma página seguinte é o do meio da lista: o do período é o da primeira, a única que tem todas as linhas.
  const [first, setFirst] = useState<Statement | null>(null);
  if (page && page !== first && page.items.length === lines.length) setFirst(page);
  return { list, lines, first, readAgain: () => setVersion(version + 1) };
}
