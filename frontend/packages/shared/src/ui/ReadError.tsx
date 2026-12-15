import React from "react";

/** Falha de leitura com nova tentativa. Nenhum valor antigo ou zero aparece no lugar do dado ausente. */
export function ReadError({ message, retry }: Readonly<{ message: string; retry: () => void }>) {
  return (
    <div role="alert" className="read-error">
      <p>{message}</p>
      <button type="button" onClick={retry}>
        Tentar novamente
      </button>
    </div>
  );
}
