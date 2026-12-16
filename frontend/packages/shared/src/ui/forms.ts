/** O primeiro campo que o navegador barra; lê `validity`, porque `:invalid` e `checkValidity` disparam outro `invalid`. */
export const firstInvalid = (form: HTMLFormElement) =>
  Array.from(form.elements).find(
    (el): el is HTMLInputElement | HTMLSelectElement =>
      (el instanceof HTMLInputElement || el instanceof HTMLSelectElement) && !el.validity.valid,
  );

/** Texto de um campo do formulário. Campo ausente (ou arquivo) vira texto vazio, nunca `[object File]`. */
export function formText(data: FormData, name: string): string {
  const value = data.get(name);
  return typeof value === "string" ? value : "";
}
