import type { JSX } from "react";
import { UserAdministration } from "@finance/access";
import { ChartScreen } from "@finance/chart";
import { PartiesScreen } from "@finance/parties";
import { TreasuryScreen } from "@finance/treasury";
import type { Route } from "@finance/shared/navigation/routes";

/** Uma rota, uma tela: a página nova não compila até ter a dela. */
export function Screen({ route }: Readonly<{ route: Route }>): JSX.Element {
  switch (route.page) {
    case "parties":
      return <PartiesScreen partyId={route.partyId} editing={route.editing} />;
    case "chart":
      return <ChartScreen form={route.form} id={route.id} />;
    case "treasury":
      return <TreasuryScreen route={route} />;
    case "access":
      return <UserAdministration />;
  }
}
