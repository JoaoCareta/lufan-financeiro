import { existsSync, readdirSync, readFileSync } from "node:fs";
import { resolve } from "node:path";

const ROOT = resolve(import.meta.dirname, "../../..");
/** Onde a frase do servidor tem um valor que só se conhece na hora, como o nome de uma conta ou um saldo. */
export const VALUE = "…";

/** Todo o código do servidor, módulo por módulo: percorrer também o que a compilação grava em `build` levaria segundos. */
const kotlin = () =>
  ["platform", "finance"].flatMap((group) =>
    readdirSync(resolve(ROOT, group))
      .map((module) => resolve(ROOT, group, module, "src/main/kotlin"))
      .filter((folder) => existsSync(folder))
      .flatMap((folder) =>
        readdirSync(folder, { recursive: true, encoding: "utf8" })
          .filter((file) => file.endsWith(".kt"))
          .map((file) => codeOf(readFileSync(resolve(folder, file), "utf8"))),
      ),
  );

/** O código sem comentário, com o texto quebrado por `+` junto, os números do próprio arquivo no lugar e [VALUE] nos outros valores. */
function codeOf(source: string): string {
  // Sem as aspas triplas, o corpo de erro escrito à mão (`{"error":"..."}`) também mostra a frase dele.
  const code = source
    .replaceAll('"""', "")
    .replace(/("(?:[^"\\\n]|\\.)*")|\/\*[\s\S]*?\*\/|\/\/.*/g, (_, text?: string) => text ?? "")
    .replace(/"\s*\+\s*"/g, "");
  const numbers = new Map(
    [...code.matchAll(/\bval (\w+)(?:: \w+)? = (\d+)\b/g)].map(([, name, value]) => [name, value]),
  );
  return code.replace(/\$(?:\{[^}]*\}|\w+)/g, (value) => numbers.get(value.replace(/[${}]/g, "")) ?? VALUE);
}

const TEXT = String.raw`"((?:[^"\\\n]|\\.)*)"`;
/** Os argumentos de uma chamada, com até três chamadas uma dentro da outra. */
const CALL = [1, 2, 3].reduce((inner) => String.raw`\((?:[^()]|${inner})*\)`, String.raw`\([^()]*\)`);
/** Onde uma recusa nasce: a condição que não vale, a falha do domínio e o corpo de erro. O texto vem ali ou tem um nome. */
const REFUSAL = new RegExp(
  String.raw`(?:\b(?:ensure\w*|of|moneyText)${CALL}\s*\{|\b(?:notFound|conflict)\s*\{|\b(?:DomainError\.\w+|refusal)\(|\{"error":)` +
    String.raw`\s*(?:${TEXT}|(?:\w+\.)*(\w+))`,
  "g",
);
/** O texto que tem nome: o de uma constante ou o que uma função devolve. */
const named = (code: string, name: string) =>
  new RegExp(String.raw`\b(?:val ${name}\b[^=\n]*=|fun ${name}${CALL}[^=\n{]*(?:=|\{[^"]*?return))\s*${TEXT}`).exec(
    code,
  )?.[1];

/** As frases com que o servidor recusa, lidas do código dele. O texto do histórico, do log e das permissões não é recusa. */
export function serverSentences(): string[] {
  const code = kotlin().join("\n");
  return [...code.matchAll(REFUSAL)].flatMap(
    ([, text, name]: (string | undefined)[]) => text ?? named(code, name ?? "") ?? [],
  );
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

/** O corpo que o Spring manda quando a resposta não é a do contrato: o único `error` que não é uma frase do servidor. */
export const springError = { status: 403, error: "Forbidden", path: "/api/me/context" };
