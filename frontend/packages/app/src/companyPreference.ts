/** Última empresa escolhida pela pessoa neste navegador. */
const key = (accountId: string) => "finance.company." + accountId;

type Choice = { id: string };

/**
 * O navegador guarda só o id de uma empresa liberada pelo servidor, e o valor lido só vale se a empresa ainda estiver
 * liberada: um valor adulterado no armazenamento nunca seleciona uma empresa.
 */
export function rememberedCompany<T extends Choice>(accountId: string, companies: readonly T[]): T | undefined {
  const last = localStorage.getItem(key(accountId));
  return companies.find((company) => company.id === last);
}

export function rememberCompany(accountId: string, companies: readonly Choice[], companyId: string) {
  const company = companies.find((candidate) => candidate.id === companyId);
  if (company) localStorage.setItem(key(accountId), company.id);
}

export function forgetCompany(accountId: string) {
  localStorage.removeItem(key(accountId));
}
