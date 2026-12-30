import { createRoot } from "react-dom/client";
import Keycloak from "keycloak-js";
import { ApiError, loadTenant, Status, type Tenant } from "@finance/shared/api/http";
import { forgetAllCommands } from "@finance/shared/commands/useIdempotentCommand";
import "@finance/shared/ui/base.css";
import "@finance/shared/ui/motion.css";
import { AppShell } from "./AppShell";
import { AppHeader } from "./CompanyWorkspace";
import { rememberRoute, resumeRoute } from "./loginReturn";
import { LOADING, Notice, OFFLINE, type NoticeText } from "./Notice";
import { CONTEXT_CHECK_MS } from "./useAccountContext";

/** Validade mínima, em segundos, que o token precisa ter antes de cada chamada; abaixo dela, é renovado. */
const TOKEN_MIN_VALIDITY_S = 15;

const element = document.getElementById("root");
if (!element) throw new Error("Elemento #root ausente");
const root = createRoot(element);
/** Antes do login não há sessão: só a marca e o aviso. */
const show = (notice: NoticeText) =>
  root.render(
    <>
      <AppHeader />
      <main className="workspace-content">
        <Notice key={notice.title} {...notice} />
      </main>
    </>,
  );

/** O login fica onde o cliente informa (`authUrl`), que pode ser outro endereço que não o da página. */
function start({ authUrl, realm, clientId }: Tenant) {
  const identity = new Keycloak({ url: authUrl, realm, clientId });
  /** O Keycloak só apaga o token quando a sessão acabou; com ele lá, a renovação falhou no caminho e a próxima tenta de novo. */
  async function token(): Promise<string> {
    const renewed = await identity.updateToken(TOKEN_MIN_VALIDITY_S).then(
      () => true,
      () => false,
    );
    if (!identity.token) throw new ApiError(Status.UNAUTHORIZED);
    if (!renewed) throw new Error("Login fora do ar");
    return identity.token;
  }
  // Um endereço fixo de volta, na entrada e no Sair: é o único que o cliente do Keycloak aceita.
  const redirectUri = window.location.origin + "/";
  rememberRoute();
  identity
    .init({ onLoad: "login-required", pkceMethod: "S256", checkLoginIframe: false, redirectUri })
    .then(() => {
      resumeRoute();
      const logout = () => {
        forgetAllCommands();
        void identity.logout({ redirectUri });
      };
      root.render(<AppShell token={token} logout={logout} />);
    })
    .catch(() =>
      show({
        title: "Login indisponível",
        hint: "O serviço de login não respondeu. Aguarde um instante.",
        again: "Tentar novamente",
      }),
    );
}

/** Sem o servidor não se sabe onde é o login: a página avisa e tenta de novo até ele responder. */
async function open() {
  const tenant = await loadTenant(AbortSignal.timeout(CONTEXT_CHECK_MS)).catch(() => undefined);
  if (tenant) start(tenant);
  else if (tenant === null)
    show({
      title: "Empresa não encontrada",
      hint: "Confira o endereço digitado ou fale com o administrador da sua empresa.",
    });
  else {
    show(OFFLINE);
    // O código que o login devolveu no fragmento vence em um minuto: sem ele, a página pede outro quando o servidor voltar.
    window.history.replaceState(null, "", window.location.pathname + window.location.search);
    setTimeout(() => void open(), CONTEXT_CHECK_MS);
  }
}

show(LOADING);
void open();
