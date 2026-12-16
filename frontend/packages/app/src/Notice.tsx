/** Uma página sem tela a mostrar: o que houve, o que fazer e, com [again], o link que abre de novo o endereço atual. */
export type NoticeText = { title: string; hint?: string; again?: string };

export function Notice({ title, hint, again }: Readonly<NoticeText>) {
  return (
    <>
      <h1 className="workspace-status">{title}</h1>
      {hint && <p>{hint}</p>}
      {again && (
        <p>
          <a href={window.location.pathname + window.location.search}>{again}</a>
        </p>
      )}
    </>
  );
}
