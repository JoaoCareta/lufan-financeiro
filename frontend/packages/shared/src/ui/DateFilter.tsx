import { useState, type ReactNode } from "react";

type Period = { from?: string; until?: string };
type Props = {
  /** As datas da consulta que está na tela. */
  from: string;
  until: string;
  /** O servidor recusou o período. */
  refused: boolean;
  /** As duas datas são obrigatórias. Sem isto, a que falta fica a critério do servidor. */
  required?: boolean;
  choose: (period: Period) => void;
  children?: ReactNode;
};

/** O período de uma consulta, que só vale no botão: a data digitada pela metade não é consulta. */
export function DateFilter({ from, until, refused, required, choose, children }: Readonly<Props>) {
  const [typed, setTyped] = useState<Period>({});
  const shown = { from, until, ...typed };
  const field = (key: keyof Period) => ({
    type: "date",
    required,
    value: shown[key],
    "aria-invalid": refused,
    onChange: (e: React.ChangeEvent<HTMLInputElement>) => setTyped({ ...typed, [key]: e.target.value }),
  });
  return (
    <form
      role="search"
      className="filters"
      // A consulta não é um cadastro por salvar: a pergunta de quem sai não vale para ela.
      onChange={(e) => e.stopPropagation()}
      onSubmit={(e) => {
        e.preventDefault();
        setTyped({});
        choose({ from: shown.from || undefined, until: shown.until || undefined });
      }}
    >
      <label>
        De
        <input {...field("from")} />
      </label>
      <label>
        Até
        <input {...field("until")} />
      </label>
      <button type="submit">Mostrar período</button>
      {children}
    </form>
  );
}
