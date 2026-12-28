import type { components } from "@finance/shared/api/schema";

export type Nature = components["schemas"]["ChartNature"];
export type Chart = components["schemas"]["Chart"];
/** Um grupo com as contas dele. */
export type ChartBranch = components["schemas"]["ChartBranch"];
export type ChartGroup = components["schemas"]["ChartGroup"];
export type ChartAccount = components["schemas"]["ChartAccount"];

/** A natureza nova do contrato não compila até ter nome aqui. */
export const natureNames: Record<Nature, string> = { revenue: "Receitas", expense: "Despesas" };

export const natureOptions = (Object.keys(natureNames) as Nature[]).map((value) => ({
  value,
  label: natureNames[value],
}));

const joined = (...parts: (string | null)[]) => parts.filter((part) => part !== null).join(" · ");

/** A conta como se lê: o código, quando há, e o nome. */
export const accountText = ({ code, name }: Pick<ChartAccount, "code" | "name">) => joined(code, name);

/** As contas utilizáveis da natureza: elas e os grupos delas estão ativos. */
export const accountOptions = (branches: ChartBranch[], nature: Nature) =>
  branches
    .filter(({ group }) => group.active && group.nature === nature)
    .flatMap(({ group, accounts }) =>
      accounts
        .filter(({ active }) => active)
        .map(({ id, code, name }) => ({ value: id, label: joined(code, group.name, name) })),
    );

/** Os grupos em que uma conta entra: os ativos. A que já está em [current] só vai para outro da mesma natureza, ou fica nele. */
export const groupOptions = (branches: ChartBranch[], current?: ChartGroup) =>
  branches
    .map(({ group }) => group)
    .filter(({ id, active, nature }) => id === current?.id || (active && nature === (current?.nature ?? nature)))
    .map(({ id, active, nature, name }) => ({
      value: id,
      label: joined(natureNames[nature], name, active ? null : "inativo"),
    }));
