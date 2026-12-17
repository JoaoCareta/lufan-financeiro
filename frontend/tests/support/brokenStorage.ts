import { vi } from "vitest";

/** O armazenamento do navegador que falha: bloqueado, qualquer uso lança; cheio, só a gravação. */
export const brokenStorage: [string, () => void][] = [
  [
    "bloqueado",
    () => {
      const blocked = new Proxy({} as Storage, {
        get() {
          throw new DOMException("Armazenamento bloqueado", "SecurityError");
        },
      });
      vi.stubGlobal("sessionStorage", blocked);
      vi.stubGlobal("localStorage", blocked);
    },
  ],
  [
    "cheio",
    () => {
      vi.spyOn(Storage.prototype, "setItem").mockImplementation(() => {
        throw new DOMException("Sem espaço", "QuotaExceededError");
      });
    },
  ],
];
