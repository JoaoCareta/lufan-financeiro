import type { Locator } from "@playwright/test";

/**
 * Os valores que se veem pela metade, embaixo da coluna fixa ou na borda direita da caixa: sem o sinal ou sem algarismos, um
 * número parece outro. O que está todo escondido não engana ninguém. Sem nenhum valor inteiro à vista, a falha diz isso.
 */
export const cutValues = (box: Locator) =>
  box.evaluate((el) => {
    const end = el.getBoundingClientRect().left + el.clientLeft + el.clientWidth;
    const values = [...el.querySelectorAll("tbody tr")].flatMap((row) => {
      const start = row.querySelector("th")?.getBoundingClientRect().right ?? 0;
      return [...row.querySelectorAll("td")]
        .filter((cell) => cell.textContent !== "")
        .map((cell) => {
          const range = document.createRange();
          range.selectNodeContents(cell);
          const { left, right } = range.getBoundingClientRect();
          return { text: cell.textContent, whole: left >= start && right <= end, seen: right > start && left < end };
        });
    });
    if (!values.some(({ whole }) => whole)) return ["nenhum valor inteiro à vista"];
    return values.filter(({ whole, seen }) => seen && !whole).map(({ text }) => text);
  });
