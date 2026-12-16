import { ApiError, refusalDetail, Status } from "@finance/shared/api/http";
import type { components } from "@finance/shared/api/schema";

type Schemas = components["schemas"];

export type PermissionKey = Schemas["PermissionKey"];
export type Rule = Schemas["DirectoryRule"];
export type AccessModule = Schemas["PermissionModule"];
export type Person = Schemas["DirectoryPerson"];
/** Linha da lista paginada de pessoas; o cadastro completo vem de `people/{id}`. */
export type PersonEntry = Schemas["PersonEntry"];
export type Profile = Schemas["DirectoryProfile"];
export type Directory = Schemas["DirectoryView"];
/** O cadastro inteiro, como a edição o exige: o campo que o contrato ganhar falta no editor até alguém o pôr lá. */
export type PersonInput = Omit<Schemas["UpdateDirectoryPerson"], "revision">;
export type ProfileInput = Omit<Schemas["UpdateDirectoryProfile"], "revision">;
export type DirectoryKind = "people" | "profiles";
export type Screen =
  | "people"
  | "newPerson"
  | "editPerson"
  | "deletePerson"
  | "profiles"
  | "newProfile"
  | "editProfile"
  | "deleteProfile"
  | "history";

export function profileName(directory: Directory, person: Pick<Person, "profileId">): string | undefined {
  return directory.profiles.find((p) => p.id === person.profileId)?.name;
}

/** O papel da pessoa na empresa: administrador, o perfil dela ou nenhum dos dois. */
export function accessRole(directory: Directory, person: Pick<Person, "administrator" | "profileId">): string {
  return person.administrator ? "Administrador" : (profileName(directory, person) ?? "Sem perfil");
}

/** Os módulos que se concedem: administrar pessoas não é permissão de perfil, e sim o tipo de acesso Administrador. */
export function grantableModules(directory: Directory): AccessModule[] {
  return directory.modules.filter((module) => module.id !== "admin");
}

export const moduleOptions = (module: AccessModule) => [...module.actions, ...module.fields];

/**
 * A caixa [key] do [module] marcada ou desmarcada: marcar traz junto o que ela exige (`requires`), e desmarcar tira as
 * caixas que a exigem.
 */
export function toggledRight(module: AccessModule, rights: PermissionKey[], key: PermissionKey): PermissionKey[] {
  const options = moduleOptions(module);
  if (rights.includes(key))
    return rights.filter((right) => right !== key && !options.some((o) => o.key === right && o.requires.includes(key)));
  const required = options.find((option) => option.key === key)?.requires ?? [];
  return [...rights, key, ...required.filter((right) => !rights.includes(right))];
}

const named = new Intl.ListFormat("pt-BR", { type: "conjunction" });
const quoted = (label: string) => `“${label}”`;

/**
 * Por que uma caixa marca outras: uma frase para cada permissão do [module] que exige mais do que a consulta, a primeira
 * ação dele.
 */
export function requirementHints(module: AccessModule): string[] {
  const options = moduleOptions(module);
  return options
    .filter((option) => option.requires.some((key) => key !== module.actions[0].key))
    .map((option) => {
      const required = options.filter((o) => option.requires.includes(o.key)).map((o) => quoted(o.label));
      return (
        `${quoted(option.label)} pede ${named.format(required)}: ` +
        "marcar uma caixa marca também o que ela pede, e desmarcar tira o que depende dela."
      );
    });
}

/** Troca a regra pessoal de uma permissão; sem decisão, vale o perfil. */
export function applyRule(rules: Rule[], key: PermissionKey, decision?: Rule["decision"]): Rule[] {
  const remaining = rules.filter((rule) => rule.key !== key);
  return decision ? [...remaining, { key, decision }] : remaining;
}

/** O que o perfil concede sem regra pessoal nenhuma. */
export function inherited(directory: Directory, profileId: string | null, key: PermissionKey): boolean {
  return directory.profiles.some((profile) => profile.id === profileId && profile.rights.includes(key));
}

/** Marcado quando a regra pessoal permite ou, sem regra, quando o perfil concede ([base]). */
export function isAllowed(rules: Rule[], key: PermissionKey, base: boolean): boolean {
  const rule = rules.find((r) => r.key === key);
  return rule ? rule.decision === "allow" : base;
}

/** Grava só a diferença para o perfil: voltar ao que ele concede remove a regra pessoal. */
export function setAllowed(rules: Rule[], key: PermissionKey, value: boolean, base: boolean): Rule[] {
  if (value === base) return applyRule(rules, key);
  return applyRule(rules, key, value ? "allow" : "deny");
}

/**
 * A caixa [key] do cadastro da pessoa marcada ou desmarcada: como no perfil ([toggledRight]), marcar traz o que ela exige e
 * desmarcar tira o que a exige; só muda a regra das caixas que mudaram, sobre o que o perfil concede ([base]).
 */
export function toggledRules(
  module: AccessModule,
  rules: Rule[],
  key: PermissionKey,
  base: (key: PermissionKey) => boolean,
): Rule[] {
  const keys = moduleOptions(module).map((option) => option.key);
  const before = keys.filter((k) => isAllowed(rules, k, base(k)));
  const after = toggledRight(module, before, key);
  return keys
    .filter((k) => before.includes(k) !== after.includes(k))
    .reduce((next, k) => setAllowed(next, k, after.includes(k), base(k)), rules);
}

/**
 * Mensagem de um comando recusado: o motivo do domínio quando o servidor o manda (perfil com o mesmo nome, login ou e-mail
 * em uso, senha recusada, permissão sem o que ela exige); o texto da tela só quando ele não vem.
 */
export function administrationError(error: unknown, kind: DirectoryKind): string {
  const status = error instanceof ApiError ? error.status : undefined;
  if (status === Status.UNAVAILABLE && kind === "people")
    return "O servidor não confirmou a operação. Confira o cadastro antes de tentar novamente. Se o problema persistir, peça à administração para verificar o serviço de identidades.";
  if (status === Status.UNAUTHORIZED || status === Status.FORBIDDEN) return "Acesso negado.";
  const refusal = status === undefined ? undefined : refusals[status];
  if (refusal === undefined) return "O servidor não confirmou a operação. Confira os dados antes de reenviar.";
  return refusalDetail(error as ApiError, refusal);
}

const refusals: Record<number, string | undefined> = {
  [Status.CONFLICT]:
    "Os dados mudaram ou já existe um cadastro com essas informações. Confira o cadastro atual antes de salvar novamente.",
  [Status.BAD_REQUEST]: "Confira os dados informados e tente novamente.",
  [Status.NOT_FOUND]: "O cadastro não existe mais. Recarregue os cadastros para ver a lista atual.",
};
