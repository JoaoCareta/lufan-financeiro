import { formatDate } from "@finance/shared/format/dates";
import { moduleOptions, type AccessModule } from "./administration";
import { FIELDS, historyFields } from "./historyFields";

/**
 * Rótulos do histórico de acessos (`access_audit.action`); o que não estiver aqui usa o nome da permissão no catálogo
 * ("Parceiros · Consultar").
 */
const historyLabels: Record<string, string> = {
  "account.create": "Cadastrou pessoa",
  "account.update": "Alterou pessoa",
  "account.remove": "Removeu pessoa",
  "account.password.reset": "Redefiniu senha",
  "admin.grant": "Tornou administrador",
  "admin.revoke": "Retirou administrador",
  "profile.create": "Criou perfil",
  "profile.update": "Alterou perfil",
  "profile.remove": "Removeu perfil",
  "access.rule": "Alterou regra de acesso",
  "access.profile": "Trocou o perfil",
  "context.read": "Tentou entrar no Financeiro",
  "parties.deactivate": "Inativou parceiro",
  "chart.group.deactivate": "Inativou grupo de contas",
  "chart.account.deactivate": "Inativou conta do plano",
  "treasury.account.deactivate": "Inativou conta financeira",
  "treasury.opening.change": "Mudou o saldo inicial",
  "treasury.transfer.create": "Transferiu entre contas",
  "treasury.transfer.reverse": "Estornou transferência",
  "titles.issue": "Lançou título",
  "titles.edit": "Editou título",
  "titles.cancel": "Cancelou título",
  "titles.settle": "Liquidou título",
  "titles.settlement.reverse": "Estornou liquidação",
};

/** A ação como a tela a diz; a que nem a tela nem o catálogo conhecem aparece como foi gravada. */
export function historyLabel(action: string, modules: AccessModule[]): string {
  return historyLabels[action] ?? catalogLabel(action, modules) ?? action;
}

function catalogLabel(key: string, modules: AccessModule[]): string | undefined {
  for (const module of modules) {
    const permission = moduleOptions(module).find((option) => option.key === key);
    if (permission) return `${module.name} · ${permission.label}`;
  }
  // Sem o módulo aberto, o servidor grava a chave dele.
  const module = modules.find((m) => m.id === key);
  return module && `Tentou acessar o módulo ${module.name} inteiro`;
}

/** Negativas iguais no mesmo minuto chegam somadas: "Negado (12 vezes)". */
export function historyResult(result: string, occurrences: number): string {
  if (result !== "denied") return "Permitido";
  return occurrences > 1 ? `Negado (${occurrences} vezes)` : "Negado";
}

/**
 * O que troca ids por nomes no histórico: a empresa, o diretório e o que o servidor nomeia ([cited]): as pessoas e os registros
 * citados e os perfis que já não estão no diretório.
 */
export type HistoryNames = {
  company: string;
  cited: Record<string, string>;
  profiles: { id: string; name: string }[];
  modules: AccessModule[];
};

/** Palavras que o servidor grava no motivo, como a tela as mostra. */
const words: Record<string, string> = {
  "-": "sem perfil",
  allow: "permitido",
  deny: "negado",
  inherit: "herdado",
};
const ID = /[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}/g;
const ONLY_ID = new RegExp("^" + ID.source + "$");
const ARROW = " → ";
/** A data que o servidor grava no meio do motivo: `Data 2026-01-20`. */
const DATE = /\b\d{4}-\d{2}-\d{2}\b/g;

function named(token: string, names: HistoryNames): string {
  const profile = names.profiles.find((p) => p.id === token);
  return profile?.name ?? names.cited[token] ?? catalogLabel(token, names.modules) ?? words[token] ?? token;
}

/** Um trecho inteiro com nome ou palavra própria (id, `allow`, `-`) troca por ela; no resto, só os ids citados trocam. */
function phrase(text: string, names: HistoryNames): string {
  const whole = named(text, names);
  return whole === text ? text.replace(ID, (id) => named(id, names)) : whole;
}

/**
 * O alvo sem a empresa e com nomes no lugar dos ids: `Maria · Parceiros · Consultar`. O id que o servidor não nomeia sai do
 * alvo; sem nada a mostrar, fica "—".
 */
export function historyTarget(target: string, names: HistoryNames): string {
  const parts = target.split("/");
  const own = parts[0] === names.company ? parts.slice(1) : parts;
  const shown = own.map((part) => phrase(part, names)).filter((part) => !ONLY_ID.test(part));
  return shown.join(" · ") || "—";
}

/**
 * O motivo como a tela mostra: a alteração do cadastro em campos ([historyFields]), a troca (`allow → deny`,
 * `- → {perfil}`) em palavras e nomes, e a data no formato da tela.
 */
export function historyReason(reason: string, names: HistoryNames): string {
  if (FIELDS.test(reason)) return historyFields(reason, (token) => named(token, names));
  return reason
    .split(ARROW)
    .map((side) =>
      phrase(
        side.replace(DATE, (date) => formatDate(date)),
        names,
      ),
    )
    .join(ARROW);
}
