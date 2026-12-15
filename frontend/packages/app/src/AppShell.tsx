import React, { type ReactNode, useState } from "react";
import type { Company } from "@finance/shared/session/CompanySession";
import { CompanyWorkspace, AppHeader } from "./CompanyWorkspace";
import { useRoute } from "./navigation";
import { UnsavedDialog, useUnsavedEdits } from "./ReloadGuard";
import { useAccountContext, type Context } from "./useAccountContext";

type Picker = { context: Context; selected: string; choose: (id: string) => void };

function CompanyPicker({ context, selected, choose }: Readonly<Picker>) {
  return (
    <label className="company-picker">
      Trocar empresa{" "}
      <select value={selected} onChange={(e) => choose(e.target.value)}>
        <option value="" disabled>
          Escolha uma empresa
        </option>
        {context.companies.map((c) => (
          <option key={c.id} value={c.id}>
            {c.name}
          </option>
        ))}
      </select>
    </label>
  );
}

function SignOutIcon() {
  return (
    <svg
      aria-hidden="true"
      focusable="false"
      width="16"
      height="16"
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth="1.75"
      strokeLinecap="round"
      strokeLinejoin="round"
    >
      <path d="M10 4H5v16h5M9 12h12m-5-5 5 5-5 5" />
    </svg>
  );
}

/** Grupo da empresa escolhida (ou da primeira), a empresa e o botão Sair na mesma faixa. */
function Controls({
  context,
  company,
  picker,
  logout,
}: Readonly<{
  context: Context | null;
  company?: Company;
  picker: ReactNode;
  logout: () => void;
}>) {
  const groupName = (company ?? context?.companies[0])?.groupName;
  return (
    <div className="app-controls">
      {groupName !== undefined && (
        <div className="app-context">
          <dl>
            <div>
              <dt>Grupo</dt>
              <dd>{groupName}</dd>
            </div>
            {company && !picker && (
              <div>
                <dt>Empresa</dt>
                <dd>{company.name}</dd>
              </div>
            )}
          </dl>
          {company && picker}
        </div>
      )}
      <button type="button" onClick={logout}>
        <SignOutIcon />
        Sair
      </button>
    </div>
  );
}

function statusText(message: string, context: Context | null): string {
  if (message) return message;
  if (!context) return "Carregando…";
  return context.companies.length ? "Escolha uma empresa" : "Nenhuma empresa liberada";
}

export function AppShell({ token, logout }: Readonly<{ token: () => Promise<string>; logout: () => void }>) {
  const { api, context, selected, choose, message } = useAccountContext(token);
  const { route, navigate, replace } = useRoute();
  const company = context?.companies.find((c) => c.id === selected);
  const edits = useUnsavedEdits();
  /** A empresa escolhida com algo não salvo na tela, à espera da confirmação. */
  const [asking, setAsking] = useState("");
  function change(id: string) {
    edits.forget();
    choose(id);
    navigate({ page: "parties" });
  }
  const picker = context && context.companies.length > 1 && (
    <CompanyPicker
      context={context}
      selected={selected}
      choose={(id) => (edits.pending() ? setAsking(id) : change(id))}
    />
  );
  const controls = <Controls context={context} company={company} picker={picker} logout={logout} />;
  if (context && company) {
    return (
      <>
        {asking && <UnsavedDialog leaving proceed={() => change(asking)} close={() => setAsking("")} />}
        <CompanyWorkspace
          // Uma permissão alterada remonta a empresa: descarta dados, detalhes e rascunhos, mas mantém a rota.
          key={context.accountId + "/" + company.id + "/" + JSON.stringify(company.actions)}
          session={{ company, accountId: context.accountId, api, navigate }}
          route={route}
          redirect={replace}
          edits={edits}
          controls={controls}
        />
      </>
    );
  }
  return (
    <>
      <AppHeader controls={controls} />
      <main className="workspace-content">
        <h1 key={message || (context ? "ready" : "loading")} className="workspace-status">
          {statusText(message, context)}
        </h1>
        {picker}
        {context?.companies.length === 0 && <p>Fale com o administrador para solicitar acesso.</p>}
      </main>
    </>
  );
}
