import { expect, test } from "vitest";
import {
  accountOptions,
  accountText,
  groupOptions,
  natureOptions,
  type ChartBranch,
} from "../packages/chart/src/domain/chart";
import { chartAccountPath, chartGroupPath } from "../packages/chart/src/queries";

const group = { id: "g1", nature: "expense" as const, name: "Despesas fixas", active: true, revision: 1 };
const account = { id: "a1", groupId: "g1", code: "2.01" as string | null, name: "Pessoal", active: true, revision: 1 };
const branches: ChartBranch[] = [
  {
    group: { ...group, id: "g0", nature: "revenue", name: "Receita operacional" },
    accounts: [{ ...account, id: "a0", groupId: "g0", code: "1.01", name: "Vendas" }],
  },
  {
    group,
    accounts: [
      account,
      { ...account, id: "a2", code: null, name: "Aluguel" },
      { ...account, id: "a3", code: "2.03", name: "Antiga", active: false },
    ],
  },
  {
    group: { ...group, id: "g2", name: "Despesas antigas", active: false },
    accounts: [{ ...account, id: "a4", groupId: "g2", code: "9.01", name: "Frete" }],
  },
  { group: { ...group, id: "g3", name: "Despesas variáveis" }, accounts: [] },
];

test("as naturezas saem em português, com as receitas antes", () => {
  expect(natureOptions).toEqual([
    { value: "revenue", label: "Receitas" },
    { value: "expense", label: "Despesas" },
  ]);
});

test("a conta leva o código na frente, quando há", () => {
  expect([account, { code: null, name: "Aluguel" }].map(accountText)).toEqual(["2.01 · Pessoal", "Aluguel"]);
});

test("só a conta ativa de grupo ativo da natureza é oferecida, na ordem do servidor", () => {
  expect(accountOptions(branches, "expense")).toEqual([
    { value: "a1", label: "2.01 · Despesas fixas · Pessoal" },
    { value: "a2", label: "Despesas fixas · Aluguel" },
  ]);
  expect(accountOptions(branches, "revenue")).toEqual([{ value: "a0", label: "1.01 · Receita operacional · Vendas" }]);
});

test("para um filtro, a inativa e a de grupo inativo também são oferecidas, marcadas", () => {
  expect(accountOptions(branches, "expense", true)).toEqual([
    { value: "a1", label: "2.01 · Despesas fixas · Pessoal" },
    { value: "a2", label: "Despesas fixas · Aluguel" },
    { value: "a3", label: "2.03 · Despesas fixas · Antiga (inativa)" },
    { value: "a4", label: "9.01 · Despesas antigas · Frete (inativa)" },
  ]);
});

test("a conta nova entra em qualquer grupo ativo, com a natureza dita", () => {
  expect(groupOptions(branches)).toEqual([
    { value: "g0", label: "Receitas · Receita operacional" },
    { value: "g1", label: "Despesas · Despesas fixas" },
    { value: "g3", label: "Despesas · Despesas variáveis" },
  ]);
});

test("a conta gravada só muda para grupo ativo da mesma natureza, e o dela continua na lista mesmo inativo", () => {
  expect(groupOptions(branches, branches[2].group)).toEqual([
    { value: "g1", label: "Despesas · Despesas fixas" },
    { value: "g2", label: "Despesas · Despesas antigas · inativo" },
    { value: "g3", label: "Despesas · Despesas variáveis" },
  ]);
});

test("os caminhos levam o id codificado", () => {
  expect([chartGroupPath("a/b"), chartAccountPath("a/b")]).toEqual(["chart/groups/a%2Fb", "chart/accounts/a%2Fb"]);
});
