import { useState } from "react";
import { formatDateTime } from "@finance/shared/format/dates";
import { useRead } from "@finance/shared/reads/useRead";
import { useApi, useCompanySession, useTimeZone } from "@finance/shared/session/CompanySession";
import { ReadError } from "@finance/shared/ui/ReadError";
import { administrationPaths, type AuditPage } from "../api";
import type { Directory } from "../domain/administration";
import { historyLabel, historyReason, historyResult, historyTarget, type HistoryNames } from "../domain/history";

/** Histórico de acessos e operações da empresa, 50 linhas por página, da mais recente para a mais antiga. */
export function AccessHistory({ back, directory }: Readonly<{ back: () => void; directory: Directory }>) {
  const api = useApi();
  const company = useCompanySession().company.id;
  const [cursors, setCursors] = useState<number[]>([]);
  const { value, reload } = useRead<AuditPage>(api, administrationPaths.history(cursors.at(-1)));
  const page = value === "error" ? null : value;
  const next = page?.next ?? null;
  return (
    <>
      <div className="ua-heading">
        <div>
          <h2>Histórico de acessos</h2>
          <p>Quem fez o quê nesta empresa, inclusive as tentativas negadas. O histórico não pode ser alterado.</p>
        </div>
        <div className="ua-tools">
          <button type="button" onClick={back}>
            Voltar às pessoas
          </button>
        </div>
      </div>
      {value === "error" && <ReadError message="Histórico indisponível." retry={reload} />}
      {value === null && <output>Consultando o histórico…</output>}
      {page && <HistoryTable page={page} names={{ ...directory, company, cited: page.names }} />}
      <div className="ua-tools">
        {cursors.length > 0 && (
          <button type="button" onClick={() => setCursors(cursors.slice(0, -1))}>
            Mais recentes
          </button>
        )}
        {next !== null && (
          <button type="button" onClick={() => setCursors([...cursors, next])}>
            Mais antigos
          </button>
        )}
      </div>
    </>
  );
}

function HistoryTable({ page, names }: Readonly<{ page: AuditPage; names: HistoryNames }>) {
  const zone = useTimeZone();
  if (page.entries.length === 0)
    return <p className="empty">Nenhum registro ainda. As mudanças de acesso e as tentativas negadas aparecem aqui.</p>;
  return (
    <div className="table-scroll" role="region" aria-label="Histórico de acessos" tabIndex={0}>
      <table>
        <thead>
          <tr>
            <th>Quando</th>
            <th>Quem</th>
            <th>O quê</th>
            <th>Alvo</th>
            <th>Resultado</th>
            <th>Motivo</th>
            <th>IP</th>
          </tr>
        </thead>
        <tbody>
          {page.entries.map((entry) => (
            <tr key={entry.id} className={entry.result === "denied" ? "ua-denied" : undefined}>
              <td>
                {formatDateTime(entry.at, zone, true)}
                {entry.lastAt && <small> até {formatDateTime(entry.lastAt, zone, true)}</small>}
              </td>
              <td>{entry.actorName ?? "Conta desconhecida"}</td>
              <td>{historyLabel(entry.action, names.modules)}</td>
              <td>
                <small>{historyTarget(entry.target, names)}</small>
              </td>
              <td>{historyResult(entry.result, entry.occurrences)}</td>
              <td>{historyReason(entry.reason, names)}</td>
              <td>{entry.ip ?? "—"}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
