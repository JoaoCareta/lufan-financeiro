import type { Locator } from "@playwright/test";

/**
 * Os valores que a coluna fixa cobre em parte: o texto começa embaixo dela e termina à vista. O sinal some, e um valor negativo
 * parece positivo. O que está todo embaixo dela não engana ninguém.
 */
export const cutValues = (box: Locator) =>
  box.evaluate((el) =>
    [...el.querySelectorAll("tbody tr")].flatMap((row) => {
      const edge = row.querySelector("th")?.getBoundingClientRect().right ?? 0;
      return [...row.querySelectorAll("td")].flatMap((cell) => {
        const range = document.createRange();
        range.selectNodeContents(cell);
        const { left, right } = range.getBoundingClientRect();
        return left < edge && right > edge ? [cell.textContent] : [];
      });
    }),
  );
