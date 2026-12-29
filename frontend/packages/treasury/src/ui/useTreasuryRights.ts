import { usePermission } from "@finance/shared/session/CompanySession";

/** O que a pessoa pode na tesouraria. Gravar exige ver os saldos, que uma regra pessoal pode negar: o servidor também recusa. */
export function useTreasuryRights() {
  const balances = usePermission("treasury.data.balances");
  const writes = usePermission("treasury.write");
  const transfers = usePermission("treasury.transfer");
  return { balances, writes: balances && writes, transfers: balances && transfers };
}
