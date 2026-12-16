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
