import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { describe, expect, test } from "vitest";
import type { AccessModule } from "../packages/access/src/domain/administration";
import {
  historyLabel,
  historyReason,
  historyResult,
  historyTarget,
  type HistoryNames,
} from "../packages/access/src/domain/history";

const modules: AccessModule[] = [
  {
    id: "parties",
    name: "Parceiros",
    actions: [{ key: "parties.open", label: "Consultar", requires: [] }],
    fields: [{ key: "parties.data.contacts", label: "Documentos e contatos", requires: ["parties.open"] }],
  },
];
const PERSON = "1433ce95-2b48-43dd-849f-b083b9b135ef";
const PROFILE = "7a1b6a52-9f0e-4b6e-8f3c-0d1e2f3a4b5c";
const TITLE = "5b2f1c3d-7e8a-4b9c-8d0e-1f2a3b4c5d6e";
const SETTLEMENT = "9d8c7b6a-5f4e-4d3c-8b2a-1f0e9d8c7b6a";
const GONE = "0c9d8e7f-1a2b-4c3d-9e8f-7a6b5c4d3e2f";
const UNKNOWN = "ffffffff-1a2b-4c3d-9e8f-7a6b5c4d3e2f";
const names: HistoryNames = {
  company: "matriz",
  cited: {
    [PERSON]: "Bia",
    [GONE]: "Perfil antigo",
    [TITLE]: "Aluguel (2 de 3)",
    [SETTLEMENT]: "de 20/01/2026",
  },
  profiles: [{ id: PROFILE, name: "Cadastro" }],
  modules,
};

/** As chaves do enum [name], lidas do código do servidor: a operação nova sem rótulo apareceria crua para o administrador. */
function serverKeys(file: string, name: string) {
  const source = readFileSync(resolve(__dirname, "../../platform", file), "utf8");
  const body = source.split(`enum class ${name}(`)[1]?.split("\n}")[0] ?? "";
  const keys = [...body.matchAll(/(?<=^\s*\w+\(")[^"]+(?="\))/gm)].map(String);
  if (!keys.length) throw new Error(`Nenhuma chave de ${name} em ${file}`);
  return keys;
}

const audited = [
  ...serverKeys("access/src/main/kotlin/finance/access/domain/AuditAction.kt", "AuditAction"),
  ...serverKeys("access-api/src/main/kotlin/finance/access/api/Authorization.kt", "AuditedOperation"),
];

describe("rótulo do histórico", () => {
  test("toda ação gravada tem um rótulo próprio, no passado, sem repetir", () => {
    const labels = audited.map((action) => historyLabel(action, []));
    expect(new Set(labels).size).toBe(audited.length);
    expect(labels.filter((label) => !/^\p{L}+(ou|eu|iu)(?!\p{L})/u.test(label))).toEqual([]);
    expect(historyLabel("context.read", [])).toBe("Tentou entrar no Financeiro");
    expect(historyLabel("parties.deactivate", modules)).toBe("Inativou parceiro");
  });

  test("a permissão usa o nome do catálogo, o módulo negado diz que foi inteiro, e o resto aparece como gravado", () => {
    expect(historyLabel("parties.open", modules)).toBe("Parceiros · Consultar");
    expect(historyLabel("parties.data.contacts", modules)).toBe("Parceiros · Documentos e contatos");
    expect(historyLabel("parties", modules)).toBe("Tentou acessar o módulo Parceiros inteiro");
    expect(historyLabel("parties.open", [])).toBe("parties.open");
  });
});

test("o resultado soma as negativas repetidas", () => {
  expect(historyResult("allowed", 1)).toBe("Permitido");
  expect(historyResult("allowed", 3)).toBe("Permitido");
  expect(historyResult("denied", 1)).toBe("Negado");
  expect(historyResult("denied", 2)).toBe("Negado (2 vezes)");
});

test("o alvo sai sem a empresa e com nomes no lugar dos ids", () => {
  expect(historyTarget(`matriz/${PERSON}/parties.open`, names)).toBe("Bia · Parceiros · Consultar");
  expect(historyTarget(`matriz/${PROFILE}`, names)).toBe("Cadastro");
  expect(historyTarget(`matriz/${GONE}`, names)).toBe("Perfil antigo");
  expect(historyTarget("maria", names)).toBe("maria");
  expect(historyTarget(`filial/${PERSON}`, names)).toBe("filial · Bia");
});

test("o id sem nome sai do alvo, e sem nada a mostrar fica o travessão", () => {
  expect(historyTarget(`matriz/${UNKNOWN}/parties.open`, names)).toBe("Parceiros · Consultar");
  expect(historyTarget(`matriz/${UNKNOWN}`, names)).toBe("—");
  expect(historyTarget("matriz", names)).toBe("—");
  expect(historyTarget(`matriz/pedido ${UNKNOWN}`, names)).toBe(`pedido ${UNKNOWN}`);
  expect(historyTarget(`matriz/${UNKNOWN}-2`, names)).toBe(`${UNKNOWN}-2`);
});

test("o motivo troca decisões e ids por palavras e nomes", () => {
  expect(historyReason("allow → deny", names)).toBe("permitido → negado");
  expect(historyReason("inherit → allow", names)).toBe("herdado → permitido");
  expect(historyReason(`- → ${PROFILE}`, names)).toBe("sem perfil → Cadastro");
  expect(historyReason(`Trocou ${PERSON} por ${UNKNOWN}`, names)).toBe(`Trocou Bia por ${UNKNOWN}`);
  expect(historyReason("", names)).toBe("");
  expect(historyReason("Pediu a=b", names)).toBe("Pediu a=b");
});

test("a alteração do cadastro sai em campos, com vazio, tipo de acesso e perfil por extenso", () => {
  expect(
    historyReason(
      `name=Júlia → Júlia %3B Costa 100%25;login=julia → julia.costa;email= → julia@exemplo.test;profile=- → ${PROFILE};administrator=false → true`,
      names,
    ),
  ).toBe(
    "Nome: Júlia → Júlia ; Costa 100% · Login: julia → julia.costa · E-mail: (vazio) → julia@exemplo.test · " +
      "Perfil: sem perfil → Cadastro · Tipo de acesso: Personalizado → Administrador",
  );
  expect(historyReason(`profile=${GONE} → ${UNKNOWN}`, names)).toBe(`Perfil: Perfil antigo → ${UNKNOWN}`);
});

test("a operação de negócio diz o registro pelo nome, e o detalhe, em português", () => {
  expect(historyTarget(`matriz/${TITLE}`, names)).toBe("Aluguel (2 de 3)");
  expect(historyReason(`Liquidação ${SETTLEMENT}`, names)).toBe("Liquidação de 20/01/2026");
  expect(historyReason("Data 2026-01-20", names)).toBe("Data 20/01/2026");
  expect(historyReason("opening=1234.50 → -80.00;openedOn=2026-01-10 → 2026-01-09", names)).toBe(
    "Saldo inicial: R$\u00a01.234,50 → -R$\u00a080,00 · Data do saldo inicial: 10/01/2026 → 09/01/2026",
  );
  expect(historyReason("amount=100.00 → 90.00", names)).toBe("Valor: R$\u00a0100,00 → R$\u00a090,00");
});

test("o que a tela não conhece na alteração aparece como foi gravado", () => {
  expect(historyReason("phone=1 → 2;observação", names)).toBe("phone: 1 → 2 · observação");
  expect(historyReason("administrator=talvez → true", names)).toBe("Tipo de acesso: talvez → Administrador");
  expect(historyReason("name=allow → deny", names)).toBe("Nome: allow → deny");
  expect(historyReason("amount=muito → 90.5;openedOn=ontem → ", names)).toBe(
    "Valor: muito → 90.5 · Data do saldo inicial: ontem → (vazio)",
  );
});
