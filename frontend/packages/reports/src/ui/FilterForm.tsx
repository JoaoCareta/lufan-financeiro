import type { ReactNode } from "react";

type Props = {
  /** O botão que faz a escolha valer. */
  button: string;
  /** Por que o servidor recusou o que se pediu. */
  refusal: string | null;
  choose: () => void;
  children: ReactNode;
};

/** O filtro de um relatório. Só vale no botão: o campo preenchido pela metade não é consulta. */
export const FilterForm = ({ button, refusal, choose, children }: Readonly<Props>) => (
  <form
    role="search"
    className="filters"
    // A consulta não é um cadastro por salvar: a pergunta de quem sai não vale para ela.
    onChange={(e) => e.stopPropagation()}
    onSubmit={(e) => {
      e.preventDefault();
      choose();
    }}
  >
    {children}
    <button type="submit">{button}</button>
    {refusal !== null && (
      <p role="alert" className="field-refusal">
        {refusal}
      </p>
    )}
  </form>
);

/** O navegador sem campo de mês o mostra como texto, e o título diz como escrevê-lo. */
export const MonthField = (field: Readonly<Omit<React.ComponentProps<"input">, "type" | "pattern" | "title">>) => (
  <label>
    Mês
    <input type="month" pattern="\d{4}-\d{2}" title="Escreva o mês como 2026-11" {...field} />
  </label>
);
