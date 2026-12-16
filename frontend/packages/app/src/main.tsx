import { createRoot } from "react-dom/client";
import Keycloak from "keycloak-js";
import { ApiError, loadTenant, Status, type Tenant } from "@finance/shared/api/http";
import { forgetAllCommands } from "@finance/shared/commands/useIdempotentCommand";
import "@finance/shared/ui/base.css";
import "@finance/shared/ui/motion.css";
import { AppShell } from "./AppShell";
import { AppHeader } from "./CompanyWorkspace";
import { Notice, type NoticeText } from "./Notice";

/** Validade mínima, em segundos, que o token precisa ter antes de cada chamada; abaixo dela, é renovado. */
const TOKEN_MIN_VALIDITY_S = 15;

const element = document.getElementById("root");
if (!element) throw new Error("Elemento #root ausente");
const root = createRoot(element);
/** Antes do login não há sessão: só a marca e o aviso. */
const stop = (notice: NoticeText) =>
  root.render(
    <>
      <AppHeader />
      <main className="workspace-content">
        <div role="alert">
          <Notice {...notice} />
        </div>
      </main>
    </>,
  );
const unavailable = () =>
  stop({
    title: "Login indisponível",
    hint: "O serviço de login não respondeu. Aguarde um instante.",
    again: "Tentar novamente",
  });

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
  identity
    .init({ onLoad: "login-required", pkceMethod: "S256", checkLoginIframe: false })
    .then(() => {
      const logout = () => {
        forgetAllCommands();
        void identity.logout({ redirectUri: window.location.origin });
      };
      root.render(<AppShell token={token} logout={logout} />);
    })
    .catch(unavailable);
}

try {
  const tenant = await loadTenant();
  if (tenant) start(tenant);
  else
    stop({
      title: "Empresa não encontrada",
      hint: "Confira o endereço digitado ou fale com o administrador da sua empresa.",
    });
} catch {
  unavailable();
}
