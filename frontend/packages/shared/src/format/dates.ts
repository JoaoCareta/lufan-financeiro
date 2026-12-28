/** Data e hora curtas no fuso da empresa: `27/11/2026, 09:30`. */
export function formatDateTime(instant: string, timeZone: string, seconds = false): string {
  return new Intl.DateTimeFormat("pt-BR", {
    timeZone,
    dateStyle: "short",
    timeStyle: seconds ? "medium" : "short",
  }).format(new Date(instant));
}

/** Data civil de hoje na empresa, no formato dos campos `date`: `2026-11-28`. */
export function todayIn(timeZone: string, now = new Date()): string {
  return new Intl.DateTimeFormat("sv-SE", { timeZone }).format(now);
}

/** Data civil `2026-12-01` como a interface mostra: `01/12/2026`. Outros textos passam sem mudança. */
export function formatDate(civil: string): string {
  const [year, month, day] = civil.split("-");
  return day && /^\d{4}-\d{2}-\d{2}$/.test(civil) ? day + "/" + month + "/" + year : civil;
}

/** Mês `2027-01` como a interface mostra: `01/2027`. Outros textos passam sem mudança. */
export const formatMonth = (month: string) => month.replace(/^(\d{4})-(\d{2})$/, "$2/$1");
