import { describe, expect, test } from "vitest";
import { currentMonth, hasMovement, namedGroups } from "../packages/reports/src/domain/dashboard";

const month = (received: string, paid: string) => ({ month: "2026-12", received, paid, result: "0.00" });

describe("painel", () => {
  test("o mês corrente é o do dia de hoje", () => {
    expect(currentMonth("2026-12-15")).toBe("2026-12");
  });

  test("a linha sem nome, dos grupos além dos maiores, é a Demais", () => {
    expect(
      namedGroups([
        { name: "Despesas fixas", amount: "10.00" },
        { name: null, amount: "-2.00" },
      ]),
    ).toEqual([
      { name: "Despesas fixas", amount: "10.00" },
      { name: "Demais", amount: "-2.00" },
    ]);
  });

  test("um mês só com recebido ou só com pago já tem movimento, e o estorno também conta", () => {
    expect(hasMovement([month("0.00", "0.00"), month("0.00", "0.00")])).toBe(false);
    expect(hasMovement([month("0.00", "0.00"), month("5.00", "0.00")])).toBe(true);
    expect(hasMovement([month("0.00", "7.50"), month("0.00", "0.00")])).toBe(true);
    expect(hasMovement([month("-1.00", "0.00")])).toBe(true);
  });
});
