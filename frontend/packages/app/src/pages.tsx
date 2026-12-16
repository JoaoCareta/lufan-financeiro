import type { ReactNode } from "react";
import { UserAdministration } from "@finance/access";
import type { Page } from "@finance/shared/navigation/routes";

/** Uma rota, uma tela. Só entra aqui a tela que o menu oferece. */
export const screens: Partial<Record<Page, () => ReactNode>> = {
  access: () => <UserAdministration />,
};
