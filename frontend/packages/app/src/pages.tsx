import type { JSX } from "react";
import { UserAdministration } from "@finance/access";
import { PartiesScreen } from "@finance/parties";
import type { Route } from "@finance/shared/navigation/routes";

/** Uma rota, uma tela: a página nova não compila até ter a dela. */
export function Screen({ route }: Readonly<{ route: Route }>): JSX.Element {
  switch (route.page) {
    case "parties":
      return <PartiesScreen partyId={route.partyId} editing={route.editing} />;
    case "access":
      return <UserAdministration />;
  }
}
