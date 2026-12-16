import type { components } from "./schema";

/** Porta de saída única para o servidor. Os caminhos são relativos a `/api/` ou ao prefixo da empresa. */
export type ApiClient = <T = unknown>(
  path: string,
  method?: string,
  body?: unknown,
  signal?: AbortSignal,
) => Promise<T>;

/** Status HTTP que a tela trata pelo nome. */
export const Status = {
  BAD_REQUEST: 400,
  UNAUTHORIZED: 401,
  FORBIDDEN: 403,
  NOT_FOUND: 404,
  CONFLICT: 409,
  UNAVAILABLE: 503,
} as const;

const defaultMessages: Record<number, string> = {
  [Status.UNAUTHORIZED]: "Entre novamente.",
  [Status.FORBIDDEN]: "Acesso negado.",
};

/**
 * Falha HTTP com o status e, quando o servidor envia `{"error": ...}`, a mensagem do domínio.
 * O 403 chega sem corpo: o servidor não revela se a empresa, o recurso ou a ação existem.
 */
export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly serverMessage?: string,
  ) {
    super(serverMessage ?? defaultMessages[status] ?? "Operação indisponível.");
  }

  /** O servidor avaliou o comando e não vai aceitá-lo com os mesmos dados. Reenviar não adianta. */
  get refused(): boolean {
    const refusals: number[] = [Status.BAD_REQUEST, Status.FORBIDDEN, Status.NOT_FOUND, Status.CONFLICT];
    return refusals.includes(this.status);
  }
}

/** Texto de recusa: a mensagem do domínio quando existe, senão a orientação da tela. */
export function refusalDetail(error: ApiError, fallback: string): string {
  return error.serverMessage ?? fallback;
}

type ErrorBody = components["schemas"]["ErrorBody"];

/**
 * Só o corpo do contrato (`{"error": "..."}`) traz mensagem do domínio. O corpo padrão do servidor
 * (`{"status":403,"error":"Forbidden","path":...}`) traz apenas a frase do status e é ignorado.
 */
const isErrorBody = (body: unknown): body is ErrorBody =>
  typeof body === "object" &&
  body !== null &&
  Object.keys(body).join() === "error" &&
  typeof (body as ErrorBody).error === "string";

async function serverMessage(response: Response): Promise<string | undefined> {
  try {
    const body: unknown = await response.json();
    return isErrorBody(body) ? body.error : undefined;
  } catch {
    return undefined;
  }
}

/**
 * Endereço do pedido, sempre na própria origem e dentro de `/api/`. Um id com `..` (mesmo codificado) vira 400 aqui,
 * sem sair do navegador.
 */
export function apiUrl(path: string): string {
  const url = new URL("/api/" + path, window.location.origin);
  if (
    url.origin !== window.location.origin ||
    !url.pathname.startsWith("/api/") ||
    /\.\.|%2e/i.test(path.split("?")[0])
  ) {
    throw new ApiError(Status.BAD_REQUEST, "Endereço inválido.");
  }
  return url.pathname + url.search;
}

type Session = {
  /** Rejeita com `ApiError` 401 só quando a sessão acabou; outra falha é passageira, como a de rede. */
  token: () => Promise<string>;
  /** Chamado em 401 e 403: a sessão ou as permissões mudaram e o contexto deve ser relido. */
  onAccessLost: (path: string) => void;
};

export function createHttpClient({ token, onAccessLost }: Session): ApiClient {
  return async <T>(path: string, method = "GET", body?: unknown, signal?: AbortSignal): Promise<T> => {
    let credential: string;
    try {
      credential = await token();
    } catch (error) {
      signal?.throwIfAborted();
      if (error instanceof ApiError) onAccessLost(path);
      throw error;
    }
    signal?.throwIfAborted();
    const response = await fetch(apiUrl(path), {
      signal,
      method,
      cache: "no-store",
      headers: { Authorization: "Bearer " + credential, "Content-Type": "application/json" },
      body: body === undefined ? undefined : JSON.stringify(body),
    });
    // A resposta de uma tela já desmontada não altera a sessão nem o estado.
    signal?.throwIfAborted();
    if (!response.ok) {
      if (response.status === Status.UNAUTHORIZED || response.status === Status.FORBIDDEN) onAccessLost(path);
      throw new ApiError(response.status, await serverMessage(response));
    }
    const text = await response.text();
    return (text ? JSON.parse(text) : undefined) as T;
  };
}

/** Prefixa os caminhos com a empresa. */
export function companyClient(api: ApiClient, companyId: string): ApiClient {
  const prefix = "companies/" + encodeURIComponent(companyId) + "/";
  return (path, method, body, signal) => api(prefix + path, method, body, signal);
}

/** Monta um caminho com segmentos codificados: `urlPath("administration", "people", id)`. */
export function urlPath(...segments: (string | number)[]): string {
  return segments.map((segment) => encodeURIComponent(String(segment))).join("/");
}

/** Cliente do endereço aberto: o nome e onde entrar nele (`authUrl`, `realm` e `clientId`). */
export type Tenant = components["schemas"]["TenantLogin"];

/**
 * Lê o cliente do endereço aberto, a única leitura antes do login: nenhum endereço de login fica fixo na tela. Devolve nulo
 * quando o endereço não é de nenhum cliente.
 */
export async function loadTenant(signal?: AbortSignal, get: typeof fetch = fetch): Promise<Tenant | null> {
  const response = await get(apiUrl("tenant"), { signal, headers: { Accept: "application/json" } });
  if (response.status === Status.NOT_FOUND) return null;
  if (!response.ok) throw new Error("Cliente indisponível.");
  return (await response.json()) as Tenant;
}
