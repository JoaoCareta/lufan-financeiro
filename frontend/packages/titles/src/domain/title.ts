import type { components } from "@finance/shared/api/schema";
import { minorUnits, money } from "@finance/shared/format/money";
import type { Action } from "@finance/shared/session/CompanySession";

type Schemas = components["schemas"];
export type Title = Schemas["Title"];
/** Uma parcela do lançamento, como a ficha das irmãs a mostra. */
export type TitleInstallment = Schemas["TitleInstallment"];
export type TitlePage = Schemas["TitlePage"];
export type TitleTotals = Schemas["TitleTotals"];
/** A ficha: o título, as parcelas do mesmo lançamento e as liquidações dele. */
export type TitleDetails = Schemas["TitleRecord"];
type Status = Schemas["TitleStatus"];

/** O que a empresa deve e o que devem a ela: a mesma tela, com estes textos e permissões. */
export type TitleKind = "payable" | "receivable";
type KindTexts = {
  /** A página, que é também o caminho da natureza no servidor. */
  page: "payables" | "receivables";
  write: Action;
  settle: Action;
  /** Os papéis de quem pode estar no título, e a natureza da conta do plano. */
  roles: readonly [Schemas["PartyRole"], Schemas["PartyRole"]?];
  nature: Schemas["ChartNature"];
  party: string;
  partyRequired: boolean;
  searchParty: string;
  issue: string;
  newTitle: string;
  edit: string;
  noAccounts: string;
  nothingOpen: string;
  /** Para onde vai o dinheiro da liquidação, e o que o estorno faz com ele. */
  cash: string;
  returned: string;
};

export const kinds: Record<TitleKind, KindTexts> = {
  payable: {
    page: "payables",
    write: "payables.write",
    settle: "payables.settle",
    roles: ["supplier", "employee"],
    nature: "expense",
    party: "Parceiro",
    partyRequired: false,
    searchParty: "Buscar parceiro",
    issue: "Lançar conta a pagar",
    newTitle: "Nova conta a pagar",
    edit: "Editar conta a pagar",
    noAccounts: "Não há conta de despesa ativa no Plano de contas.",
    nothingOpen: "Nenhuma conta a pagar em aberto.",
    cash: "Sai do caixa:",
    returned: "voltam para",
  },
  receivable: {
    page: "receivables",
    write: "receivables.write",
    settle: "receivables.settle",
    roles: ["customer"],
    nature: "revenue",
    party: "Cliente",
    partyRequired: true,
    searchParty: "Buscar cliente",
    issue: "Lançar conta a receber",
    newTitle: "Nova conta a receber",
    edit: "Editar conta a receber",
    noAccounts: "Não há conta de receita ativa no Plano de contas.",
    nothingOpen: "Nenhuma conta a receber em aberto.",
    cash: "Entra no caixa:",
    returned: "saem de",
  },
};

/** A situação nova do contrato não compila até ter nome aqui. */
const statusNames: Record<Status, string> = { open: "Em aberto", settled: "Liquidado", cancelled: "Cancelado" };

/** O vencido continua em aberto, e é isso que mais importa dizer dele. */
export const statusText = ({ status, overdue }: Pick<Title, "status" | "overdue">) =>
  overdue ? "Vencido" : statusNames[status];

/** Qual das parcelas é esta. */
export const installmentText = ({ installment, installments }: Pick<Title, "installment" | "installments">) =>
  installments > 1 ? `${installment} de ${installments}` : "Única";

/** O que falta pagar ou receber. O servidor ainda diz o saldo de antes no cancelado, de que não falta nada. */
export const balanceText = ({ status, balance }: Pick<Title, "status" | "balance">) =>
  status === "cancelled" ? "Nenhum" : money(balance);

/** Há liquidação de pé: o valor não muda, e o título não se cancela. */
export const isPartlySettled = ({ amount, balance }: Title) => minorUnits(balance) !== minorUnits(amount);

/** O que a lista mostra. Em branco, o campo não filtra. */
export type TitleFilter = {
  search: string;
  /** "overdue" são os vencidos: em aberto, com o vencimento antes de hoje. */
  status: string;
  from: string;
  until: string;
  /** O nome do escolhido fica com ele, aqui e na conta: a busca pode tirá-lo das opções, e a leitura delas pode falhar. */
  party: Option;
  /** Só muda as opções de [party], e não a lista. */
  partySearch: string;
  account: Option;
};
export type Option = { value: string; label: string };
const NONE: Option = { value: "", label: "" };

const OVERDUE = "overdue";
export const statusOptions: Option[] = [
  { value: "open", label: "Em aberto" },
  { value: OVERDUE, label: "Vencidos" },
  { value: "settled", label: "Liquidados" },
  { value: "cancelled", label: "Cancelados" },
];

/** A lista abre no que ainda se paga ou se recebe. */
export const OPEN_TITLES: TitleFilter = {
  search: "",
  status: "open",
  from: "",
  until: "",
  party: NONE,
  partySearch: "",
  account: NONE,
};

/** O filtro como a consulta o leva, só com o que foi preenchido. */
export function filterQuery({ status, party, search, from, until, account }: TitleFilter): string {
  const situation = status === OVERDUE ? { status: "open", overdue: "true" } : { status };
  const cited = { party: party.value, account: account.value };
  const chosen = Object.entries({ search: search.trim(), ...situation, from, until, ...cited });
  return new URLSearchParams(chosen.filter(([, value]) => value !== "")).toString();
}

export const isFiltered = (filter: TitleFilter) => filterQuery(filter) !== filterQuery(OPEN_TITLES);

/** As opções com a escolhida entre elas, mesmo quando a leitura não a traz: inativa, ou fora do que a busca achou. */
export const withChosen = (options: Option[] | null, chosen?: Option): Option[] => {
  const read = options ?? [];
  return !chosen?.value || read.some(({ value }) => value === chosen.value) ? read : [chosen, ...read];
};

/** A opção de [value], com o nome; em branco, nenhuma. */
export const optionOf = (options: Option[], value: string): Option => options.find((o) => o.value === value) ?? NONE;

/** O parceiro que o título já cita. */
export const partyOption = (party: Title["party"]): Option =>
  party ? { value: party.id, label: party.name + (party.active ? "" : " (inativo)") } : NONE;

/** A conta do plano, com o código na frente quando há. */
export const accountText = ({ code, name }: Title["account"]) => (code === null ? name : `${code} · ${name}`);

export const accountOption = (account: Title["account"]): Option => ({
  value: account.id,
  label: accountText(account) + (account.usable ? "" : " (inativa)"),
});

/** O que falta consultar para preencher um formulário; nulo quando não falta nada. */
export const missingReads = (purpose: string, missing: string[]) =>
  missing.length > 0
    ? `Para ${purpose}, você precisa consultar também ${missing.join(" e ")}. Fale com o administrador.`
    : null;

export const issuedText = ({ installments }: Title) =>
  installments > 1 ? `${installments} parcelas lançadas.` : "Título lançado.";

export const ALREADY_ISSUED =
  "Este lançamento já tinha sido gravado, e algum título dele mudou depois. " +
  "Confira na lista, que agora mostra também os cancelados, antes de lançar de novo.";

/** O aviso de quem liquida um título que outra liquidação já zerou. */
export const ALREADY_SETTLED = "Este título já está liquidado. A sua liquidação não foi registrada.";

/** O motivo do cancelamento e o do estorno. */
export const MAX_REASON = 500;

/** O que o cancelamento faz. */
export const cancellationEffect = ({ installments }: Title) =>
  "O título deixa de contar nos totais e não aceita mais edição nem liquidação. Ele continua no cadastro, com o motivo." +
  (installments > 1 ? " As outras parcelas não mudam." : "") +
  " O cancelamento não se desfaz.";
