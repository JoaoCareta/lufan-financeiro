import {
  grantableModules,
  inherited,
  isAllowed,
  setAllowed,
  toggledRules,
  type Directory,
  type PermissionKey,
  type Rule,
} from "../domain/administration";
import { ModuleChecks } from "./ModuleChecks";

/**
 * Permissões por módulo da pessoa. Já vêm marcadas as que o perfil concede ([inherited]); marcar ou desmarcar grava apenas
 * a diferença em relação a ele.
 */
export function Rules({
  directory,
  rules,
  profileId,
  change,
}: Readonly<{
  directory: Directory;
  rules: Rule[];
  profileId: string | null;
  change: (rules: Rule[]) => void;
}>) {
  const base = (key: PermissionKey) => inherited(directory, profileId, key);
  return (
    <section className="ua-block">
      <h3>Permissões por módulo</h3>
      <p className="ua-hint">
        Vêm marcadas as permissões do perfil escolhido. Marque ou desmarque para ajustar só este usuário.
      </p>
      <ModuleChecks
        modules={grantableModules(directory)}
        checked={(key) => isAllowed(rules, key, base(key))}
        toggle={(module, key) => change(toggledRules(module, rules, key, base))}
        toggleAll={(keys, value) => change(keys.reduce((next, key) => setAllowed(next, key, value, base(key)), rules))}
      />
    </section>
  );
}
