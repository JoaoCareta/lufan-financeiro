import { describe, expect, test } from "vitest";
import { documentText, isFiltered, NO_FILTER, rolesText, situationText } from "../packages/parties/src/domain/party";
import { partyListPath, partyPath } from "../packages/parties/src/queries";

test("o documento aparece com a pontuação, com letras quando houver", () => {
  expect(["52998224725", "11222333000181", "12ABC34501DE35"].map(documentText)).toEqual([
    "529.982.247-25",
    "11.222.333/0001-81",
    "12.ABC.345/01DE-35",
  ]);
});

test("os papéis e a situação saem em português, na ordem do servidor", () => {
  expect(rolesText(["customer", "supplier", "employee"])).toBe("Cliente, Fornecedor, Colaborador");
  expect([situationText(true), situationText(false)]).toEqual(["Ativo", "Inativo"]);
});

describe("filtro da lista", () => {
  test("vale quando algo foi escolhido ou digitado; só espaços não contam", () => {
    expect([NO_FILTER, { ...NO_FILTER, search: "  " }].map(isFiltered)).toEqual([false, false]);
    expect(
      [
        { ...NO_FILTER, search: "pap" },
        { ...NO_FILTER, role: "customer" as const },
        { ...NO_FILTER, active: "false" as const },
      ].map(isFiltered),
    ).toEqual([true, true, true]);
  });

  test("o pedido leva só o que foi preenchido", () => {
    expect(partyListPath(NO_FILTER)).toBe("parties");
    expect(partyListPath({ search: " ", role: "supplier", active: "" })).toBe("parties?role=supplier");
    expect(partyListPath({ search: "a&b ç", role: "employee", active: "true" })).toBe(
      "parties?search=a%26b+%C3%A7&role=employee&active=true",
    );
    expect(partyPath("a/b")).toBe("parties/a%2Fb");
  });
});
