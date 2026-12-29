import { readdirSync, readFileSync } from "node:fs";
import { resolve } from "node:path";

const ROOT = resolve(import.meta.dirname, "../../..");
/** Onde a frase do servidor tem um valor que só se conhece na hora, como o nome de uma conta ou um saldo. */
export const VALUE = "…";

/** Os textos entre aspas de um arquivo em Kotlin, fora dos comentários, com o que foi quebrado por `+` junto e as constantes no lugar. */
function textsOf(source: string): string[] {
  const code = source.replace(/^\s*(?:\/\*[\s\S]*?\*\/|\/\/.*)/gm, "");
  // Sem as aspas triplas, o corpo de erro escrito à mão (`{"error":"..."}`) também mostra a frase dele.
  const whole = code.replaceAll('"""', "").replace(/"\s*\+\s*"/g, "");
  const constants = new Map(
    [...whole.matchAll(/\bval (\w+)(?:: \w+)? = (\d+)\b/g)].map(([, name, value]) => [name, value]),
  );
  return [...whole.matchAll(/"((?:[^"\\\n]|\\.)*)"/g)].map(([, text]) =>
    text.replace(/\$(?:\{[^}]*\}|\w+)/g, (template) => constants.get(template.replace(/[${}]/g, "")) ?? VALUE),
  );
}

/** Uma frase, e não uma chave, um SQL ou um trecho: começa por maiúscula e tem mais de uma palavra. */
const isSentence = (text: string) => /^[A-ZÀ-Ú][^=<>]* [^=<>]*$/.test(text);

/** As frases que o servidor diz, lidas do código dele. */
export function serverSentences(): string[] {
  const sources = ["platform", "finance"].flatMap((folder) =>
    readdirSync(resolve(ROOT, folder), { recursive: true, encoding: "utf8" })
      .filter((file) => /src[\\/]main[\\/].*\.kt$/.test(file))
      .map((file) => readFileSync(resolve(ROOT, folder, file), "utf8")),
  );
  return sources.flatMap(textsOf).filter(isSentence);
}

let known: RegExp | undefined;
const pattern = (sentence: string) => sentence.replace(/[\\^$.*+?()[\]{}|/]/g, "\\$&").replaceAll(VALUE, ".+");

/** O servidor manda a frase com ponto final, e no código dele ela vem sem. */
export function isServerText(text: string): boolean {
  known ??= new RegExp(`^(?:${serverSentences().map(pattern).join("|")})$`);
  return known.test(text) || known.test(text.replace(/\.$/, ""));
}

const unsaid: string[] = [];
/** As recusas simuladas desde a última pergunta que o servidor não diz. O `setup.ts` reprova o teste que deixa alguma. */
export const unsaidTexts = () => unsaid.splice(0);

/** O texto que um teste de tela põe na boca do servidor: tem de ser uma frase que ele diz. */
export function said(text: string): string {
  if (!isServerText(text)) unsaid.push(text);
  return text;
}

/** A recusa do servidor, com o motivo ou, sem ele, só com o status. */
export const refuse = (status: number, error?: string) =>
  error === undefined ? new Response(null, { status }) : Response.json({ error: said(error) }, { status });
