/** No lugar do formulário, o que a pessoa precisa pedir ao administrador para o preencher. */
export function MissingReads({ text, cancel }: Readonly<{ text: string; cancel: () => void }>) {
  return (
    <div className="empty">
      <p>{text}</p>
      <button type="button" onClick={cancel}>
        Voltar
      </button>
    </div>
  );
}
