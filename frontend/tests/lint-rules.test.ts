import { ESLint, type Linter } from "eslint";
import { resolve } from "node:path";
import { beforeAll, describe, expect, it } from "vitest";

/**
 * O caso errado de cada regra do lint do front: número solto, dinheiro formatado ou calculado
 * fora de `@finance/shared`, e um `eslint-disable` que não cala mais nada. O texto é lido como se fosse de um pacote; sem os
 * tipos do projeto, que um arquivo de mentira não tem, a única regra tipada da configuração fica de fora.
 */
const untyped: Linter.Config = {
  files: ["**/*.{ts,tsx}"],
  languageOptions: { parserOptions: { projectService: false } },
  rules: { "@typescript-eslint/prefer-optional-chain": "off" },
};
const eslint = new ESLint({ cwd: resolve(import.meta.dirname, ".."), overrideConfig: untyped });
// A primeira análise carrega a configuração e os plugins: sob carga passa dos 5 s de um caso, então acontece antes deles.
const LOAD_MILLIS = 180_000;

async function rules(text: string, path = "packages/payables/src/fixture.ts"): Promise<string[]> {
  const [result] = await eslint.lintText(text, { filePath: path });
  return result.messages.map((message) => message.ruleId ?? message.message);
}

describe("lint do front", () => {
  beforeAll(() => eslint.lintText("", { filePath: "packages/payables/src/fixture.ts" }), LOAD_MILLIS);

  it("reprova número solto e aceita 0, 1, -1 e 100", async () => {
    expect(await rules("export const late = (days: number) => days > 7;\n")).toContain(
      "@typescript-eslint/no-magic-numbers",
    );
    expect(await rules("export const share = (part: number) => (part * 100) / 1 - 0;\n")).toEqual([]);
  });

  it("reprova moeda e porcentagem formatadas fora de @finance/shared", async () => {
    for (const style of ['style: "currency", currency: "BRL"', 'style: "percent"']) {
      const text = `export const shown = new Intl.NumberFormat("pt-BR", { ${style} });\n`;
      expect(await rules(text), style).toContain("no-restricted-syntax");
      expect(await rules(text, "packages/shared/src/fixture.ts"), style).toEqual([]);
    }
  });

  it("reprova conta de dinheiro fora de @finance/shared", async () => {
    expect(
      await rules("export const cents = (item: { amountCents: string }) => BigInt(item.amountCents);\n"),
    ).toContain("no-restricted-syntax");
    expect(await rules("export const cents = (amount: string) => BigInt(amount);\n")).toContain("no-restricted-syntax");
    expect(await rules("export const whole = (value: number) => Math.round(value);\n")).toContain(
      "no-restricted-syntax",
    );
    expect(await rules("export const id = (key: string) => BigInt(key);\n")).toEqual([]);
  });

  it("reprova soma, desconto e texto de dinheiro montados fora de @finance/shared", async () => {
    const units = 'import { minorUnits } from "@finance/shared/format/money";\n';
    const wrong = [
      units + "export const total = (values: string[]) => values.reduce((sum, v) => sum + minorUnits(v), 0n);\n",
      "export const open = (due: number, payment: number) => due - payment;\n",
      "export const owed = (balance: number, interest: number) => balance + interest;\n",
      "export const net = (amount: number, tax: number) => amount - tax;\n",
      "export const charged = (fine: number, days: number) => fine * days;\n",
      "export const paidOff = (line: { principal: number; paid: number }) => line.principal - line.paid;\n",
      "export const left = (t: { total: number; paid: number }) => t.total - t.paid;\n",
      "export const sum = (xs: { amount: number }[]) => xs.reduce((s, x) => s + x.amount, 0);\n",
      "export function add(xs: { amount: number }[]) {\n  let s = 0;\n  for (const x of xs) s += x.amount;\n  return s;\n}\n",
      "export const due = (amount: string, fee: string) => Number(amount) + Number(fee);\n",
      "export const value = (line: { fee: string }) => Number.parseFloat(line.fee);\n",
      "export const cents = (amount: number) => amount * 100;\n",
      "export const rest = (total: bigint) => total - 1n;\n",
      "export const left = (t?: { total: number }) => t?.total - 1;\n",
      "export const value = (t?: { total: string }) => Number(t?.total);\n",
      "export const value = (amount: string) => parseInt(amount, 10);\n",
      "export const value = (line: { fee: string }) => Number.parseInt(line.fee, 10);\n",
      "export const value = (amount: string) => +amount;\n",
      "export const text = (value: number) => value.toFixed(1);\n",
      'export const brl = (text: string) => "Total · R$ " + text;\n',
      "export const brl = (text: string) => `R$ ${text}`;\n",
      'export const share = (part: number, whole: number) => ((100 * part) / whole).toLocaleString("pt-BR");\n',
    ];
    const missed: string[] = [];
    for (const text of wrong) if (!(await rules(text)).includes("no-restricted-syntax")) missed.push(text);
    expect(missed).toEqual([]);
    const right = [
      units + 'export const query = (direct: string) => "&direct=" + minorUnits(direct);\n',
      units + "export const late = (due: string, paid: string) => minorUnits(due) > minorUnits(paid);\n",
      'export const label = "Valor líquido (R$)";\n',
      'export const found = (total: string) => total + " lançamentos";\n',
      "export const page = (text: string) => parseInt(text, 10);\n",
      "export const next = (definedRules: number) => definedRules + 1;\n",
      'export const amount = (value: string) => Number(value).toLocaleString("pt-BR", { maximumFractionDigits: 1 });\n',
    ];
    for (const text of right) expect(await rules(text), text).toEqual([]);
  });

  it("reprova arquivo, função, lista de parâmetros e ramos acima do limite, e deixa os testes de fora", async () => {
    const lines = (count: number, indent = "") => Array(count).fill(`${indent}console.log("a");\n`).join("");
    const branches = Array(13).fill('  if (a) console.log("a");\n').join("");
    const wrong = {
      "max-lines": lines(201),
      "max-lines-per-function": `export function long() {\n${lines(120, "  ")}}\n`,
      "max-params": "export const many = (a: number, b: number, c: number, d: number, e: number) => [a, b, c, d, e];\n",
      complexity: `export function branched(a: boolean) {\n${branches}}\n`,
    };
    for (const [rule, text] of Object.entries(wrong)) {
      expect(await rules(text), rule).toContain(rule);
      expect(await rules(text, "tests/fixture.test.ts"), rule).toEqual([]);
    }
  });

  it("reprova o ! de não nulo também em testes e em e2e", async () => {
    const wrong = "export const last = (lines: string[]) => lines.at(-1)!;\n";
    const right =
      'import { checkNotNull } from "../tests/support/checkNotNull";\n' +
      'export const last = (lines: string[]) => checkNotNull(lines.at(-1), "última linha");\n';
    for (const path of ["tests/fixture.test.ts", "e2e/fixture.spec.ts", "operations/fixture.spec.ts"]) {
      expect(await rules(wrong, path), path).toContain("@typescript-eslint/no-non-null-assertion");
      expect(await rules(right, path), path).toEqual([]);
    }
  });

  it("reprova fetch e armazenamento do navegador fora da porta de cada um", async () => {
    const wrong: [string, string][] = [
      ['export const read = () => fetch("/api/ready");\n', "packages/shared/src/api/fixture.ts"],
      ['export const last = () => localStorage.getItem("x");\n', "packages/app/src/companyPreference.ts"],
      ['export const draft = () => sessionStorage.getItem("x");\n', "packages/shared/src/commands/fixture.ts"],
    ];
    for (const [text, home] of wrong) {
      expect(await rules(text), text).toContain("no-restricted-globals");
      expect(await rules(text, home), home).toEqual([]);
      for (const owner of ["window", "globalThis", "self"]) {
        const reached = text.replace(/=> (?=fetch|local|session)/, `=> ${owner}.`);
        expect(await rules(reached), reached).toContain("no-restricted-properties");
        expect(await rules(reached, home), reached).toEqual([]);
      }
    }
  });

  it("reprova nome da fábrica ou do sistema de origem, e deixa passar o texto", async () => {
    const wrong = [
      "export interface Box<T> extends Stock<T> {}\n",
      "export const few = (rows: { stock: number }[]) => rows.filter((row) => row.stock < 1);\n",
      "export type Kind = Box<string>;\nexport enum Machine {}\n",
      "export const PLANT_IDS = [];\n",
      "export const overSectors = [];\n",
      "export const myERPCode = 1;\n",
      "export class Board {\n  #kanban = 1;\n}\n",
      "export const list = <StockList />;\n",
      "export const list = <p stock-id={1} />;\n",
      'import { Item } from "@erp/shared";\nexport const item = Item;\n',
      'export * from "./kanbanBoard";\n',
      'export const load = () => import("./work/production");\n',
    ];
    const right = [
      'export const back = <a title="sector">Voltar ao ERP? (stock)</a>;\n',
      'export const stockholder = "stock"; // workbook\n',
      "export const implantation = (reproduction: string) => `plant ${reproduction}`;\n",
      "export const IMPLANT = INTERPRETER;\n",
    ];
    for (const path of ["packages/payables/src/Fixture.tsx", "packages/shared/src/Fixture.tsx"]) {
      const missed: string[] = [];
      for (const text of wrong) if (!(await rules(text, path)).includes("no-restricted-syntax")) missed.push(text);
      expect(missed, path).toEqual([]);
      for (const text of right) expect(await rules(text, path), path + text).toEqual([]);
    }
  });

  it("não deixa comentário calar uma regra", async () => {
    const text =
      "// eslint-disable-next-line @typescript-eslint/no-magic-numbers\nexport const late = (days: number) => days > 7;\n";
    expect(await rules(text)).toContain("@typescript-eslint/no-magic-numbers");
  });
});
