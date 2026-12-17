import { takeLostFocus } from "@finance/shared/ui/takeLostFocus";

/** Uma página sem tela a mostrar: o que houve, o que fazer e, com [again], o link que abre de novo o endereço atual. */
export type NoticeText = { title: string; hint?: string; again?: string };

export const LOADING: NoticeText = { title: "Carregando…" };
export const OFFLINE: NoticeText = {
  title: "Sem conexão com o servidor",
  hint: "A tela volta sozinha quando ele responder.",
};

export function Notice({ title, hint, again }: Readonly<NoticeText>) {
  const heading = <h1 className="workspace-status">{title}</h1>;
  // Carregar é passageiro: não interrompe o leitor de tela nem pega o foco.
  if (title === LOADING.title) return heading;
  return (
    <div className="notice" role="alert" tabIndex={-1} ref={takeLostFocus}>
      {heading}
      {hint && <p>{hint}</p>}
      {again && (
        <p>
          <a href={window.location.pathname + window.location.search}>{again}</a>
        </p>
      )}
    </div>
  );
}
