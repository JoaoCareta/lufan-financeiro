import { existsSync, mkdirSync, mkdtempSync, readdirSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { dirname, join, relative, resolve } from "node:path";
import { afterEach, describe, expect, it } from "vitest";

/**
 * As fronteiras entre os pacotes do front. A resolução de módulos já impede importar o interior de um contexto (cada um
 * exporta só o `index.ts`), e este teste guarda o que ela não vê: o caminho relativo que sai do pacote e a dependência
 * declarada que difere da importada (o npm põe todos os pacotes em node_modules, declarados ou não).
 */
const SCOPE = "@finance/";
const SHARED = "@finance/shared";
const APP = "@finance/app";
const SPECIFIER = /\b(?:from|import)\s*\(?\s*["']([^"']+)["']/g;

type Manifest = { name: string; dependencies?: Record<string, string>; exports?: unknown };

function sources(folder: string): string[] {
  return readdirSync(folder, { withFileTypes: true }).flatMap((entry) => {
    const path = join(folder, entry.name);
    if (entry.isDirectory()) return sources(path);
    return /\.tsx?$/.test(entry.name) ? [path] : [];
  });
}

function json<T>(path: string): T {
  return JSON.parse(readFileSync(path, "utf8")) as T;
}

/** Pacote importado por um especificador `@finance/...`: `@finance/shared/ui/EntryForm` → `@finance/shared`. */
function packageOf(specifier: string) {
  return specifier.split("/").slice(0, 2).join("/");
}

function imports(folder: string, problems: string[]) {
  const imported = new Set<string>();
  const src = join(folder, "src");
  for (const file of existsSync(src) ? sources(src) : []) {
    for (const [, specifier] of readFileSync(file, "utf8").matchAll(SPECIFIER)) {
      const shown = `${relative(folder, file).replaceAll("\\", "/")} importa ${specifier}`;
      if (specifier.startsWith(".") && relative(folder, resolve(dirname(file), specifier)).startsWith("..")) {
        problems.push(`D2: ${shown}, fora do pacote; use o pacote ${SCOPE}<nome>`);
      } else if (specifier.startsWith(SCOPE)) {
        const target = packageOf(specifier);
        imported.add(target);
        if (target !== SHARED && specifier !== target) problems.push(`D2: ${shown}; use só ${target}`);
      }
    }
  }
  return imported;
}

function difference(left: Set<string>, right: Set<string>) {
  return [...left].filter((item) => !right.has(item)).sort();
}

function packageProblems(root: string): string[] {
  const folder = join(root, "packages");
  const names = existsSync(folder)
    ? readdirSync(folder).filter((name) => existsSync(join(folder, name, "package.json")))
    : [];
  const problems: string[] = [];
  const declaredBy = new Map<string, Set<string>>();
  for (const name of names) {
    const path = join(folder, name);
    const manifest = json<Manifest>(join(path, "package.json"));
    const id = `${SCOPE}${name}`;
    if (manifest.name !== id) problems.push(`${name}: o nome do pacote é ${manifest.name}, e não ${id}`);
    const declared = new Set(Object.keys(manifest.dependencies ?? {}).filter((dep) => dep.startsWith(SCOPE)));
    declaredBy.set(id, declared);
    const imported = imports(path, problems);
    for (const dep of difference(declared, imported)) problems.push(`D5: ${id} declara ${dep} e não o importa`);
    for (const dep of difference(imported, declared)) problems.push(`D5: ${id} importa ${dep} sem declarar`);
    const tsconfig = json<{ references?: { path: string }[] }>(join(path, "tsconfig.json"));
    const referenced = new Set((tsconfig.references ?? []).map((ref) => `${SCOPE}${ref.path.replace("../", "")}`));
    for (const dep of difference(declared, referenced)) problems.push(`D5: ${id} não referencia ${dep} no tsconfig`);
    for (const dep of difference(referenced, declared)) problems.push(`D5: ${id} referencia ${dep} sem declarar`);
    if (id === SHARED && declared.size > 0) problems.push(`D1: ${SHARED} não depende de pacote nenhum`);
    if (declared.has(APP)) problems.push(`D4: ${id} depende de ${APP}; só o shell junta os contextos`);
    if (id !== SHARED && id !== APP && JSON.stringify(manifest.exports) !== JSON.stringify({ ".": "./src/index.ts" })) {
      problems.push(`${id}: o contexto exporta só { ".": "./src/index.ts" }`);
    }
  }
  const app = declaredBy.get(APP);
  if (app) {
    for (const id of difference(new Set(declaredBy.keys()), app)) {
      if (id !== APP) problems.push(`D4: ${APP} não depende de ${id}`);
    }
  }
  return problems;
}

const frontend = resolve(import.meta.dirname, "..");

describe("pacotes do front", () => {
  it("seguem D1 a D5", () => {
    expect(packageProblems(frontend)).toEqual([]);
  });
});

describe("casos negativos do grafo de pacotes", () => {
  let root = "";

  afterEach(() => rmSync(root, { recursive: true, force: true }));

  function write(path: string, content: string) {
    mkdirSync(dirname(path), { recursive: true });
    writeFileSync(path, content);
  }

  /** Pacote temporário: dependências declaradas, arquivos de `src/` e, se não informadas, referências iguais. */
  function pack(name: string, deps: string[], files: Record<string, string>, references = deps) {
    const folder = join(root, "packages", name);
    const exports = name === "shared" || name === "app" ? undefined : { ".": "./src/index.ts" };
    const dependencies = Object.fromEntries(deps.map((dep) => [`${SCOPE}${dep}`, "*"]));
    write(join(folder, "package.json"), JSON.stringify({ name: `${SCOPE}${name}`, dependencies, exports }));
    write(
      join(folder, "tsconfig.json"),
      JSON.stringify({ references: references.map((dep) => ({ path: `../${dep}` })) }),
    );
    for (const [file, content] of Object.entries(files)) write(join(folder, "src", file), content);
  }

  function fixture() {
    root = mkdtempSync(join(tmpdir(), "package-graph-"));
    pack("shared", [], { "ui/Line.tsx": "export const Line = 1;" });
    pack("parties", ["shared"], {
      "index.ts": 'export * from "./domain/document";\nimport "@finance/shared/ui/Line";',
    });
  }

  it("aceita o grafo válido", () => {
    fixture();
    pack("payables", ["parties", "shared"], {
      "index.ts": 'import { a } from "@finance/parties";\nimport "@finance/shared/ui/Line";',
    });
    pack("app", ["parties", "payables", "shared"], {
      "main.tsx": 'import "@finance/parties";\nimport "@finance/payables";\nimport "@finance/shared/x";',
    });
    expect(packageProblems(root)).toEqual([]);
  });

  it("D1: shared não depende de contexto", () => {
    fixture();
    pack("shared", ["parties"], { "index.ts": 'import "@finance/parties";' });
    expect(packageProblems(root)).toContain("D1: @finance/shared não depende de pacote nenhum");
  });

  it("D2: import do interior de outro contexto, pelo pacote ou por caminho relativo", () => {
    fixture();
    pack("payables", ["parties"], {
      "index.ts": 'import { a } from "@finance/parties/domain/document";',
      "api.ts": 'import { b } from "../../parties/src/domain/document";',
    });
    expect(packageProblems(root)).toEqual([
      "D2: src/api.ts importa ../../parties/src/domain/document, fora do pacote; use o pacote @finance/<nome>",
      "D2: src/index.ts importa @finance/parties/domain/document; use só @finance/parties",
    ]);
  });

  it("D4: contexto não depende do shell, e o shell depende de todos", () => {
    fixture();
    pack("payables", ["app"], { "index.ts": 'import "@finance/app";' });
    pack("app", ["shared"], { "main.tsx": 'import "@finance/shared/x";' });
    expect(packageProblems(root)).toEqual([
      "D4: @finance/payables depende de @finance/app; só o shell junta os contextos",
      "D4: @finance/app não depende de @finance/parties",
      "D4: @finance/app não depende de @finance/payables",
    ]);
  });

  it("D5: dependência declarada é a importada, e o tsconfig referencia as mesmas", () => {
    fixture();
    pack("payables", ["parties"], { "index.ts": 'import "@finance/shared/ui/Line";' }, ["shared"]);
    expect(packageProblems(root)).toEqual([
      "D5: @finance/payables declara @finance/parties e não o importa",
      "D5: @finance/payables importa @finance/shared sem declarar",
      "D5: @finance/payables não referencia @finance/parties no tsconfig",
      "D5: @finance/payables referencia @finance/shared sem declarar",
    ]);
  });

  it("o contexto exporta só o index.ts, com o nome da pasta", () => {
    fixture();
    write(
      join(root, "packages/payables/package.json"),
      JSON.stringify({ name: "@finance/contas", exports: { "./*": "./src/*" } }),
    );
    write(join(root, "packages/payables/tsconfig.json"), "{}");
    expect(packageProblems(root)).toEqual([
      "payables: o nome do pacote é @finance/contas, e não @finance/payables",
      '@finance/payables: o contexto exporta só { ".": "./src/index.ts" }',
    ]);
  });
});
