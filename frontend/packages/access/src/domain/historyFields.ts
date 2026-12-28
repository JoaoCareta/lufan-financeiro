import { formatDate } from "@finance/shared/format/dates";
import { money } from "@finance/shared/format/money";

/** A alteração que o servidor grava em campos: `email=antes → depois;...`, só o que mudou. */
export const FIELDS = /^[A-Za-z]+=/;

const labels: Record<string, string> = {
  name: "Nome",
  login: "Login",
  email: "E-mail",
  profile: "Perfil",
  administrator: "Tipo de acesso",
  opening: "Saldo inicial",
  openedOn: "Data do saldo inicial",
  amount: "Valor",
};
const AMOUNTS = new Set(["opening", "amount"]);
const accessTypes: Record<string, string> = { true: "Administrador", false: "Personalizado" };
/** O valor como o servidor o grava. */
const AMOUNT = /^-?\d+\.\d{2}$/;
const ARROW = " → ";
/** O `%` e o `;` que o servidor codifica no texto, porque o `;` separa os campos. */
const ENCODED = /%(25|3B)/g;

/** `email= → julia@exemplo.test` vira `E-mail: (vazio) → julia@exemplo.test`; [named] dá o nome do perfil citado pelo id. */
export function historyFields(reason: string, named: (token: string) => string): string {
  return reason
    .split(";")
    .map((field) => {
      const cut = field.indexOf("=");
      if (cut < 0) return field;
      const key = field.slice(0, cut);
      const sides = field.slice(cut + 1).split(ARROW);
      return (labels[key] ?? key) + ": " + sides.map((side) => sideText(key, side, named)).join(ARROW);
    })
    .join(" · ");
}

function sideText(key: string, side: string, named: (token: string) => string): string {
  const text = side.replace(ENCODED, (code) => (code === "%25" ? "%" : ";"));
  if (!text) return "(vazio)";
  if (key === "administrator") return accessTypes[text] ?? text;
  if (key === "openedOn") return formatDate(text);
  if (AMOUNTS.has(key) && AMOUNT.test(text)) return money(text);
  return key === "profile" ? named(text) : text;
}
