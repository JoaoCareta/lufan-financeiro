import { execFile, spawn } from "node:child_process";
import { once } from "node:events";
import { resolve } from "node:path";
import { promisify } from "node:util";
import { expect, test, type APIRequestContext } from "@playwright/test";

const ROOT = resolve(import.meta.dirname, "../..");
// Cada teste usa até o fim o acesso com que entrou, que vale 5 minutos, o padrão do Keycloak: com um prazo menor, a máquina lenta
// reprova por prazo, e não por um 401.
export const LIMIT_MILLIS = 240_000;

// Estes testes derrubam a API e refazem o banco: só rodam no projeto descartável que o verify.ps1 cria.
if (!/^finance-check-[0-9a-f]{32}$/.test(process.env.COMPOSE_PROJECT_NAME ?? "")) {
  throw new Error("Use ./scripts/verify.ps1 -Stage Operations");
}

/** Roda [command] na raiz do repositório e devolve a saída. O Compose lê do ambiente os arquivos e o projeto. */
async function run(command: string, ...args: string[]) {
  return (await promisify(execFile)(command, args, { cwd: ROOT, timeout: LIMIT_MILLIS, maxBuffer: 2 ** 26 })).stdout;
}
export const compose = (...args: string[]) => run("docker", "compose", ...args);

// A cópia que sai e a que entra têm nomes diferentes: a que entra pelo `docker cp` fica com o dono de fora, e o Linux não deixa nem o
// root regravar em /tmp um arquivo de outro dono (fs.protected_regular).
const DUMPED = "/tmp/dump.sql";
const RESTORED = "/tmp/copy.sql";
const inDatabase = (command: string) => [
  ...["compose", "exec", "-T", "db"],
  ...["sh", "-c", 'MYSQL_PWD="$MARIADB_ROOT_PASSWORD" ' + command],
];
/** Roda [command] no contêiner do banco, com a conta que administra. */
export const database = (command: string) => run("docker", ...inDatabase(command));

/** O retrato do banco: o esquema, e a contagem e a soma de verificação de cada tabela. */
export const snapshot = async () =>
  JSON.parse(
    await run(
      process.env.FINANCE_COMPARE_PYTHON ?? "python",
      ...["scripts/database_compare.py", "snapshot", "--data", "--user", "finance", "--database", "finance"],
      ...["--port", process.env.DB_PORT ?? ""],
    ),
  );

/**
 * Copia o banco para o arquivo [copy] com o sistema no ar. Uma tabela que nenhum cadastro usa fica travada e segura a cópia no meio:
 * o histórico e o caixa já copiados, os parceiros e os títulos ainda não. O que [during] grava nessa hora não espera por ela, nem
 * entra nela pela metade.
 */
export async function copyDatabase(copy: string, during: () => Promise<unknown>) {
  const lock = spawn("docker", inDatabase("mariadb -u root --unbuffered finance"), {
    cwd: ROOT,
    stdio: ["pipe", "pipe", "inherit"],
  });
  lock.stdin.write("lock tables flyway_history_demo write; select 1;\n");
  const refused = once(lock, "exit").then(() => {
    throw new Error("O banco recusou a trava: o motivo está na saída do teste");
  });
  await Promise.race([once(lock.stdout, "data"), refused]);
  const copying = database(
    `mariadb-dump -u root --single-transaction --hex-blob --routines --events finance > ${DUMPED}`,
  );
  const waiting = "select count(*) from information_schema.processlist where state = 'Waiting for table metadata lock'";
  const copyIsHeld = () =>
    expect.poll(() => database(`mariadb -u root -N -e "${waiting}"`), { timeout: 60_000 }).toBe("1\n");
  await copyIsHeld();
  await during();
  // Ainda presa: tudo entrou mesmo no meio da cópia.
  await copyIsHeld();
  lock.stdin.end();
  await copying;
  await compose("cp", `db:${DUMPED}`, copy);
}

/** Troca o banco por um vazio e põe nele a [copy]. O da verificação mora na memória do contêiner: refeito, volta só com as contas. */
export async function restoreDatabase(copy: string) {
  await compose("up", "-d", "--wait", "--force-recreate", "--no-deps", "db");
  expect((await snapshot()).data).toEqual({});
  await compose("cp", copy, `db:${RESTORED}`);
  await database(`mariadb -u root finance < ${RESTORED}`);
}

/**
 * Sobe a API que o teste derrubou. O Docker responde ao `kill` e ao `stop` um pouco antes de a lista de contêineres dizer que ele parou,
 * e o `compose start` não sobe, nem avisa, o que a lista ainda dá como no ar: por isso espera por ela.
 */
export async function startApi(request: APIRequestContext) {
  await expect.poll(() => compose("ps", "--quiet", "--status", "running", "api"), { timeout: 60_000 }).toBe("");
  await compose("start", "api");
  await expect
    .poll(async () => (await request.get("/api/ready")).status(), { timeout: LIMIT_MILLIS, intervals: [1000] })
    .toBe(200);
}

/** O p95 de cada tipo de pedido, dos [times] em ms, fica no relatório da rodada (reports/operations.xml) e cabe em 2 s. */
export function expectOnTime(times: Record<string, number[]>) {
  for (const [kind, all] of Object.entries(times)) {
    const sorted = all.map(Math.round).sort((a, b) => a - b);
    const p95 = sorted[Math.ceil(sorted.length * 0.95) - 1];
    const description = `${p95} ms em ${sorted.length} pedidos; o mais lento, ${sorted.at(-1)} ms`;
    test.info().annotations.push({ type: `p95 de ${kind}`, description });
    expect(p95, `p95 de ${kind}, em ms`).toBeLessThanOrEqual(2000);
  }
}
