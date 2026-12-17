import type { components } from "@finance/shared/api/schema";

export type Party = components["schemas"]["Party"];
export type PartyRole = components["schemas"]["PartyRole"];

/** O papel novo do contrato não compila até ter nome aqui. */
const roleNames: Record<PartyRole, string> = { customer: "Cliente", supplier: "Fornecedor", employee: "Colaborador" };

/** Os papéis para escolher, com o nome de cada um. */
export const roleOptions = (Object.keys(roleNames) as PartyRole[]).map((value) => ({ value, label: roleNames[value] }));

export const rolesText = (roles: PartyRole[]) => roles.map((role) => roleNames[role]).join(", ");

export const situationText = (active: boolean) => (active ? "Ativo" : "Inativo");

const CPF = /^(\w{3})(\w{3})(\w{3})(\w{2})$/;
const CNPJ = /^(\w{2})(\w{3})(\w{3})(\w{4})(\w{2})$/;

/** O documento como se escreve: o servidor o guarda sem pontuação, e o CNPJ pode ter letras. */
export const documentText = (document: string) => document.replace(CPF, "$1.$2.$3-$4").replace(CNPJ, "$1.$2.$3/$4-$5");

/** O que a lista mostra; em branco, o campo não filtra. */
export type PartyFilter = { search: string; role: string; active: string };

export const NO_FILTER: PartyFilter = { search: "", role: "", active: "" };

export const isFiltered = (filter: PartyFilter) => Object.values(filter).some((value) => value.trim() !== "");
