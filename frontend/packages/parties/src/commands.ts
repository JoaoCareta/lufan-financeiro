import type { ApiClient } from "@finance/shared/api/http";
import type { components } from "@finance/shared/api/schema";
import type { Party } from "./domain/party";
import { partyPath } from "./queries";

type Registration = components["schemas"]["CreateParty"];
type Edition = components["schemas"]["UpdateParty"];

/** O que se preenche de um parceiro: os mesmos campos no cadastro e na edição. */
export type PartyDetails = Omit<Edition, "active" | "revision">;

/** O mesmo `requestId` enviado de novo devolve o parceiro que já criou. */
export const registerParty = (api: ApiClient, party: Registration) => api<Party>("parties", "POST", party);

/** Grava o cadastro inteiro por cima, da revisão que a pessoa leu. */
export const editParty = (api: ApiClient, id: string, party: Edition) => api<Party>(partyPath(id), "PUT", party);
