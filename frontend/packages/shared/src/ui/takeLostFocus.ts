/** Leva o foco para o que entrou na tela quando o que saiu o levou junto; quem está em outro controle continua nele. */
export function takeLostFocus(element: HTMLElement | null, options?: FocusOptions) {
  if (document.activeElement === document.body) element?.focus(options);
}
