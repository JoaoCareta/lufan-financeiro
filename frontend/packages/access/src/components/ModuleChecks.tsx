import React from "react";
import { moduleOptions, requirementHints, type AccessModule, type PermissionKey } from "../domain/administration";

/**
 * As permissões em caixas, por módulo, com "Marcar todos" em cada um. Quem usa diz o que está marcado e o que muda; a caixa
 * que exige outras explica isso acima delas.
 */
export function ModuleChecks({
  modules,
  checked,
  toggle,
  toggleAll,
}: Readonly<{
  modules: AccessModule[];
  checked: (key: PermissionKey) => boolean;
  toggle: (module: AccessModule, key: PermissionKey) => void;
  /** Marca ou desmarca todas as chaves do módulo. */
  toggleAll: (keys: PermissionKey[], value: boolean) => void;
}>) {
  return modules.map((module) => {
    const keys = moduleOptions(module).map((option) => option.key);
    const marked = keys.filter(checked).length;
    const all = marked === keys.length;
    const groups = [
      { heading: "Ações", options: module.actions },
      { heading: "Informações visíveis nesta tela", options: module.fields },
    ].filter(({ options }) => options.length > 0);
    return (
      <details key={module.id}>
        <summary>
          {module.name} · {marked} de {keys.length} marcadas
        </summary>
        {requirementHints(module).map((hint) => (
          <p key={hint} className="ua-hint">
            {hint}
          </p>
        ))}
        <label className="ua-check ua-all">
          <input type="checkbox" checked={all} onChange={() => toggleAll(keys, !all)} />
          {all ? "Desmarcar todos" : "Marcar todos"} · {module.name}
        </label>
        {groups.map(({ heading, options }) => (
          <fieldset key={heading}>
            <legend>{heading}</legend>
            <div className="ua-checks">
              {options.map((option) => (
                <label key={option.key}>
                  <input
                    type="checkbox"
                    aria-label={module.name + " · " + option.label}
                    checked={checked(option.key)}
                    onChange={() => toggle(module, option.key)}
                  />
                  {option.label}
                </label>
              ))}
            </div>
          </fieldset>
        ))}
      </details>
    );
  });
}
