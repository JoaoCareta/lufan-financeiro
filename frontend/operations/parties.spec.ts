import { execFile, spawn } from "node:child_process";
import { randomUUID } from "node:crypto";
import { once } from "node:events";
import { resolve } from "node:path";
import { promisify } from "node:util";
import type { components } from "@finance/shared/api/schema";
import { expect, test, type APIRequestContext, type APIResponse, type Page } from "@playwright/test";
import { ACCOUNTS, signIn } from "../e2e/demo";

type Party = components["schemas"]["Party"];
type PartyPage = components["schemas"]["PartyPage"];

const ROOT = resolve(import.meta.dirname, "../..");
const PARTIES = "/api/companies/matriz/parties";
// Cada teste usa até o fim o acesso com que entrou, que vale 5 minutos, o padrão do Keycloak: com um prazo menor, a máquina lenta
// reprova por prazo, e não por um 401.
const LIMIT_MILLIS = 240_000;

// Estes testes derrubam a API e refazem o banco: só rodam no projeto descartável que o verify.ps1 cria.
if (!/^finance-check-[0-9a-f]{32}$/.test(process.env.COMPOSE_PROJECT_NAME ?? "")) {
  throw new Error("Use ./scripts/verify.ps1 -Stage Operations");
}

// Uma falha pode deixar a API parada ou o banco pela metade: os testes seguintes não rodam sobre isso.
test.describe.configure({ mode: "serial", timeout: LIMIT_MILLIS });

/** Roda [command] na raiz do repositório e devolve a saída. O Compose lê do ambiente os arquivos e o projeto. */
async function run(command: string, ...args: string[]) {
  return (await promisify(execFile)(command, args, { cwd: ROOT, timeout: LIMIT_MILLIS, maxBuffer: 2 ** 26 })).stdout;
}
const compose = (...args: string[]) => run("docker", "compose", ...args);

/** Um cliente da API e os cadastros que ele pediu, achados pela marca que só os nomes desta rodada têm. */
class Registrations {
  private readonly mark = "Operação " + randomUUID().slice(0, 8);
  /** Os confirmados: o id que a API devolveu, pela chave do pedido. */
  readonly confirmed = new Map<string, string>();
  /** Quanto cada pedido esperou a resposta, em ms. */
  readonly times = { cadastro: [] as number[], leitura: [] as number[] };

  constructor(
    private readonly request: APIRequestContext,
    private readonly authorization: string,
  ) {}

  static async signedIn(page: Page) {
    return new Registrations(page.request, await signIn(page, ACCOUNTS.admin));
  }

  private nameOf = (requestId: string) => `${this.mark} ${requestId}`;

  /** O corpo da resposta certa: qualquer outra, ou a falta dela, é uma falha. */
  private async answer<T>(kind: keyof typeof this.times, sent: Promise<APIResponse>): Promise<T> {
    const start = performance.now();
    const response = await sent;
    this.times[kind].push(performance.now() - start);
    await expect(response).toBeOK();
    return response.json();
  }

  /** Pede o cadastro e só volta com a confirmação dele. */
  async register(requestId: string): Promise<string> {
    const data = { requestId, name: this.nameOf(requestId), roles: ["customer"] };
    const headers = { authorization: this.authorization };
    const { id } = await this.answer<Party>("cadastro", this.request.post(PARTIES, { headers, data }));
    this.confirmed.set(requestId, id);
    return id;
  }

  /** Os cadastros desta rodada, página a página, como nome → id. O que aparece duas vezes é uma falha. */
  async listed(): Promise<Map<string, string>> {
    const found = new Map<string, string>();
    let after: string | null = null;
    do {
      const params: Record<string, string> = { search: this.mark, ...(after && { after }) };
      const headers = { authorization: this.authorization };
      const page: PartyPage = await this.answer("leitura", this.request.get(PARTIES, { headers, params }));
      for (const { name, id } of page.items) {
        expect(found.has(name), `${name} aparece uma vez`).toBe(false);
        found.set(name, id);
      }
      after = page.next ?? null;
    } while (after);
    return found;
  }

  /** Cada confirmado até aqui, e nada mais, com o id da confirmação. */
  async expectExactlyTheConfirmed() {
    const expected = [...this.confirmed].map(([requestId, id]) => [this.nameOf(requestId), id]);
    expect([...(await this.listed())].sort()).toEqual(expected.sort());
  }

  /** Envia cada pedido duas vezes ao mesmo tempo: as duas respostas são o mesmo cadastro, o já confirmado quando houve um. */
  async sendTwice(requestIds: string[]) {
    for (const requestId of requestIds) {
      const before = this.confirmed.get(requestId);
      const [first, second] = await Promise.all([this.register(requestId), this.register(requestId)]);
      expect(second).toBe(first);
      if (before) expect(first).toBe(before);
    }
  }

  ready = () =>
    expect
      .poll(async () => (await this.request.get("/api/ready")).status(), { timeout: LIMIT_MILLIS, intervals: [1000] })
      .toBe(200);
}

test("leituras e cadastros simultâneos respondem no prazo, e cada leitura traz todo cadastro já confirmado", async ({
  page,
}) => {
  const parties = await Registrations.signedIn(page);
  const rounds = 40;
  let writing = true;
  const writer = async () => {
    for (let round = 0; round < rounds; round++) {
      const requestId = randomUUID();
      // O clique duplo: o mesmo pedido, duas vezes ao mesmo tempo.
      await parties.sendTwice([requestId]);
    }
  };
  const reader = async () => {
    while (writing) {
      const before = [...parties.confirmed.values()];
      expect([...(await parties.listed()).values()]).toEqual(expect.arrayContaining(before));
    }
  };
  const writers = Promise.all(Array.from({ length: 8 }, writer)).finally(() => (writing = false));
  await Promise.all([writers, ...Array.from({ length: 4 }, reader)]);

  await parties.expectExactlyTheConfirmed();
  for (const [kind, all] of Object.entries(parties.times)) {
    const p95 = Math.round(all.sort((a, b) => a - b)[Math.ceil(all.length * 0.95) - 1]);
    // A medida fica no relatório da rodada (reports/operations.xml).
    test.info().annotations.push({ type: `p95 de ${kind}`, description: `${p95} ms em ${all.length} pedidos` });
    expect(p95, `p95 de ${kind}, em ms`).toBeLessThanOrEqual(2000);
  }
});

test("a parada forçada da API não perde cadastro confirmado, e o reenvio do que ficou sem resposta não duplica", async ({
  page,
}) => {
  const parties = await Registrations.signedIn(page);
  const unanswered: string[] = [];
  let stopping = false;
  const writer = async () => {
    for (;;) {
      const requestId = randomUUID();
      try {
        await parties.register(requestId);
      } catch (error) {
        if (!stopping) throw error;
        unanswered.push(requestId);
        return;
      }
    }
  };
  const writers = Promise.all(Array.from({ length: 8 }, writer));
  // Mais de uma página de confirmados antes da parada, com todos os pedidos ainda saindo.
  const enough = expect.poll(() => parties.confirmed.size, { timeout: 60_000 }).toBeGreaterThan(150);
  await Promise.race([enough, writers]);
  stopping = true;
  await compose("kill", "api");
  await writers;

  await compose("start", "api");
  await parties.ready();
  expect([...(await parties.listed()).values()]).toEqual(expect.arrayContaining([...parties.confirmed.values()]));
  await parties.sendTwice([...unanswered, ...[...parties.confirmed.keys()].slice(-unanswered.length)]);
  await parties.expectExactlyTheConfirmed();
});

test("o banco refeito do zero com a cópia volta igual, e o reenvio de um pedido antigo não duplica", async ({
  page,
}) => {
  const copy = test.info().outputPath("copy.sql");
  const inContainer = "db:/tmp/copy.sql";
  const inDatabase = (command: string) => [
    ...["compose", "exec", "-T", "db"],
    ...["sh", "-c", 'MYSQL_PWD="$MARIADB_ROOT_PASSWORD" ' + command],
  ];
  const database = (command: string) => run("docker", ...inDatabase(command));
  const snapshot = async () =>
    JSON.parse(
      await run(
        process.env.FINANCE_COMPARE_PYTHON ?? "python",
        ...["scripts/database_compare.py", "snapshot", "--data", "--user", "finance", "--database", "finance"],
        ...["--port", process.env.DB_PORT ?? ""],
      ),
    );

  const parties = await Registrations.signedIn(page);
  await Promise.all(Array.from({ length: 20 }, () => parties.register(randomUUID())));
  const before = await snapshot();
  expect(before.data.party.rows).toBeGreaterThan(parties.confirmed.size);

  // A cópia sai com o sistema no ar. Uma tabela que o cadastro não usa fica travada e a segura no meio, com o histórico já copiado e
  // os parceiros ainda não: o que se cadastra nessa hora não espera por ela, nem entra nela pela metade.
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
    "mariadb-dump -u root --single-transaction --hex-blob --routines --events finance > /tmp/copy.sql",
  );
  const waiting = "select count(*) from information_schema.processlist where state = 'Waiting for table metadata lock'";
  const copyIsHeld = () =>
    expect.poll(() => database(`mariadb -u root -N -e "${waiting}"`), { timeout: 60_000 }).toBe("1\n");
  await copyIsHeld();
  const late = Array.from({ length: 20 }, () => randomUUID());
  await Promise.all(late.map((requestId) => parties.register(requestId)));
  // Ainda presa: os cadastros entraram mesmo no meio da cópia.
  await copyIsHeld();
  lock.stdin.end();
  await copying;
  await compose("cp", inContainer, copy);
  await compose("stop", "api");

  // O retrato acusa o valor trocado, mesmo com a mesma contagem. Este banco vai embora logo abaixo.
  const { party } = (await snapshot()).data;
  await database(`mariadb -u root finance -e "update party set name = concat(name, '.') limit 1"`);
  const changed = (await snapshot()).data.party;
  expect(changed.rows).toBe(party.rows);
  expect(changed.checksum).not.toBe(party.checksum);

  // O banco da verificação mora na memória do contêiner: refeito, volta vazio, só com as contas.
  await compose("up", "-d", "--wait", "--force-recreate", "--no-deps", "db");
  expect((await snapshot()).data).toEqual({});
  await compose("cp", copy, inContainer);
  await database("mariadb -u root finance < /tmp/copy.sql");
  expect(await snapshot()).toEqual(before);

  // O que entrou depois de a cópia começar não está nela, e o reenvio o cadastra.
  for (const requestId of late) parties.confirmed.delete(requestId);
  await compose("start", "api");
  await parties.ready();
  await parties.expectExactlyTheConfirmed();
  await parties.sendTwice([...parties.confirmed.keys(), ...late]);
  await parties.expectExactlyTheConfirmed();
});
