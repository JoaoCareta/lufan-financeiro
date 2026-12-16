import { tryStorage } from "@finance/shared/commands/tryStorage";

/**
 * A empresa aberta nesta aba fica no `sessionStorage`: recarregar a aba não troca de empresa. A última escolhida no navegador
 * fica no `localStorage` e só vale para a aba que ainda não tem a sua.
 */
const key = (accountId: string) => "finance.company." + accountId;

/**
 * O navegador guarda só o id de uma empresa liberada pelo servidor, e o valor lido só vale se a empresa ainda estiver
 * liberada: um valor adulterado no armazenamento nunca seleciona uma empresa.
 */
export function rememberedCompany<T extends { id: string }>(accountId: string, companies: readonly T[]): T | undefined {
  const released = (stored: () => string | null) => {
    const last = tryStorage(stored);
    return companies.find(({ id }) => id === last);
  };
  return released(() => sessionStorage.getItem(key(accountId))) ?? released(() => localStorage.getItem(key(accountId)));
}

/** A empresa aberta passa a ser a desta aba. */
export function keepInTab(accountId: string, companyId: string) {
  tryStorage(() => sessionStorage.setItem(key(accountId), companyId));
}

/** A empresa escolhida passa a ser também a das abas novas. */
export function rememberCompany(accountId: string, companyId: string) {
  tryStorage(() => localStorage.setItem(key(accountId), companyId));
}

export function forgetCompany(accountId: string) {
  tryStorage(() => sessionStorage.removeItem(key(accountId)));
  tryStorage(() => localStorage.removeItem(key(accountId)));
}
