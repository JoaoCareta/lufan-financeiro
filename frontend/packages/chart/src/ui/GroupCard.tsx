import { useApi, useCompanySession, usePermission } from "@finance/shared/session/CompanySession";
import { SituationCommand } from "@finance/shared/ui/SituationCommand";
import { editAccount, editGroup } from "../commands";
import { accountText, type ChartAccount, type ChartBranch, type ChartGroup } from "../domain/chart";

type Outcome = {
  /** O que o servidor confirmou. */
  saved: (text: string) => void;
  /** Lê de novo o plano que outra pessoa mudou. */
  reload: () => void;
};

/** Um grupo com as contas dele; as inativas, só com [inactive]. */
export function GroupCard({
  branch,
  inactive,
  ...outcome
}: Readonly<{ branch: ChartBranch; inactive: boolean } & Outcome>) {
  const { navigate } = useCompanySession();
  const writes = usePermission("chart.write");
  const { group, accounts } = branch;
  const shown = accounts.filter(({ active }) => inactive || active);
  return (
    <section>
      <div className="record-line">
        <div>
          <h3>
            {/* O nome é dado, e não texto da tela: o retrato das telas não o guarda. */}
            <data value={group.id}>{group.name}</data>
          </h3>
          {!group.active && <p>Grupo inativo: as contas dele não são oferecidas em novos registros.</p>}
        </div>
        {writes && (
          // Os botões têm o mesmo nome em todo grupo: o conjunto diz de qual eles são.
          <div className="row" role="group" aria-label={group.name}>
            <button type="button" onClick={() => navigate({ page: "chart", form: "group", id: group.id })}>
              Editar grupo
            </button>
            <GroupSituation group={group} {...outcome} />
          </div>
        )}
      </div>
      {shown.length === 0 && <p>{accounts.length > 0 ? "Só há contas inativas." : "Nenhuma conta cadastrada."}</p>}
      {shown.length > 0 && (
        <ul className="records">
          {shown.map((account) => (
            <li key={account.id} className="record-line">
              <span>
                {accountText(account)}
                {!account.active && " · Inativa"}
              </span>
              {writes && (
                <div className="row" role="group" aria-label={accountText(account)}>
                  <button type="button" onClick={() => navigate({ page: "chart", form: "account", id: account.id })}>
                    Editar conta
                  </button>
                  <AccountSituation account={account} group={group} {...outcome} />
                </div>
              )}
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}

function GroupSituation({ group, ...outcome }: Readonly<{ group: ChartGroup } & Outcome>) {
  const api = useApi();
  const { id, name } = group;
  return (
    <SituationCommand
      command={"chart-group-situation/" + id}
      record={group}
      inactivate={{
        label: "Inativar grupo",
        effect: `As contas de ${name} deixam de ser oferecidas em novos registros. Os que já as usam não mudam, e você pode reativar o grupo quando quiser.`,
        done: "Grupo inativado.",
      }}
      reactivate={{
        label: "Reativar grupo",
        effect: `As contas ativas de ${name} voltam a ser oferecidas em novos registros.`,
        done: "Grupo reativado.",
      }}
      submit={(situation) => editGroup(api, id, { name, ...situation })}
      {...outcome}
    />
  );
}

function AccountSituation({
  account,
  group,
  ...outcome
}: Readonly<{ account: ChartAccount; group: ChartGroup } & Outcome>) {
  const api = useApi();
  const { id, groupId, code, name } = account;
  // O mesmo nome cabe em dois grupos, e o código é opcional: só com o grupo a pergunta diz de qual conta fala.
  const named = `${accountText(account)}, do grupo ${group.name},`;
  return (
    <SituationCommand
      command={"chart-account-situation/" + id}
      record={account}
      inactivate={{
        label: "Inativar conta",
        effect: `${named} deixa de ser oferecida em novos registros. Os que já a usam não mudam, e você pode reativá-la quando quiser.`,
        done: "Conta inativada.",
      }}
      reactivate={{
        label: "Reativar conta",
        effect: group.active
          ? `${named} volta a ser oferecida em novos registros.`
          : `${named} só volta a ser oferecida em novos registros quando o grupo dela também for reativado.`,
        done: "Conta reativada.",
      }}
      submit={(situation) => editAccount(api, id, { groupId, code, name, ...situation })}
      {...outcome}
    />
  );
}
