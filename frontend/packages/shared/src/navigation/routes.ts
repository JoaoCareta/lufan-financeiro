/**
 * Telas endereçáveis por URL. Os contextos navegam por estes objetos tipados, nunca por rótulos em português nem por
 * identificadores compostos em texto.
 */
export type Route = { page: "parties"; partyId?: string } | { page: "access" };

export type Page = Route["page"];
export type Navigate = (route: Route) => void;
