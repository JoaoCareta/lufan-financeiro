import { useRef, useState } from "react";
import { RouteLink } from "@finance/shared/navigation/RouteLink";
import type { Route } from "@finance/shared/navigation/routes";
import { useRead } from "@finance/shared/reads/useRead";
import { useApi, useCompanySession } from "@finance/shared/session/CompanySession";
import { Feedback } from "@finance/shared/ui/Feedback";
import { ReadError } from "@finance/shared/ui/ReadError";
import type { FinancialAccount, FinancialAccounts } from "../domain/treasury";
import { FINANCIAL_ACCOUNTS_PATH } from "../queries";
import { AccountForm } from "./AccountForm";
import { AccountList } from "./AccountList";
import { StatementView } from "./StatementView";
import { TransferForm } from "./TransferForm";
import { useTreasuryRights } from "./useTreasuryRights";

type TreasuryRoute = Extract<Route, { page: "treasury" }>;

/** O que a pessoa pode abrir do endereço pedido: sem a permissão do formulário, a consulta; sem a dos saldos, só a lista. */
function useAllowed({ form, accountId, ...route }: TreasuryRoute) {
  const { balances, writes, transfers } = useTreasuryRights();
  const allowed = { account: writes, transfer: transfers, reversal: transfers };
  return { ...route, form: form && allowed[form] ? form : undefined, accountId: balances ? accountId : undefined };
}

/** A tesouraria: as contas com os saldos, o extrato de uma e os formulários, cada um no próprio endereço. */
export function TreasuryScreen({ route }: Readonly<{ route: TreasuryRoute }>) {
  const { navigate } = useCompanySession();
  const { form, accountId, transferId, from, until } = useAllowed(route);
  // Aqui, e não na lista: quem volta de um extrato ou de um formulário a encontra como a deixou.
  const [inactive, setInactive] = useState(false);
  const [notice, setNotice] = useState<{ text: string; accountId?: string } | null>(null);
  // O aviso é da tela em que o comando terminou: sair dela o apaga, e começar outro comando também.
  if (notice && (form || notice.accountId !== accountId)) setNotice(null);
  const statement = accountId !== undefined && form !== "account" && form !== "transfer";
  const close = () => navigate({ page: "treasury" }, true);
  return (
    <div className="stack" onSubmit={() => setNotice(null)}>
      {notice && <Feedback>{notice.text}</Feedback>}
      {statement ? (
        <StatementView
          key={accountId}
          accountId={accountId}
          period={{ from, until }}
          reversing={form === "reversal" ? transferId : undefined}
          saved={(text) => setNotice({ text, accountId })}
        />
      ) : (
        <AccountsPage
          // Cada tela lê os saldos de agora.
          key={`${form}/${accountId}`}
          form={form}
          id={accountId}
          inactive={inactive}
          setInactive={setInactive}
          saved={(text) => setNotice({ text })}
          close={close}
        />
      )}
    </div>
  );
}

type PageProps = {
  form: TreasuryRoute["form"];
  id?: string;
  inactive: boolean;
  setInactive: (inactive: boolean) => void;
  saved: (text: string) => void;
  close: () => void;
};

/** A lista das contas ou o formulário aberto, que começa com o que ela traz. */
function AccountsPage({ form, id, inactive, setInactive, saved, close }: Readonly<PageProps>) {
  const read = useRead<FinancialAccounts>(useApi(), FINANCIAL_ACCOUNTS_PATH);
  const { value } = read;
  const page = useRef<HTMLDivElement>(null);
  /** O botão que lê de novo sai da tela com o foco: ele espera aqui, onde as contas vão aparecer. */
  const reload = () => {
    read.reload();
    page.current?.focus();
  };
  const accounts = value === "error" ? null : value;
  return (
    <div className="stack" tabIndex={-1} ref={page}>
      {value === "error" && <ReadError message="Contas indisponíveis." retry={reload} />}
      {accounts && !form && (
        <AccountList
          accounts={accounts}
          inactive={inactive}
          setInactive={setInactive}
          saved={(text) => {
            saved(text);
            read.refresh();
          }}
          reload={reload}
        />
      )}
      {accounts && form && (
        <AccountsForm
          form={form}
          id={id}
          accounts={accounts.items}
          saved={(text) => {
            saved(text);
            close();
          }}
          cancel={close}
          reload={reload}
        />
      )}
      <AccountsStatus reading={value === null} none={accounts?.items.length === 0 && !form} />
    </div>
  );
}

/** Fica na tela também calada: o leitor de tela só anuncia o que muda numa região que já estava lá. */
function AccountsStatus({ reading, none }: Readonly<{ reading: boolean; none: boolean }>) {
  const { writes } = useTreasuryRights();
  return (
    <div role="status" className={none ? "empty" : undefined}>
      {reading && <p>Consultando as contas…</p>}
      {none && <p>Nenhuma conta cadastrada.{writes && " Use “Cadastrar conta” para criar a primeira."}</p>}
    </div>
  );
}

type FormProps = {
  form: TreasuryRoute["form"];
  id?: string;
  accounts: FinancialAccount[];
  saved: (text: string) => void;
  cancel: () => void;
  reload: () => void;
};

function AccountsForm({ form, id, accounts, reload, ...outcome }: Readonly<FormProps>) {
  if (form === "transfer") return <TransferForm accounts={accounts} {...outcome} />;
  const account = accounts.find((other) => other.id === id);
  if (id !== undefined && !account)
    return (
      <>
        <ReadError message="Conta não encontrada." retry={reload} />
        <RouteLink to={{ page: "treasury" }}>Voltar às contas</RouteLink>
      </>
    );
  return <AccountForm account={account} reload={reload} {...outcome} />;
}
