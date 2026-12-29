import { describe, expect, test } from "vitest";
import { scaleOf } from "../packages/shared/src/format/scale";

const marks = (values: string[]) => scaleOf(values).marks.map(({ label, at }) => [label.replace(/\s/g, " "), at]);

describe("escala de um gráfico", () => {
  test("as linhas são números redondos, do menor ao maior valor, e o zero é sempre uma delas", () => {
    expect(marks(["1050.00", "2050.00"])).toEqual([
      ["0", 0],
      ["1 mil", 33.33],
      ["2 mil", 66.66],
      ["3 mil", 100],
    ]);
    expect(marks(["-850.00", "1300.00"])).toEqual([
      ["-1 mil", 0],
      ["0", 33.33],
      ["1 mil", 66.66],
      ["2 mil", 100],
    ]);
    expect(marks(["-3.00"])).toEqual([
      ["-3", 0],
      ["-2", 33.33],
      ["-1", 66.66],
      ["0", 100],
    ]);
    expect(marks(["1.00"])).toEqual([
      ["0", 0],
      ["1", 100],
    ]);
  });

  test("a barra vai do zero ao valor: para cima dele o positivo, para baixo o negativo", () => {
    const { place } = scaleOf(["-500.00", "1500.00"]);
    expect(place("1500.00")).toEqual({ from: 25, size: 75 });
    expect(place("-500.00")).toEqual({ from: 0, size: 25 });
    expect(place("0.00")).toEqual({ from: 25, size: 0 });
    expect(place("0.01")).toEqual({ from: 25, size: 0 });
  });

  test("sem valor nenhum, ou só com zeros, não divide por zero", () => {
    for (const values of [[], ["0.00", "0.00"]]) {
      expect(marks(values)).toEqual([["0", 0]]);
      expect(scaleOf(values).place("0.00")).toEqual({ from: 0, size: 0 });
    }
  });

  test("o valor além do inteiro seguro continua inteiro na caixa", () => {
    const { marks: lines, place } = scaleOf(["-90071992547409.99", "90071992547409.99"]);
    expect(lines).toHaveLength(5);
    expect(place("90071992547409.99")).toEqual({ from: 50, size: 45.03 });
    expect(place("-90071992547409.99")).toEqual({ from: 4.96, size: 45.03 });
  });
});
