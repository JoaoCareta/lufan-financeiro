import type { Page } from "@playwright/test";

/**
 * Troca a letra da página pela de quem não tem a Segoe UI: a Verdana, do Windows e do macOS, ou a DejaVu Sans, do Linux, as duas
 * com quase a mesma largura. Na máquina sem nenhuma delas, o espaço entre as letras completa a diferença.
 */
export const useWideFont = (page: Page) =>
  page.evaluate(() => {
    const family = 'Verdana, "DejaVu Sans", sans-serif';
    const context = document.createElement("canvas").getContext("2d");
    if (!context) throw new Error("O navegador não mede o texto.");
    context.font = `700 100px ${family}`;
    const sample = "Contas a receber 5.300,00";
    const missing = Math.max(0, 0.59 - context.measureText(sample).width / 100 / sample.length);
    const sheet = new CSSStyleSheet();
    sheet.replaceSync(`* { font-family: ${family} !important; letter-spacing: ${missing}em !important; }`);
    document.adoptedStyleSheets = [sheet];
  });
