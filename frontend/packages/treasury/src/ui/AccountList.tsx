import { money } from "@finance/shared/format/money";
import { RouteLink } from "@finance/shared/navigation/RouteLink";
import { useApi, useCompanySession } from "@finance/shared/session/CompanySession";
import { SituationCommand } from "@finance/shared/ui/SituationCommand";
import { editFinancialAccount } from "../commands";
import {
  accountOptions,
  bankText,
  openingValues,
  OVERDRAWN,
  shownAccounts,
  type FinancialAccount,
  type FinancialAccounts,
} from "../domain/treasury";
import { useTreasuryRights } from "./useTreasuryRights";

type Outcome = {
  /** O que o servidor confirmou. */
  saved: (text: string) => void;
  /** Lê de novo as contas que outra pessoa mudou. */
  reload: () => void;
};
type Props = {
  accounts: FinancialAccounts;
  inactive: boolean;
  setInactive: (inactive: boolean) => void;
} & Outcome;

/** As contas da empresa, com o saldo de cada uma e o total para quem pode vê-los. */
export function AccountList({ accounts, inactive, setInactive, ...outcome }: Readonly<Props>) {
  const { balances } = useTreasuryRights();
  const { items, total } = accounts;
  const shown = shownAccounts(items, inactive);
  return (
    <>
      <ListCommands accounts={items} />
      {!balances && <p>Sem permissão para ver saldos e extratos.</p>}
      {items.length > 0 && (
        <div className="checks">
          <label>
            <input type="checkbox" checked={inactive} onChange={(e) => setInactive(e.target.checked)} />
            Mostrar inativas
          </label>
        </div>
      )}
      {items.length > 0 && shown.length === 0 && <p>Só há contas inativas.</p>}
      {shown.length > 0 && <AccountTable accounts={shown} {...outcome} />}
      {shown.length > 0 && total !== null && (
        <p>
          Saldo total: <data value={total}>{money(total)}</data>
        </p>
      )}
    </>
  );
}

function ListCommands({ accounts }: Readonly<{ accounts: FinancialAccount[] }>) {
  const { navigate } = useCompanySession();
  const { writes, ...rights } = useTreasuryRights();
  // A transferência sai de uma conta e entra em outra.
  const transfers = rights.transfers && accountOptions(accounts).length > 1;
  if (!writes && !transfers) return null;
  return (
    <div className="row">
      {transfers && (
        <button type="button" className="primary" onClick={() => navigate({ page: "treasury", form: "transfer" })}>
          Transferir
        </button>
      )}
      {writes && (
        <button type="button" onClick={() => navigate({ page: "treasury", form: "account" })}>
          Cadastrar conta
        </button>
      )}
    </div>
  );
}

function AccountTable({ accounts, ...outcome }: Readonly<{ accounts: FinancialAccount[] } & Outcome>) {
  const { balances, writes } = useTreasuryRights();
  // A coluna segue o que veio, e não a permissão: retirada agora há pouco, a tela ainda não sabe.
  const known = accounts.some(({ balance }) => balance !== null);
  return (
    <div className="table-scroll" role="region" aria-label="Contas" tabIndex={0}>
      <table>
        <thead>
          <tr>
            <th scope="col">Nome</th>
            {known && (
              <th scope="col" className="amount">
                Saldo
              </th>
            )}
            <th scope="col">Onde está</th>
            <th scope="col">Situação</th>
            {writes && <th scope="col">Ações</th>}
          </tr>
        </thead>
        <tbody>
          {accounts.map((account) => (
            <tr key={account.id}>
              <td className="text">
                {balances ? (
                  <RouteLink to={{ page: "treasury", accountId: account.id }}>{account.name}</RouteLink>
                ) : (
                  account.name
                )}
              </td>
              {account.balance !== null && <td className="amount">{money(account.balance)}</td>}
              <td className="text">{bankText(account)}</td>
              <td>{account.active ? "Ativa" : "Inativa"}</td>
              {writes && (
                <td>
                  <AccountCommands account={account} {...outcome} />
                </td>
              )}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

function AccountCommands({ account, ...outcome }: Readonly<{ account: FinancialAccount } & Outcome>) {
  const api = useApi();
  const { navigate } = useCompanySession();
  const { id, name, kind, bank, branch, accountNumber, openedOn } = account;
  const { opening, overdrawn } = openingValues(account.opening ?? "");
  return (
    // Os botões têm o mesmo nome em toda linha: o conjunto diz de qual conta eles são.
    <div className="row" role="group" aria-label={name}>
      <button type="button" onClick={() => navigate({ page: "treasury", form: "account", accountId: id })}>
        Editar conta
      </button>
      <SituationCommand
        command={"financial-account-situation/" + id}
        record={account}
        inactivate={{
          label: "Inativar conta",
          effect: `${name} deixa de ser oferecida em novos lançamentos. O extrato dela continua, e você pode reativá-la quando quiser.`,
          done: "Conta inativada.",
        }}
        reactivate={{
          label: "Reativar conta",
          effect: `${name} volta a ser oferecida em novos lançamentos.`,
          done: "Conta reativada.",
        }}
        submit={(situation) =>
          editFinancialAccount(api, id, {
            name,
            kind,
            bank,
            branch,
            accountNumber,
            openedOn,
            opening,
            overdrawn: overdrawn === OVERDRAWN,
            ...situation,
          })
        }
        {...outcome}
      />
    </div>
  );
}
