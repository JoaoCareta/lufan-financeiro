import { cleanup, configure } from "@testing-library/react";
import { afterEach, expect, vi } from "vitest";
import { unsaidTexts } from "./serverTexts";

/**
 * Nenhuma tela testada espera relógio: um findBy só aguarda trabalho de CPU (respostas simuladas, que resolvem na hora, e
 * renderização), às vezes em cadeia, como o cadastro que só é lido depois da lista de pessoas. Com a máquina carregada esse
 * trabalho fica dez vezes mais lento e passa de 1 s, o padrão; 5 s cobre isso com folga e cabe no limite do teste.
 */
configure({ asyncUtilTimeout: 5000 });

/** O jsdom ainda não abre `<dialog>` como janela modal. */
HTMLDialogElement.prototype.showModal ??= function (this: HTMLDialogElement) {
  this.open = true;
};
HTMLDialogElement.prototype.close ??= function (this: HTMLDialogElement) {
  this.open = false;
  this.dispatchEvent(new Event("close"));
};

/** O jsdom não desenha a página nem rola até um elemento. */
Element.prototype.scrollIntoView ??= function () {};

/** O jsdom não mede nada: quem observa um tamanho nunca é avisado. */
globalThis.ResizeObserver ??= class {
  observe() {}
  unobserve() {}
  disconnect() {}
};

/** Cada teste começa na raiz, sem estado de navegador nem globais substituídos. */
afterEach(() => {
  cleanup();
  // Antes de limpar o armazenamento, que um teste pode ter trocado por um bloqueado.
  vi.unstubAllGlobals();
  sessionStorage.clear();
  localStorage.clear();
  window.history.replaceState(null, "", "/");
  vi.useRealTimers();
  expect(unsaidTexts(), "O servidor não diz esta recusa: copie a frase do código dele").toEqual([]);
});
