import type { ReactNode } from "react";
import { formatMonth } from "@finance/shared/format/dates";
import { scaleOf } from "@finance/shared/format/scale";
import { hasMovement, namedGroups, type Dashboard } from "../domain/dashboard";
import { BalanceTable } from "./BalanceTable";
import { BarTable } from "./BarTable";
import { EvolutionChart } from "./EvolutionChart";
import { EvolutionTable } from "./EvolutionTable";

/** Como nos outros relatórios, a falta de dados é um estado da tela, e não um texto fixo dela. */
const Empty = ({ children }: Readonly<{ children: string }>) => (
  <p role="status" className="empty">
    {children}
  </p>
);

type BlockProps = { title: string; empty: string | false; children: ReactNode };

/** Um bloco do painel: a lista dele ou o que falta nela. */
const Block = ({ title, empty, children }: Readonly<BlockProps>) => (
  <section className="dashboard-block">
    <h3>{title}</h3>
    {empty ? <Empty>{empty}</Empty> : children}
  </section>
);

/** Os doze meses, os grupos, os clientes e as contas. O bloco que a pessoa não pode ver vem nulo e não aparece. */
export function DashboardLists({ dashboard }: Readonly<{ dashboard: Dashboard }>) {
  const { balances, customers, evolution } = dashboard;
  const revenues = namedGroups(dashboard.revenueByGroup);
  const expenses = namedGroups(dashboard.expenseByGroup);
  // Lado a lado, as duas listas de grupos se comparam: a escala é uma só.
  const groupScale = scaleOf([...revenues, ...expenses].map(({ amount }) => amount));
  return (
    <>
      <section className="dashboard-block">
        <h3>
          Doze meses até <time dateTime={dashboard.month}>{formatMonth(dashboard.month)}</time>
        </h3>
        <div className="dashboard-evolution">
          {hasMovement(evolution) ? (
            <EvolutionChart evolution={evolution} />
          ) : (
            <Empty>Nenhum valor recebido nem pago nestes doze meses.</Empty>
          )}
          <EvolutionTable evolution={evolution} />
        </div>
      </section>
      <div className="dashboard-lists">
        <Block title="Receitas por grupo" empty={revenues.length === 0 && "Nenhuma receita recebida neste mês."}>
          <BarTable name="Receitas por grupo" column="Grupo" rows={revenues} kind="received" scale={groupScale} />
        </Block>
        <Block title="Despesas por grupo" empty={expenses.length === 0 && "Nenhuma despesa paga neste mês."}>
          <BarTable name="Despesas por grupo" column="Grupo" rows={expenses} kind="paid" scale={groupScale} />
        </Block>
      </div>
      <p>
        Os grupos contam só o principal. Os juros, as multas e os descontos ficam fora deles, e por isso os grupos não
        somam o recebido e o pago.
      </p>
      <div className="dashboard-lists">
        {customers && (
          <Block title="Clientes que mais pagaram" empty={customers.length === 0 && "Nenhum cliente pagou neste mês."}>
            <BarTable
              name="Clientes que mais pagaram"
              column="Cliente"
              rows={customers}
              kind="received"
              scale={scaleOf(customers.map(({ amount }) => amount))}
            />
          </Block>
        )}
        {balances && (
          <Block title="Saldo das contas hoje" empty={balances.items.length === 0 && "Nenhuma conta na tesouraria."}>
            <BalanceTable {...balances} />
          </Block>
        )}
      </div>
    </>
  );
}
