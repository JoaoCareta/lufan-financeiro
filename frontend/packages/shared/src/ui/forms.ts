/** Texto de um campo do formulário. Campo ausente (ou arquivo) vira texto vazio, nunca `[object File]`. */
export function formText(data: FormData, name: string): string {
  const value = data.get(name);
  return typeof value === "string" ? value : "";
}
