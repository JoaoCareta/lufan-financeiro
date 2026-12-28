import { describe, expect, test } from "vitest";
import { installmentPreview } from "../packages/shared/src/domain/installments";

const lines = (total: string, parts: number, first: string) =>
  installmentPreview(total, parts, first)?.map(({ dueDate, amount }) => dueDate + " " + amount);

describe("a prévia das parcelas dá o mesmo que o servidor", () => {
  test("100,00 em 3 de 31/01: a diferença dos centavos fica na última, e o dia 31 volta depois de fevereiro", () => {
    expect(installmentPreview("100,00", 3, "2027-01-31")).toEqual([
      { dueDate: "2027-01-31", amount: "33.33" },
      { dueDate: "2027-02-28", amount: "33.33" },
      { dueDate: "2027-03-31", amount: "33.34" },
    ]);
  });

  test("uma parcela é o valor inteiro, na data escolhida", () => {
    expect(lines("1.234,5", 1, "2027-08-10")).toEqual(["2027-08-10 1234.50"]);
    expect(lines("100.000.000.000,00", 1, "2027-08-10")).toEqual(["2027-08-10 100000000000.00"]);
  });

  test("o mês curto usa o último dia dele, também no ano bissexto e na virada do ano", () => {
    expect(lines("0,03", 2, "2027-08-31")).toEqual(["2027-08-31 0.01", "2027-09-30 0.02"]);
    const leap = lines("13", 13, "2028-02-29");
    expect([leap?.length, leap?.[1], leap?.[10], leap?.[12]]).toEqual([
      13,
      "2028-03-29 1.00",
      "2028-12-29 1.00",
      "2029-02-28 1.00",
    ]);
    expect(lines("2", 2, "2027-12-15")?.[1]).toBe("2028-01-15 1.00");
  });
});

describe("enquanto não dá para calcular, não há prévia", () => {
  test("o valor que não se lê, ou que não alcança um centavo por parcela", () => {
    for (const total of ["", "abc", "1,", "100.00", "0,125", "0"])
      expect(installmentPreview(total, 1, "2027-01-31"), total).toBeNull();
    expect(installmentPreview("0,59", 60, "2027-01-31")).toBeNull();
    expect(lines("0,60", 60, "2027-01-31")?.at(-1)).toBe("2031-12-31 0.01");
  });

  test("o valor acima do teto do servidor, mesmo que cada parcela caiba nele", () => {
    for (const total of ["100.000.000.000,01", "999.999.999.999,99"])
      expect(installmentPreview(total, 60, "2027-01-31"), total).toBeNull();
  });

  test("o número de parcelas fora de 1 a 60", () => {
    for (const parts of [0, -1, 61, 1.5, Number.NaN])
      expect(installmentPreview("100,00", parts, "2027-01-31"), String(parts)).toBeNull();
  });

  test("a data que não existe, e o vencimento antes de 2000 ou depois de 2100", () => {
    for (const first of [
      "",
      "2027-01",
      "2027-02-29",
      "2027-13-01",
      "x2027-01-31",
      "2027-01-311",
      "1999-12-31",
      "2101-01-01",
    ])
      expect(installmentPreview("100,00", 1, first), first).toBeNull();
    expect(lines("1", 1, "2000-01-01")).toEqual(["2000-01-01 1.00"]);
    expect(lines("2", 2, "2100-11-30")).toEqual(["2100-11-30 1.00", "2100-12-30 1.00"]);
    expect(lines("1", 1, "2100-12-31")).toEqual(["2100-12-31 1.00"]);
    expect(installmentPreview("2", 2, "2100-12-31")).toBeNull();
  });
});
