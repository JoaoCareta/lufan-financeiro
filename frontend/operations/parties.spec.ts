import { randomUUID } from "node:crypto";
import type { components } from "@finance/shared/api/schema";
import { expect, test, type APIRequestContext, type APIResponse, type Page } from "@playwright/test";
import { ACCOUNTS, signIn } from "../e2e/demo";
import {
  compose,
  copyDatabase,
  database,
  expectOnTime,
  LIMIT_MILLIS,
  restoreDatabase,
  snapshot,
  startApi,
} from "./environment";

type Party = components["schemas"]["Party"];
type PartyPage = components["schemas"]["PartyPage"];

const PARTIES = "/api/companies/matriz/parties";

// Uma falha pode deixar a API parada ou o banco pela metade: os testes seguintes não rodam sobre isso.
test.describe.configure({ mode: "serial", timeout: LIMIT_MILLIS });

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
  expectOnTime(parties.times);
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

  await startApi(page.request);
  expect([...(await parties.listed()).values()]).toEqual(expect.arrayContaining([...parties.confirmed.values()]));
  await parties.sendTwice([...unanswered, ...[...parties.confirmed.keys()].slice(-unanswered.length)]);
  await parties.expectExactlyTheConfirmed();
});

test("o banco refeito do zero com a cópia volta igual, e o reenvio de um pedido antigo não duplica", async ({
  page,
}) => {
  const copy = test.info().outputPath("copy.sql");
  const parties = await Registrations.signedIn(page);
  await Promise.all(Array.from({ length: 20 }, () => parties.register(randomUUID())));
  const before = await snapshot();
  expect(before.data.party.rows).toBeGreaterThan(parties.confirmed.size);

  const late = Array.from({ length: 20 }, () => randomUUID());
  await copyDatabase(copy, () => Promise.all(late.map((requestId) => parties.register(requestId))));
  await compose("stop", "api");

  // O retrato acusa o valor trocado, mesmo com a mesma contagem. Este banco vai embora logo abaixo.
  const { party } = (await snapshot()).data;
  await database(`mariadb -u root finance -e "update party set name = concat(name, '.') limit 1"`);
  const changed = (await snapshot()).data.party;
  expect(changed.rows).toBe(party.rows);
  expect(changed.checksum).not.toBe(party.checksum);

  await restoreDatabase(copy);
  expect(await snapshot()).toEqual(before);

  // O que entrou depois de a cópia começar não está nela, e o reenvio o cadastra.
  for (const requestId of late) parties.confirmed.delete(requestId);
  await startApi(page.request);
  await parties.expectExactlyTheConfirmed();
  await parties.sendTwice([...parties.confirmed.keys(), ...late]);
  await parties.expectExactlyTheConfirmed();
});
