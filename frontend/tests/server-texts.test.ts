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

  test("o teste de tela que simula outra frase reprova", () => {
    expect(said("Busque com até 100 caracteres.")).toBe("Busque com até 100 caracteres.");
    expect(said("Frase que ninguém diz.")).toBe("Frase que ninguém diz.");
    expect(unsaidTexts()).toEqual(["Frase que ninguém diz."]);
    expect(unsaidTexts()).toEqual([]);
  });

  test("todo teste de tela responde a recusa pelo mesmo caminho", () => {
    const own = filesOf("tests").filter(({ source }) => /Response\.json\(\{ error[ :}]/.test(source));
    expect(own.map(({ file }) => file)).toEqual(["support/serverTexts.ts"]);
  });
});
