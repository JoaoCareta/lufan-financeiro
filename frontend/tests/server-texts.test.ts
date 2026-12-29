import { readdirSync, readFileSync } from "node:fs";
import { resolve } from "node:path";
import { describe, expect, test } from "vitest";
import { isServerText, said, serverSentences, unsaidTexts, VALUE } from "./support/serverTexts";

/**
 * A tela reconhece algumas recusas do servidor pelo texto, para mostrá-las no campo de que falam. As frases vêm do código em
 * Kotlin: mudar uma delas reprova aqui a expressão que a reconhecia, e em cada teste de tela a recusa que a repetia ([said]).
 */
const FRONT = resolve(import.meta.dirname, "..");
const filesOf = (folder: string) =>
  readdirSync(resolve(FRONT, folder), { recursive: true, encoding: "utf8" })
    .filter((file) => /\.tsx?$/.test(file) && !file.includes("node_modules"))
    .map((file) => ({ file: file.replaceAll("\\", "/"), source: readFileSync(resolve(FRONT, folder, file), "utf8") }));

/** As expressões que leem a recusa: a de um campo (`cited`), a de um par com o nome dele e a testada na hora. */
const RECOGNIZED = /cited: \/(.+)\/(i?)[,\s]|\[\/(.+)\/(i?), "|\/([^/\s]+)\/(i?)\.test\((?:refusal|message)\)/g;

/** Cada alternativa de uma expressão: a que não reconhece nada ficaria escondida pela que reconhece. */
const alternatives = (source: string) => source.split(/\|(?![^(]*\))/);

const recognized = filesOf("packages").flatMap(({ file, source }) =>
  [...source.matchAll(RECOGNIZED)].flatMap(([, ...groups]) => {
    const [expression, flags] = groups.filter((group) => group !== undefined);
    return alternatives(expression).map((part) => ({ file, part, flags }));
  }),
);

/** A recusa simulada à mão, que não passa por [said]: numa resposta, num corpo, também escrito como texto, ou no `ApiError`. */
const BY_HAND = new RegExp(
  [
    String.raw`(?:Response\.json|JSON\.stringify)\(\s*\{[^}]*\berror\b(?!\)|: (?:said\(|\d))`,
    String.raw`"error\\?":`,
    String.raw`\berror: ["'\x60]`,
    String.raw`new ApiError\(\s*(?:[^,()]|\([^()]*\))+,\s*(?!said\()[^\s)]`,
  ].join("|"),
);
/** Quem define o corpo de uma recusa, para os outros testes, e quem confere esta expressão. */
const DOORS = ["support/serverTexts.ts", "server-texts.test.ts"];

describe("textos do servidor", () => {
  test("a tela só reconhece recusas que o servidor diz", () => {
    const sentences = serverSentences();
    expect(recognized.map(({ part }) => part)).toContain("^Busque");
    const lost = recognized.filter(({ part, flags }) => !sentences.some((text) => new RegExp(part, flags).test(text)));
    expect(lost).toEqual([]);
  });

  test("a frase repetida é a do servidor, inteira, com o limite dela", () => {
    expect(serverSentences()).toContain(`A conta ${VALUE} está inativa`);
    expect(isServerText("Busque com até 100 caracteres.")).toBe(true);
    expect(isServerText("A conta Banco Modelo está inativa.")).toBe(true);
    for (const other of ["Busque com até 90 caracteres.", "Procure com até 100 caracteres.", "Busque com até 100"])
      expect(isServerText(other)).toBe(false);
  });

  test("só é frase do servidor a que ele responde numa recusa", () => {
    for (const refusal of [
      "O login não respondeu. Tente de novo em instantes.",
      "Escolha um cliente.",
      "Informe o principal de até R$ 33,33.",
      "Marque Consultar em Parceiros para Cadastrar e alterar.",
      "Página inválida.",
      "Login em uso.",
    ])
      expect(isServerText(refusal), refusal).toBe(true);
    for (const other of [
      "Data que ninguém diz.",
      "Revisão que ninguém diz.",
      "Contas a pagar",
      "Handler sem @RequiresAction recebeu CompanyAccess",
      "Emissor não aceito",
      "Saldos e extrato",
      "Administração de acessos",
    ])
      expect(isServerText(other), other).toBe(false);
  });

  test("o teste de tela que simula outra frase reprova", () => {
    expect(said("Busque com até 100 caracteres.")).toBe("Busque com até 100 caracteres.");
    expect(said("Frase que ninguém diz.")).toBe("Frase que ninguém diz.");
    expect(unsaidTexts()).toEqual(["Frase que ninguém diz."]);
    expect(unsaidTexts()).toEqual([]);
  });

  test("todo teste de tela responde a recusa pelo mesmo caminho", () => {
    for (const text of [
      'new ApiError(409, "Nota repetida.")',
      "new ApiError(status, message)",
      'new ApiError(\n  400,\n  "Confira.",\n)',
      'Response.json({ error: "Confira." }, { status })',
      "Response.json({ error }, { status })",
      'JSON.stringify({ status: 403, error: "Forbidden" })',
      'new Response(\'{"error":"Confira."}\')',
      'const body = { error: "Confira." };',
      "route.fulfill({ status: 400, json: { error: `Confira.` } })",
      'new ApiError(Number(code), "Confira.")',
    ])
      expect(text).toMatch(BY_HAND);
    for (const text of [
      'new ApiError(409, said("Login em uso"))',
      "new ApiError(503)",
      "JSON.stringify({ error: said(text) })",
      'const body = { error: said("Login em uso") };',
    ])
      expect(text).not.toMatch(BY_HAND);
    const own = [...filesOf("tests"), ...filesOf("e2e")].filter(
      ({ file, source }) => !DOORS.includes(file) && BY_HAND.test(source),
    );
    expect(own.map(({ file }) => file)).toEqual([]);
  });
});
