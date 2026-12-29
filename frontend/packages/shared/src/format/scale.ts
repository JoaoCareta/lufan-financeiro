import { minorUnits } from "./money";

/** Onde algo fica num gráfico, de 0 a 100 a partir do menor valor da escala. */
export type Place = { from: number; size: number };
export type Scale = {
  /** As linhas do gráfico, com o valor de cada uma por extenso curto: `1 mil`. */
  marks: { label: string; at: number }[];
  place: (value: string) => Place;
};

/** Quantos espaços entre linhas a escala procura ter. */
const SPACES = 4n;
/** O passo entre duas linhas é um destes, em reais, vezes uma potência de dez. */
const ROUND = ["1", "2", "5"].map(minorUnits);
const TEN = BigInt("10");
/** Um real, em centavos. */
const REAL = 100n;
const PERCENT = 100;

const compact = new Intl.NumberFormat("pt-BR", { notation: "compact" });

function roundStep(least: bigint): bigint {
  for (let power = 1n; ; power *= TEN) {
    const step = ROUND.map((round) => round * power).find((candidate) => candidate >= least);
    if (step !== undefined) return step;
  }
}

/** A escala que contém o zero e todos os [values], com linhas em números redondos. */
export function scaleOf(values: string[]): Scale {
  const units = values.map(minorUnits);
  const lowest = units.reduce((a, b) => (a < b ? a : b), 0n);
  const highest = units.reduce((a, b) => (a > b ? a : b), 0n);
  const step = roundStep((highest - lowest) / SPACES);
  // Quantos passos cabem abaixo e acima do zero, para o maior valor de cada lado ficar dentro.
  const below = (step - 1n - lowest) / step;
  const above = (highest + step - 1n) / step;
  const bottom = -below * step;
  // Sem valor nenhum, a escala é só a linha do zero, e nada nela tem tamanho.
  const range = (below + above) * step || 1n;
  const percent = (distance: bigint) => Number((distance * REAL * REAL) / range) / PERCENT;
  return {
    marks: Array.from({ length: Number(below + above) + 1 }, (_, index) => {
      const at = BigInt(index) * step;
      return { label: compact.format((bottom + at) / REAL), at: percent(at) };
    }),
    place: (value) => {
      const end = minorUnits(value);
      return end < 0n
        ? { from: percent(end - bottom), size: percent(-end) }
        : { from: percent(-bottom), size: percent(end) };
    },
  };
}
