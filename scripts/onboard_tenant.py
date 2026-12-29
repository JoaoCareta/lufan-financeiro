#!/usr/bin/env python3
"""Cadastra no Financeiro um cliente que já usa o ERP, no realm que ele já tem. Roda no servidor, como o dono dos serviços, com
uma sessão do kcadm já aberta. O passo a passo está em docs/cadastrar-cliente.md.

    python3 onboard_tenant.py --kcadm CAMINHO/kcadm.sh --env CAMINHO/api.env \\
        --issuer https://erp.exemplo.com.br/auth/realms/REALM --web-origin https://financeiro.exemplo.com.br \\
        --group ID --name "Grupo" --company ID --company-name "Empresa" --admin-login LOGIN [--apply]

Confere tudo e diz o que vai fazer; só com `--apply` faz, e cria só o que falta: os clientes `financeiro-web` e `financeiro-directory` no
realm, o arquivo com o segredo do segundo e, no banco, o cliente, a empresa e o primeiro administrador, por um login que já existe.
Nunca cria realm, pessoa nem senha. Nenhum segredo passa pela linha de comando nem aparece na tela.
"""
import argparse
import base64
import hmac
import json
import os
import re
import secrets
import stat
import subprocess
import sys
import tempfile
import uuid
from http.client import HTTPException
from pathlib import Path
from types import SimpleNamespace
from urllib.error import HTTPError
from urllib.parse import quote, urlencode, urlsplit
from urllib.request import HTTPRedirectHandler, ProxyHandler, Request, build_opener

WEB, DIRECTORY, API = "financeiro-web", "financeiro-directory", "financeiro-api"
# O diretório só procura e lê: sem manage-users, nem um defeito da API muda o login de quem é do ERP.
GRANTED = ("view-users", "query-users")
# O view-users do Keycloak já traz os dois query-.
READ_ONLY = {*GRANTED, "query-groups"}
# Da 26.8.2 em diante, a API administrativa do Keycloak recusa com 401 o cliente sem este escopo; antes, ele não existe.
ADMIN_SCOPE = "kc-admin-api"
# Quem é desligado no ERP perde o Financeiro quando o token vence.
TOKEN_SECONDS = 300
TOKEN_ATTRIBUTE = "access.token.lifespan"
TIMEOUT = 60

LABEL = "[a-z0-9]([a-z0-9-]*[a-z0-9])?"
# A mesma regra do infra/login-origin.sh: sem o TLS, só a própria máquina.
ORIGIN = rf"(https://{LABEL}(\.{LABEL})*|http://(localhost|127\.0\.0\.1))(:[0-9]{{1,5}})?"
ISSUER = re.compile(rf"(?P<origin>{ORIGIN})(/[a-z0-9-]+)*/realms/(?P<realm>[A-Za-z0-9_-]+)")
BASE = re.compile(rf"{ORIGIN}(/[a-z0-9-]+)*")
IDENTIFIER = re.compile("[a-z0-9][a-z0-9-]{0,63}")
LOGIN = re.compile("[a-z0-9._-]{3,64}")
EMAIL = re.compile(r"[^\s@]+@[^\s@]+\.[^\s@]+")
SECRET = re.compile("[A-Za-z0-9_-]{32,256}")
DATABASE = re.compile(r"jdbc:mariadb://([\w.-]+)(?::([0-9]+))?/(\w+)(?:\?.*)?")
SETTINGS = ("DB_URL", "DB_USER", "DB_PASSWORD", "FINANCE_DIRECTORY_BASE", "FINANCE_DIRECTORY_SECRETS", "LOGIN_ORIGIN")
NAME_MAX, EMAIL_MAX = 128, 254


class SetupError(Exception):
    """O que impede o cadastro, em palavras que podem aparecer na tela."""


def require(condition, message):
    if not condition:
        raise SetupError(message)


# O que veio de quem roda e da instalação.

def arguments(argv):
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--kcadm", required=True, help="O kcadm.sh do Keycloak")
    parser.add_argument("--config", help="A sessão do kcadm já aberta, se não for a de costume")
    parser.add_argument("--env", required=True, type=Path, help="A configuração desta instalação do Financeiro")
    parser.add_argument("--issuer", required=True, help="O emissor do login do ERP, com o realm")
    parser.add_argument("--web-origin", required=True, help="O endereço do Financeiro para este cliente, sem barra no fim")
    parser.add_argument("--group", required=True, help="O id do grupo")
    parser.add_argument("--name", required=True, help="O nome do grupo")
    parser.add_argument("--company", required=True, help="O id da empresa")
    parser.add_argument("--company-name", required=True, help="O nome da empresa")
    parser.add_argument("--admin-login", required=True, help="O login, já existente no ERP, de quem administra a empresa")
    parser.add_argument("--apply", action="store_true", help="Grava. Sem ele, o script só confere e mostra o que faria")
    return parser.parse_args(argv)


def read_settings(path):
    """As variáveis da instalação, com ou sem aspas: as mesmas que a API lê, mais a origem do login que a página aceita."""
    found = dict(re.findall(r"^([A-Z_]+)=(.*?)\s*$", path.read_text(encoding="utf-8"), re.MULTILINE))
    values = {key: re.sub(r"""^(['"])(.*)\1$""", r"\2", found.get(key, "")) for key in SETTINGS}
    for key, value in values.items():
        require(value, f"Falta {key} em {path}.")
    require(DATABASE.fullmatch(values["DB_URL"]), "DB_URL precisa ser jdbc:mariadb://endereço:porta/banco.")
    values["FINANCE_DIRECTORY_BASE"] = values["FINANCE_DIRECTORY_BASE"].rstrip("/")
    require(BASE.fullmatch(values["FINANCE_DIRECTORY_BASE"]), "FINANCE_DIRECTORY_BASE precisa de https://; http:// só com localhost ou 127.0.0.1.")
    return values


def checked(args, settings):
    """O pedido conferido, com o realm e os endereços que saem dele."""
    issuer = ISSUER.fullmatch(args.issuer)
    require(issuer and issuer["realm"] != "master", "--issuer precisa ser como https://erp.exemplo.com.br/auth/realms/REALM, e nunca o master.")
    require(issuer["origin"] == settings["LOGIN_ORIGIN"],
            f"O login fica em {issuer['origin']}, e LOGIN_ORIGIN diz {settings['LOGIN_ORIGIN']}: a página não alcançaria o login.")
    require(re.fullmatch(ORIGIN, args.web_origin), "--web-origin precisa ser como https://financeiro.exemplo.com.br, sem barra no fim.")
    for identifier in (args.group, args.company):
        require(IDENTIFIER.fullmatch(identifier), "O id do grupo e o da empresa levam até 64 letras minúsculas, números e hífen.")
    for name in (args.name, args.company_name):
        require(name == name.strip() and name.isprintable() and 0 < len(name) <= NAME_MAX, f"O nome do grupo e o da empresa levam de 1 a {NAME_MAX} caracteres.")
    require(LOGIN.fullmatch(args.admin_login), "O login leva de 3 a 64 letras minúsculas sem acento, números, ponto, hífen ou sublinhado.")
    base, realm = settings["FINANCE_DIRECTORY_BASE"], issuer["realm"]
    return SimpleNamespace(**vars(args), base=base, realm=realm, realm_url=f"{base}/realms/{realm}", host=urlsplit(args.web_origin).hostname,
                           secret_file=Path(settings["FINANCE_DIRECTORY_SECRETS"]) / f"{realm}.secret")


# O Keycloak, pela sessão de quem roda.

class Kcadm:
    """Um comando por chamada; o corpo vai pela entrada, e a recusa não repete o que foi enviado nem o que voltou."""

    def __init__(self, client, run):
        self.executable, self.run = client.kcadm, run
        self.options = ["--server", client.base, "-r", client.realm, *(["--config", client.config] if client.config else [])]

    def get(self, path, *options):
        return json.loads(self.call("get", path, options))

    def create(self, path, data):
        self.call("create", path, ("-f", "-"), data)

    def update(self, path, data):
        self.call("update", path, ("--no-merge", "-f", "-"), data)

    def call(self, verb, path, options, data=None):
        done = self.run([self.executable, verb, path, *self.options, *options], input=None if data is None else json.dumps(data),
                        stdout=subprocess.PIPE, stderr=subprocess.PIPE, encoding="utf-8", timeout=TIMEOUT)
        require(done.returncode == 0, f"O kcadm falhou em {verb} {path}. Confira a sessão e as permissões dela.")
        return done.stdout

    def client(self, name):
        """O cliente [name] do realm, ou nulo; sem `search`, o Keycloak só devolve o nome exato."""
        return next((row for row in self.get("clients", "-q", f"clientId={name}") if row["clientId"] == name), None)


def web_client(origin):
    """A página: volta do login só na raiz, chamadas só da origem dela e token para a API do Financeiro."""
    return {
        "clientId": WEB, "protocol": "openid-connect", "enabled": True, "publicClient": True, "standardFlowEnabled": True,
        "implicitFlowEnabled": False, "directAccessGrantsEnabled": False, "serviceAccountsEnabled": False,
        # Ligado, que é o padrão do Keycloak, o token levaria todos os papéis que a pessoa tem no realm; a API daqui não lê nenhum.
        "fullScopeAllowed": False, "consentRequired": False,
        "redirectUris": [origin + "/"], "webOrigins": [origin],
        "attributes": {"pkce.code.challenge.method": "S256", "post.logout.redirect.uris": origin + "/"},
        "protocolMappers": [{"name": API, "protocol": "openid-connect", "protocolMapper": "oidc-audience-mapper",
                             "config": {"included.custom.audience": API, "access.token.claim": "true"}}],
    }


def directory_client():
    """A API ao consultar pessoas: só a conta de serviço, sem nenhum login pela tela, com os papéis dela no token."""
    return {
        "clientId": DIRECTORY, "protocol": "openid-connect", "enabled": True, "clientAuthenticatorType": "client-secret",
        "publicClient": False, "bearerOnly": False, "serviceAccountsEnabled": True, "standardFlowEnabled": False,
        "implicitFlowEnabled": False, "directAccessGrantsEnabled": False, "fullScopeAllowed": True, "consentRequired": False,
        "redirectUris": [], "webOrigins": [],
    }


def holds(found, wanted):
    """Tudo o que se quer está no que foi achado; o Keycloak acrescenta campos, mas uma lista maior é outra configuração."""
    if isinstance(wanted, dict):
        return isinstance(found, dict) and all(holds(found.get(key), value) for key, value in wanted.items())
    if isinstance(wanted, list):
        found = found or []
        return len(found) == len(wanted) and all(map(holds, found, wanted))
    return found == wanted


def require_same(found, wanted):
    different = [key for key, value in wanted.items() if not holds(found.get(key), value)]
    require(not different, f"O cliente {wanted['clientId']} já existe no realm com outra configuração em: {', '.join(different)}. Confira de quem ele é.")


def require_short_token(seconds):
    require(seconds is not None, "O Keycloak não informou a duração do token do realm. Use uma sessão que possa ver o realm.")
    require(0 < int(seconds) <= TOKEN_SECONDS, f"O token dura {seconds} segundos, e o limite é {TOKEN_SECONDS}: quem sai do ERP continuaria no Financeiro.")


def administrator(admin, login):
    """Quem administra a empresa, como está no ERP; sem nome lá, aparece pelo login."""
    rows = admin.get("users", "-q", f"username={login}", "-q", "exact=true")
    person = next((row for row in rows if row["username"] == login and row.get("enabled") is True), None)
    require(person, f"O login {login} não existe ou está desativado no ERP. Cadastre a pessoa lá primeiro.")
    name = " ".join(part for part in ((person.get(key) or "").strip() for key in ("firstName", "lastName")) if part) or login
    require(name.isprintable() and len(name) <= NAME_MAX, f"O nome de {login} no ERP passa de {NAME_MAX} caracteres ou tem caractere inválido; corrija lá.")
    email = person.get("email") or ""
    require(not email or len(email) <= EMAIL_MAX and EMAIL.fullmatch(email), f"O e-mail de {login} no ERP não é válido; corrija lá.")
    return SimpleNamespace(subject=person["id"], login=login, name=name, email=email)


def require_read_only(roles):
    extra = sorted(set(roles) - READ_ONLY)
    require(not extra, f"O cliente {DIRECTORY} tem papéis além da leitura: {', '.join(extra)}. Retire-os no Keycloak e rode de novo.")


def service_account(admin, client_id):
    """O caminho dos papéis do realm-management na conta de serviço do cliente [client_id]."""
    account = admin.get(f"clients/{client_id}/service-account-user")
    return f"users/{account['id']}/role-mappings/clients/{admin.client('realm-management')['id']}"


def kept_secret(path):
    """O segredo já gravado para o realm, ou nulo."""
    if not path.exists():
        return None
    mode = path.lstat().st_mode
    require(stat.S_ISREG(mode) and (os.name != "posix" or not mode & 0o077), f"{path} precisa ser um arquivo que só o dono lê (modo 600).")
    value = path.read_text(encoding="utf-8").strip()
    require(SECRET.fullmatch(value), f"{path} não tem um segredo válido.")
    return value


def keep_secret(path, value):
    """O arquivo nasce ao lado, só do dono, e ganha o nome já inteiro: a queda no meio não deixa um segredo vazio."""
    path.parent.mkdir(mode=0o700, parents=True, exist_ok=True)
    descriptor, written = tempfile.mkstemp(dir=str(path.parent))
    try:
        with os.fdopen(descriptor, "w", encoding="utf-8", newline="\n") as target:
            target.write(value + "\n")
            target.flush()
            os.fsync(target.fileno())
        os.replace(written, str(path))
    except BaseException:
        os.unlink(written)
        raise


def require_owner(folder):
    """A API lê o segredo com a conta dela: gravado por outra, o arquivo ficaria fora do alcance."""
    # No Windows, onde só os testes rodam, não há o que conferir.
    user = os.geteuid() if hasattr(os, "geteuid") else None
    require(user != 0, "Rode na conta que roda os serviços, e não como root.")
    require(user is None or not folder.exists() or folder.stat().st_uid == user, f"Só o dono de {folder}, a conta que roda os serviços, pode rodar este script.")


def inspect_realm(client, admin, fetch):
    """O que o realm já tem, sem mudar nada: quem administra, os dois clientes e o segredo."""
    realm = next((row for row in admin.get("realms", "--fields", "realm,accessTokenLifespan") if row["realm"] == client.realm), None)
    require(realm, f"O realm {client.realm} não existe neste Keycloak, e este script não cria realm.")
    require_short_token(realm.get("accessTokenLifespan"))
    issuer = fetch(client.realm_url + "/.well-known/openid-configuration")["issuer"]
    require(issuer == client.issuer, f"O Keycloak assina por outro emissor: {issuer}.")
    person = administrator(admin, client.admin_login)
    web, directory, secret = admin.client(WEB), admin.client(DIRECTORY), kept_secret(client.secret_file)
    if web:
        require_same(web, web_client(client.web_origin))
        require_short_token(web["attributes"].get(TOKEN_ATTRIBUTE, TOKEN_SECONDS))
    if directory:
        require_same(directory, directory_client())
        require_read_only(role["name"] for role in admin.get(service_account(admin, directory["id"]) + "/composite"))
        actual = admin.get(f"clients/{directory['id']}/client-secret").get("value") or ""
        require(SECRET.fullmatch(actual), f"O cliente {DIRECTORY} não tem um segredo que a API possa usar.")
        require(secret is None or hmac.compare_digest(secret, actual), f"O segredo em {client.secret_file} não é o do cliente {DIRECTORY}.")
        secret = actual
    return SimpleNamespace(person=person, web=web, directory=directory, secret=secret)


def configure_realm(client, admin, found):
    """Cria o que falta; o segredo fica no arquivo antes de chegar ao Keycloak, e a interrupção se retoma rodando de novo."""
    secret = found.secret or secrets.token_urlsafe(32)
    if not client.secret_file.exists():
        keep_secret(client.secret_file, secret)
    if not found.web:
        admin.create("clients", web_client(client.web_origin))
    if not found.directory:
        admin.create("clients", {**directory_client(), "secret": secret})
    directory, management = admin.client(DIRECTORY)["id"], admin.client("realm-management")["id"]
    mappings = service_account(admin, directory)
    given = {role["name"] for role in admin.get(mappings)}
    missing = [admin.get(f"clients/{management}/roles/{name}") for name in GRANTED if name not in given]
    if missing:
        admin.create(mappings, missing)
    scopes = f"clients/{directory}/default-client-scopes"
    scope = next((row for row in admin.get("client-scopes") if row["name"] == ADMIN_SCOPE), None)
    if scope and all(row["name"] != ADMIN_SCOPE for row in admin.get(scopes)):
        admin.update(f"{scopes}/{scope['id']}", {})
    return secret


def prove_directory(client, secret, person, fetch):
    """Entra como a API entra: o token só pode ter papéis de leitura, e a busca precisa achar quem administra."""
    token = fetch(client.realm_url + "/protocol/openid-connect/token",
                  form={"grant_type": "client_credentials", "client_id": DIRECTORY, "client_secret": secret})["access_token"]
    payload = token.split(".")[1]
    claims = json.loads(base64.urlsafe_b64decode(payload + "=" * (-len(payload) % 4)))
    require((claims["iss"], claims["azp"]) == (client.issuer, DIRECTORY), "O token do diretório pertence a outro emissor ou cliente.")
    require_read_only(claims.get("resource_access", {}).get("realm-management", {}).get("roles", []))
    query = urlencode({"exact": "true", "briefRepresentation": "true", "username": person.login})
    rows = fetch(f"{client.base}/admin/realms/{quote(client.realm)}/users?{query}", token=token)
    require([row["id"] for row in rows] == [person.subject], f"O cliente {DIRECTORY} não achou o login {person.login}.")


# O banco.

def sql_text(value):
    """O texto entre apóstrofos, igual para todo `sql_mode`: o apóstrofo vai dobrado, e a barra, que muda de sentido, é recusada."""
    require("\\" not in value, "Nome e e-mail não podem ter barra invertida; corrija no ERP ou no comando.")
    return "null" if not value else "'" + value.replace("'", "''") + "'"


def registration(client, person, end):
    """As cinco linhas, conferidas antes do [end] (`commit` ou `rollback`).

    O `insert ignore` só inclui o que falta, mas também cala o conflito com outro cadastro. Por isso a linha que não ficou como
    pedido gera um erro: o cliente do banco sai nele, e a transação aberta se desfaz. Da conta só se confere a ligação com o login,
    porque o nome e o e-mail mudam no ERP; e a empresa que já tem administrador não ganha outro por aqui.
    """
    group, company = sql_text(client.group), sql_text(client.company)
    linked = f"group_id={group} and issuer={sql_text(client.issuer)} and subject={sql_text(person.subject)} and removed_at is null"
    rows = {
        "business_group": {"id": group, "name": sql_text(client.name)},
        "tenant": {"group_id": group, "issuer": sql_text(client.issuer), "jwks_uri": sql_text(client.realm_url + "/protocol/openid-connect/certs"),
                   "realm": sql_text(client.realm), "web_host": sql_text(client.host), "people_source": "'shared'"},
        "company": {"id": company, "group_id": group, "name": sql_text(client.company_name)},
    }
    account = {"id": sql_text(str(uuid.uuid5(uuid.NAMESPACE_URL, f"{client.issuer}|{person.subject}"))), "group_id": group,
               "issuer": sql_text(client.issuer), "subject": sql_text(person.subject), "name": sql_text(person.name),
               "directory_login": sql_text(person.login), "email": sql_text(person.email)}
    checks = {
        **{table: " and ".join(f"{column}={value}" for column, value in row.items()) for table, row in rows.items()},
        "account": linked,
        "user_policy": f"company_id={company} and administrator and account_id=(select id from account where {linked})",
    }
    return "\n".join([
        "start transaction;",
        *(f"insert ignore into {table}({','.join(row)}) values({','.join(row.values())});" for table, row in {**rows, "account": account}.items()),
        "delimiter //",
        "begin not atomic",
        "declare conflict text default '';",
        f"if not exists(select 1 from user_policy where company_id={company} and administrator) then",
        f"insert ignore into user_policy(company_id,account_id,group_id,administrator) select {company},id,group_id,true from account where {linked};",
        "end if;",
        *(f"if not exists(select 1 from {table} where {check}) then set conflict=concat(conflict,' {table}'); end if;" for table, check in checks.items()),
        "if conflict<>'' then",
        "set conflict=concat('dados diferentes dos já gravados em:',conflict);",
        "signal sqlstate '45000' set message_text=conflict;",
        "end if;",
        "end//",
        "delimiter ;",
        f"select if(suspended_at is null,'ativo','suspenso') from tenant where group_id={group};",
        end + ";",
    ]) + "\n"


def register(settings, sql, run):
    """Roda o [sql] e devolve a situação do cliente: `ativo` ou `suspenso`."""
    host, port, name = DATABASE.fullmatch(settings["DB_URL"]).groups()
    done = run(["mariadb", "--default-character-set=utf8mb4", "--batch", "--skip-column-names", "-h", host, "-P", port or "3306",
                "-u", settings["DB_USER"], name],
               input=sql, env={**os.environ, "MYSQL_PWD": settings["DB_PASSWORD"]}, stdout=subprocess.PIPE, stderr=subprocess.PIPE,
               encoding="utf-8", timeout=TIMEOUT)
    # O cliente do banco repete o comando inteiro antes do erro; a quem roda interessa o erro.
    require(done.returncode == 0, "O banco recusou o cadastro: " + done.stderr[max(done.stderr.find("ERROR "), 0):].strip())
    return done.stdout.strip()


# O cadastro inteiro.

def intentions(client, found):
    """O que esta execução vai fazer, dito antes de fazer."""
    def shown(exists, text):
        return ("já existe, fica como está: " if exists else "criar: ") + text
    return [
        f"No realm {client.realm}, em {client.base}:",
        "  " + shown(found.web, f"cliente {WEB}, com a volta do login só em {client.web_origin}/"),
        "  " + shown(found.directory, f"cliente {DIRECTORY}, só com {' e '.join(GRANTED)}; o papel e o escopo que faltarem entram"),
        "  " + shown(client.secret_file.exists(), f"o segredo dele em {client.secret_file}"),
        "No banco do Financeiro, incluir só o que faltar:",
        f"  o grupo {client.group}, com as pessoas mantidas no ERP e o endereço {client.host}",
        f"  a empresa {client.company}, administrada por {found.person.login}, que entra com o login que já tem",
    ]


def onboard(args, run, fetch, say):
    settings = read_settings(args.env)
    client = checked(args, settings)
    require_owner(client.secret_file.parent)
    admin = Kcadm(client, run)
    found = inspect_realm(client, admin, fetch)
    # O ensaio grava e desfaz: o conflito no banco aparece antes de o Keycloak mudar.
    situation = register(settings, registration(client, found.person, "rollback"), run)
    for line in intentions(client, found):
        say(line)
    if situation == "suspenso":
        say(f"O cliente {client.group} está suspenso, e este script não o reativa: ninguém entra enquanto suspended_at estiver preenchido.")
    if not client.apply:
        say("Nada foi alterado. Para gravar, repita o comando com --apply.")
        return
    prove_directory(client, configure_realm(client, admin, found), found.person, fetch)
    if register(settings, registration(client, found.person, "commit"), run) == "suspenso":
        say(f"O cadastro do cliente {client.group} está completo, mas ele está suspenso: ninguém entra enquanto suspended_at estiver preenchido.")
        return
    say(f"Cliente {client.group} cadastrado. Abra {client.web_origin} e entre com {found.person.login}.")


class NoRedirect(HTTPRedirectHandler):
    """O segredo só vai ao endereço configurado."""

    def redirect_request(self, *_):
        return None


def fetch_json(url, form=None, token=None):
    request = Request(url, data=urlencode(form).encode() if form else None, headers={"Authorization": f"Bearer {token}"} if token else {})
    path = urlsplit(url).path
    try:
        with build_opener(ProxyHandler({}), NoRedirect()).open(request, timeout=TIMEOUT) as response:
            return json.load(response)
    except HTTPError as error:
        error.close()
        raise SetupError(f"O Keycloak respondeu {error.code} em {path}.") from None
    except (OSError, HTTPException):
        raise SetupError(f"O Keycloak não respondeu em {path}.") from None


def main():
    try:
        onboard(arguments(sys.argv[1:]), subprocess.run, fetch_json, print)
    except SetupError as error:
        sys.exit(f"Cadastro interrompido. {error}")
    except (OSError, subprocess.SubprocessError, ValueError, KeyError, TypeError, IndexError) as error:
        # O texto do erro poderia trazer o que foi enviado: só o tipo dele aparece.
        sys.exit(f"Cadastro interrompido: resposta inesperada do kcadm, do Keycloak ou do banco ({type(error).__name__}).")


if __name__ == "__main__":
    main()
