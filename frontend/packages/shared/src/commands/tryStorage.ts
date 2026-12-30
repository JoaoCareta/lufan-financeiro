/**
 * Usa o armazenamento do navegador, que pode estar bloqueado (qualquer uso lança) ou cheio (a gravação lança). Ele só guarda o
 * que sobrevive a uma recarga: sem ele, a tela segue com o que tem na memória. Todo uso dele passa por aqui.
 */
export function tryStorage<T>(action: () => T): T | undefined {
  try {
    return action();
  } catch {
    return undefined;
  }
}

/** Guarda [text] só nesta aba, codificado, como as intenções dos comandos. Sem o armazenamento, nada fica guardado. */
export function storeInTab(key: string, text: string) {
  tryStorage(() => sessionStorage.setItem(key, encodeURIComponent(text)));
}

/** Lê o texto guardado nesta aba e o apaga: ele vale uma vez só. O que não se decodifica não vale. */
export function takeFromTab(key: string): string | undefined {
  return tryStorage(() => {
    const stored = sessionStorage.getItem(key);
    sessionStorage.removeItem(key);
    return stored === null ? undefined : decodeURIComponent(stored);
  });
}
