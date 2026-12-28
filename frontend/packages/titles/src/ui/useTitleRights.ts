import { usePermission } from "@finance/shared/session/CompanySession";
import { kinds, type TitleKind } from "../domain/title";

/** O que a pessoa faz com os títulos da natureza, além de consultar. */
export function useTitleRights(kind: TitleKind) {
  const writes = usePermission(kinds[kind].write);
  const settles = usePermission(kinds[kind].settle);
  return { writes, settles };
}
