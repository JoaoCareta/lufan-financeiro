import { expect, test } from "vitest";
import { settlementCash } from "../packages/shared/src/domain/settlementCash";

const typed = (principal: string, interest = "", fine = "", discount = "") =>
  settlementCash({ principal, interest, fine, discount });

test("o caixa leva o principal com os juros e a multa, menos o desconto", () => {
  expect(typed("60,00", "2,00", "1,00", "3,50")).toBe("59.50");
  expect(typed("1.234,56", "0,05")).toBe("1234.61");
  expect(typed("0,10", "", "0,20")).toBe("0.30");
});

test("o que fica em branco vale zero, menos o principal", () => {
  expect(typed("40")).toBe("40.00");
  expect(typed("", "2,00")).toBeNull();
});

test("o desconto que alcança a soma não dá caixa nenhum", () => {
  expect(typed("10,00", "1,00", "1,00", "11,99")).toBe("0.01");
  expect(typed("10,00", "1,00", "1,00", "12,00")).toBeNull();
  expect(typed("10,00", "", "", "12,00")).toBeNull();
});

test("sem principal, só os acréscimos não se liquidam", () => {
  expect(typed("0,00", "5,00")).toBeNull();
});

test.each([
  ["1.5", "", "", ""],
  ["1,00", "x", "", ""],
  ["1,00", "", "0,001", ""],
  ["1,00", "", "", "-1"],
])("o que não se lê não vira valor: %s %s %s %s", (principal, interest, fine, discount) => {
  expect(typed(principal, interest, fine, discount)).toBeNull();
});
