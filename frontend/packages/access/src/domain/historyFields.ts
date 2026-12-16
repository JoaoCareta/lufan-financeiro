/** A alteração que o servidor grava em campos: `email=antes → depois;...`, só o que mudou. */
export const FIELDS = /^[A-Za-z]+=/;

const labels: Record<string, string> = {
  name: "Nome",
  login: "Login",
  email: "E-mail",
  profile: "Perfil",
  administrator: "Tipo de acesso",
};
const accessTypes: Record<string, string> = { true: "Administrador", false: "Personalizado" };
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
  return key === "profile" ? named(text) : text;
}
