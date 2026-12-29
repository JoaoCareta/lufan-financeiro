import React, { useState, type ReactNode } from "react";
import type { Company } from "@finance/shared/session/CompanySession";
import { CompanyWorkspace, AppHeader, type CompanyNotice } from "./CompanyWorkspace";
import { useRoute } from "./navigation";
import { LOADING, Notice, OFFLINE, type NoticeText } from "./Notice";
import type { Ask } from "./ReloadGuard";
import { useAccountContext, type Context, type Fault } from "./useAccountContext";

type Picker = { context: Context; selected: string; choose: (id: string) => void };

function CompanyPicker({ context, selected, choose }: Readonly<Picker>) {
  return (
    <label className="company-picker">
      Empresa{" "}
      <select value={selected} onChange={(e) => choose(e.target.value)}>
        <option value="" disabled>
          Selecione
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

const ASK_ACCESS = "Fale com o administrador para solicitar acesso.";
const faults: Record<Fault, NoticeText> = {
  offline: OFFLINE,
  signedOut: { title: "Sua sessão terminou", hint: "Entre novamente para continuar.", again: "Entrar novamente" },
  denied: { title: "Acesso negado", hint: "Sua conta não tem acesso ao Financeiro. " + ASK_ACCESS },
};

/** O que a página diz enquanto nenhuma empresa está aberta. */
function noticeOf(fault: Fault | null, context: Context | null): NoticeText {
  if (fault) return faults[fault];
  if (!context) return LOADING;
  return context.companies.length
    ? { title: "Escolha uma empresa" }
    : { title: "Nenhuma empresa liberada", hint: ASK_ACCESS };
}

/** Sem empresa aberta não há o que perder: sai sem perguntar. */
const leaveNow: Ask = (proceed) => proceed();

export function AppShell({ token, logout }: Readonly<{ token: () => Promise<string>; logout: () => void }>) {
  const { api, context, selected, choose, fault } = useAccountContext(token);
  const { route, navigate, replace } = useRoute();
  const [companyNotice, setCompanyNotice] = useState<CompanyNotice | null>(null);
  const company = context?.companies.find((c) => c.id === selected);
  function change(id: string) {
    choose(id);
    // Quem não abre o painel cai na primeira tela liberada.
    navigate({ page: "dashboard" });
  }
  const picker = (ask: Ask) =>
    context &&
    context.companies.length > 1 && (
      <CompanyPicker context={context} selected={selected} choose={(id) => ask(() => change(id))} />
    );
  const controls = (ask: Ask) => (
    <Controls context={context} company={company} picker={picker(ask)} logout={() => ask(logout)} />
  );
  if (context && company) {
    return (
      <CompanyWorkspace
        // Uma permissão alterada remonta a empresa: descarta dados, detalhes e rascunhos, mas mantém a rota e o aviso.
        key={context.accountId + "/" + company.id + "/" + JSON.stringify(company.actions)}
        session={{ company, accountId: context.accountId, api, navigate }}
        route={route}
        redirect={replace}
        controls={controls}
        notice={companyNotice}
        setNotice={setCompanyNotice}
      />
    );
  }
  const notice = noticeOf(fault, context);
  return (
    <>
      <AppHeader controls={controls(leaveNow)} />
      <main className="workspace-content">
        <Notice key={notice.title} {...notice} />
        {picker(leaveNow)}
      </main>
    </>
  );
}
