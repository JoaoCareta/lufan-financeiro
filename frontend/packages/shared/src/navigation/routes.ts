/**
 * Telas endereçáveis por URL. Os contextos navegam por estes objetos tipados, nunca por rótulos em português nem por
 * identificadores compostos em texto. `editing` é o formulário aberto: o do registro ou, sem o id, o de um novo. Ele está no
 * endereço para o Voltar sair dele e para o envio sem resposta reaparecer depois de uma recarga.
 */
export type Route =
  // O painel de um mês, `2026-11`; sem ele, o corrente.
  | { page: "dashboard"; month?: string }
  | { page: "parties"; partyId?: string; editing?: true }
  // `form` é o formulário aberto: o do registro `id` ou, sem ele, o de um novo.
  | { page: "chart"; form?: "group" | "account"; id?: string }
  // `titleId` sozinho é a ficha dele. `form` sem ele lança um título, e `settlementId` é a liquidação que se estorna.
  | {
      page: "payables" | "receivables";
      titleId?: string;
      form?: "title" | "settlement" | "cancellation" | "reversal";
      settlementId?: string;
    }
  // `accountId` sozinho é o extrato dela, no período `from` a `until`; com `form`, a conta que se edita ou a do estorno.
  | {
      page: "treasury";
      accountId?: string;
      form?: "account" | "transfer" | "reversal";
      transferId?: string;
      from?: string;
      until?: string;
    }
  // Sem `regime`, por competência. `period` é um ano, `2026`, ou um mês, `2026-11`; sem ele, o ano corrente.
  | { page: "incomeStatement"; regime?: "cash"; period?: string }
  // As duas datas do período ou, sem elas, o mês corrente.
  | { page: "cashFlow"; from?: string; until?: string }
  | { page: "access" };

export type Page = Route["page"];

/** Abre a tela. Com [replace], ela fica no lugar da atual no histórico, como quando um formulário fecha: o Voltar não o reabre. */
export type Navigate = (route: Route, replace?: boolean) => void;

/** O endereço da tela, só com os parâmetros preenchidos. */
export function toSearch(route: Route): string {
  const params = new URLSearchParams();
  for (const [key, value] of Object.entries(route)) if (value !== undefined) params.set(key, String(value));
  return "?" + params.toString();
}
