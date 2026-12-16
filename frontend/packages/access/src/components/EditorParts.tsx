import React, { useId, useState } from "react";
import type { Directory } from "../domain/administration";

export type EditorProps<T> = {
  directory: Directory;
  busy: boolean;
  onCancel: () => void;
  onSave: (data: T) => void;
};

export function EditorActions({
  busy,
  onCancel,
  label,
}: Readonly<{ busy: boolean; onCancel: () => void; label: string }>) {
  return (
    <div className="ua-tools">
      <button className="ua-primary" type="submit" disabled={busy}>
        {busy ? "Salvando…" : label}
      </button>
      <button type="button" disabled={busy} onClick={onCancel}>
        Cancelar
      </button>
    </div>
  );
}

/** Campos que o servidor recusou e como avisar que um deles mudou. */
export type FieldRefusal = { fields: string[]; edited: (field: string) => void };

/**
 * A validação do navegador com a mensagem anunciada quando ele recusa o valor. O campo que o servidor recusou também fica
 * marcado, até mudar; o motivo está no aviso da tela.
 */
export function PersonField({
  label,
  help,
  error,
  refusal,
  ...input
}: Readonly<
  React.ComponentProps<"input"> & { name: string; label: string; help?: string; error: string; refusal: FieldRefusal }
>) {
  const [invalid, setInvalid] = useState(false);
  const description = useId();
  return (
    <div>
      <label>
        {label}
        <input
          {...input}
          aria-invalid={invalid || refusal.fields.includes(input.name) || undefined}
          aria-describedby={description}
          onInvalid={() => setInvalid(true)}
          onInput={(e) => {
            setInvalid(!e.currentTarget.validity.valid && invalid);
            refusal.edited(input.name);
          }}
        />
      </label>
      <div id={description}>
        {help && <small>{help}</small>}
        {invalid && (
          <span className="ua-field-error" role="alert">
            {error}
          </span>
        )}
      </div>
    </div>
  );
}
