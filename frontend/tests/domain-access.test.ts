import { describe, expect, test } from "vitest";
import {
  accessRole,
  administrationError,
  applyRule,
  grantableModules,
  inherited,
  isAllowed,
  moduleOptions,
  profileName,
  requirementHints,
  setAllowed,
  toggledRight,
  toggledRules,
  type AccessModule,
  type Directory,
  type PermissionKey,
  type Rule,
} from "../packages/access/src/domain/administration";
import { ApiError } from "../packages/shared/src/api/http";
import { said } from "./support/serverTexts";

const OPEN = "parties.open";
const WRITE = "parties.write";
const CONTACTS = "parties.data.contacts";

const parties: AccessModule = {
  id: "parties",
  name: "Parceiros",
  actions: [
    { key: OPEN, label: "Consultar", requires: [] },
    { key: WRITE, label: "Cadastrar e alterar", requires: [OPEN, CONTACTS] },
  ],
  fields: [{ key: CONTACTS, label: "Documentos e contatos", requires: [OPEN] }],
};
const admin: AccessModule = {
  id: "admin",
  name: "Permissões",
  actions: [{ key: "admin.open", label: "Administrar pessoas", requires: [] }],
  fields: [],
};
const directory: Directory = {
  modules: [parties, admin],
  profiles: [
    { id: "leitor", name: "Consulta", description: "", rights: [OPEN], revision: 1, members: 0 },
    { id: "cadastro", name: "Cadastro", description: "", rights: [OPEN, WRITE, CONTACTS], revision: 1, members: 0 },
  ],
  peopleSource: "own",
};

describe("papel da pessoa", () => {
  test("é administrador, o perfil dela ou nenhum dos dois", () => {
    expect(profileName(directory, { profileId: "cadastro" })).toBe("Cadastro");
    expect(profileName(directory, { profileId: null })).toBeUndefined();
    expect(accessRole(directory, { administrator: true, profileId: "leitor" })).toBe("Administrador");
    expect(accessRole(directory, { administrator: false, profileId: "leitor" })).toBe("Consulta");
    expect(accessRole(directory, { administrator: false, profileId: "excluido" })).toBe("Sem perfil");
  });
});

describe("permissões por módulo", () => {
  test("administrar pessoas não se concede por módulo", () => {
    expect(grantableModules(directory)).toEqual([parties]);
    expect(moduleOptions(parties).map((option) => option.key)).toEqual([OPEN, WRITE, CONTACTS]);
  });

  test("marcar traz o que a caixa exige, sem repetir, e desmarcar tira o que a exige", () => {
    expect(toggledRight(parties, [], WRITE)).toEqual([WRITE, OPEN, CONTACTS]);
    expect(toggledRight(parties, [OPEN], WRITE)).toEqual([OPEN, WRITE, CONTACTS]);
    expect(toggledRight(parties, [], OPEN)).toEqual([OPEN]);
    expect(toggledRight(parties, [OPEN, WRITE, CONTACTS], WRITE)).toEqual([OPEN, CONTACTS]);
    expect(toggledRight(parties, [OPEN, WRITE, CONTACTS], CONTACTS)).toEqual([OPEN]);
    expect(toggledRight(parties, [OPEN, WRITE, CONTACTS], OPEN)).toEqual([]);
  });

  test("a chave de outro módulo, ou fora do catálogo, não muda", () => {
    expect(toggledRight(parties, ["admin.open", OPEN], OPEN)).toEqual(["admin.open"]);
    expect(toggledRight(parties, [OPEN], "admin.open")).toEqual([OPEN, "admin.open"]);
  });

  test("a dica sai do catálogo, só para a permissão que exige mais do que a consulta", () => {
    expect(requirementHints(parties)).toEqual([
      "“Cadastrar e alterar” pede “Consultar” e “Documentos e contatos”: marcar uma caixa marca também o que ela pede, e desmarcar tira o que depende dela.",
    ]);
    expect(requirementHints(admin)).toEqual([]);
  });
});

describe("regra pessoal", () => {
  const rules: Rule[] = [
    { key: OPEN, decision: "deny" },
    { key: WRITE, decision: "allow" },
  ];

  test("troca só a regra da própria permissão, e sem decisão a remove", () => {
    expect(applyRule(rules, OPEN, "allow")).toEqual([
      { key: WRITE, decision: "allow" },
      { key: OPEN, decision: "allow" },
    ]);
    expect(applyRule(rules, OPEN)).toEqual([{ key: WRITE, decision: "allow" }]);
    expect(applyRule(rules, CONTACTS)).toEqual(rules);
  });

  test("a regra decide; sem ela, vale o perfil", () => {
    expect([isAllowed(rules, OPEN, true), isAllowed(rules, OPEN, false)]).toEqual([false, false]);
    expect([isAllowed(rules, WRITE, true), isAllowed(rules, WRITE, false)]).toEqual([true, true]);
    expect([isAllowed(rules, CONTACTS, true), isAllowed(rules, CONTACTS, false)]).toEqual([true, false]);
  });

  test("o perfil concede só o que está nele, e só o escolhido", () => {
    expect(inherited(directory, "leitor", OPEN)).toBe(true);
    expect(inherited(directory, "leitor", WRITE)).toBe(false);
    expect(inherited(directory, "cadastro", WRITE)).toBe(true);
    expect(inherited(directory, null, OPEN)).toBe(false);
  });

  test("grava só a diferença para o perfil", () => {
    expect(setAllowed([], OPEN, true, false)).toEqual([{ key: OPEN, decision: "allow" }]);
    expect(setAllowed([], OPEN, false, true)).toEqual([{ key: OPEN, decision: "deny" }]);
    expect(setAllowed([{ key: OPEN, decision: "deny" }], OPEN, true, true)).toEqual([]);
    expect(setAllowed([{ key: OPEN, decision: "allow" }], OPEN, false, false)).toEqual([]);
  });

  test("a caixa marca o que exige e desmarca o que a exige, só nas regras que mudam", () => {
    const reader = (key: PermissionKey) => inherited(directory, "leitor", key);
    const writer = (key: PermissionKey) => inherited(directory, "cadastro", key);
    expect(toggledRules(parties, [], WRITE, reader)).toEqual([
      { key: WRITE, decision: "allow" },
      { key: CONTACTS, decision: "allow" },
    ]);
    expect(toggledRules(parties, [], OPEN, writer)).toEqual([
      { key: OPEN, decision: "deny" },
      { key: WRITE, decision: "deny" },
      { key: CONTACTS, decision: "deny" },
    ]);
    expect(toggledRules(parties, [{ key: CONTACTS, decision: "deny" }], CONTACTS, writer)).toEqual([]);
  });
});

const REVISION =
  "Os dados mudaram ou já existe um cadastro com essas informações. Confira o cadastro atual antes de salvar novamente.";

test.each([
  ["people", new ApiError(409, said("Login já cadastrado")), "Login já cadastrado"],
  ["people", new ApiError(400, said("Nome inválido")), "Nome inválido"],
  ["people", new ApiError(409), REVISION],
  ["profiles", new ApiError(400), "Confira os dados informados e tente novamente."],
  ["profiles", new ApiError(404), "O cadastro não existe mais. Recarregue os cadastros para ver a lista atual."],
  ["people", new ApiError(401), "Acesso negado."],
  ["people", new ApiError(403, said("Pessoa não encontrada")), "Acesso negado."],
  ["profiles", new ApiError(503), "O servidor não confirmou a operação. Confira os dados antes de reenviar."],
  ["people", new ApiError(500), "O servidor não confirmou a operação. Confira os dados antes de reenviar."],
  ["people", new Error("rede"), "O servidor não confirmou a operação. Confira os dados antes de reenviar."],
  [
    "people",
    new ApiError(503),
    "O servidor não confirmou a operação. Confira o cadastro antes de tentar novamente. Se o problema persistir, peça à administração para verificar o serviço de identidades.",
  ],
] as const)("mensagem de %s para %s", (kind, error, message) => {
  expect(administrationError(error, kind)).toBe(message);
});
