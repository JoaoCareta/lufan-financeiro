"""O cadastro de um cliente do ERP contra um Keycloak e um MariaDB de verdade. Roda no estágio Operations do verify.ps1.

O teste ao lado (test_onboard_tenant.py) imita os dois; aqui se prova o que ele não alcança: que o kcadm e o banco aceitam o que o
script manda, que rodar de novo não muda nada, que o ERP fica como estava e que o diretório lê uma pessoa, mas não consegue mudá-la.
"""
import json
import os
import re
import subprocess
import sys
import tempfile
from pathlib import Path
from types import SimpleNamespace
from urllib.error import HTTPError
from urllib.request import ProxyHandler, Request, build_opener

from onboard_tenant import DIRECTORY, TIMEOUT, WEB, Kcadm, SetupError, arguments, fetch_json, onboard

REALM, LOGIN = "prova", "pessoa.administradora"
# O mesmo endereço dentro do contêiner, para o kcadm, e fora dele, pela porta que o compose.operations.yaml publica.
BASE = "http://127.0.0.1:8080/auth"
# O administrador inicial que o compose.operations.yaml dá ao Keycloak só cria o realm. Quem cadastra é uma conta do próprio realm, com o
# realm-admin dele: é o caminho do docs/cadastrar-cliente.md que não para o Keycloak. As duas usam a mesma senha desta execução.
ADMIN, MANAGER = "administrador-da-prova", "gestora.do.realm"
SESSION = "/tmp/kcadm.config"
KCADM = "/opt/keycloak/bin/kcadm.sh"
# Cada senha já está no contêiner que a usa: nenhuma passa pela linha de comando.
CONTAINERS = {
    "mariadb": ("db", 'MYSQL_PWD="$FINANCE_APP_PASSWORD" "$@"'),
    KCADM: ("identity", 'KC_CLI_PASSWORD="$KC_BOOTSTRAP_ADMIN_PASSWORD" "$@"'),
}
TABLES = ("business_group", "tenant", "company", "account", "user_policy")


def run(argv, **options):
    """O comando no contêiner dele. O que o kcadm reclamou sai no log: o script só diz que ele falhou."""
    service, command = CONTAINERS[argv[0]]
    if options.get("input") is None:
        options["stdin"] = subprocess.DEVNULL
    done = subprocess.run(["docker", "compose", "exec", "-T", service, "sh", "-c", command, "sh", *argv], **options)
    if done.returncode:
        print(done.stderr, file=sys.stderr)
    return done


def expect(condition, message):
    if not condition:
        raise SystemExit(f"O cadastro do cliente do ERP não passou na prova: {message}")


def database_rows():
    """As linhas de cada tabela que o cadastro grava."""
    rows = {}
    for table in TABLES:
        done = run(["mariadb", "--batch", "--skip-column-names", "-u", "finance_app", "finance"], input=f"select * from {table};",
                   stdout=subprocess.PIPE, stderr=subprocess.PIPE, encoding="utf-8", timeout=TIMEOUT)
        expect(done.returncode == 0, f"o banco não mostrou {table}")
        rows[table] = sorted(done.stdout.splitlines())
    return rows


def erp(admin):
    """O que é do ERP no realm: a página dele e as pessoas, sem a conta de serviço que o Keycloak dá a cada cliente."""
    people = [person for person in admin.get("users") if not person["username"].startswith("service-account-")]
    return {"erp-web": admin.client("erp-web"), "pessoas": people}


def finance(admin):
    return {name: admin.client(name) for name in (WEB, DIRECTORY)}


def change_status(url, token):
    """O código com que o Keycloak responde a quem tenta mudar o nome de uma pessoa."""
    request = Request(url, data=json.dumps({"firstName": "Mudada"}).encode(), method="PUT",
                      headers={"Authorization": f"Bearer {token}", "Content-Type": "application/json"})
    try:
        with build_opener(ProxyHandler({})).open(request, timeout=TIMEOUT) as response:
            return response.status
    except HTTPError as error:
        error.close()
        return error.code


def open_session(realm, user):
    opened = run([KCADM, "config", "credentials", "--config", SESSION, "--server", BASE, "--realm", realm, "--user", user],
                 stdout=subprocess.PIPE, stderr=subprocess.PIPE, encoding="utf-8", timeout=TIMEOUT)
    expect(opened.returncode == 0, f"o kcadm não abriu a sessão de {user}")


def open_realm(admin):
    """O realm como o ERP o deixa, com a página dele, uma pessoa e quem o administra, e a sessão de quem o administra."""
    open_session("master", ADMIN)
    admin.create("realms", {
        "realm": REALM, "enabled": True, "accessTokenLifespan": 300,
        "clients": [{"clientId": "erp-web", "publicClient": True, "redirectUris": ["https://erp.exemplo.com.br/"]}],
        "users": [{"username": LOGIN, "enabled": True, "firstName": "Joana", "lastName": "D'Ávila", "email": "joana@exemplo.com.br"},
                  {"username": MANAGER, "enabled": True, "firstName": "Gestora", "lastName": "Do Realm", "email": "gestora@exemplo.com.br",
                   "credentials": [{"type": "password", "value": os.environ["FINANCE_IDENTITY_ADMIN_PASSWORD"], "temporary": False}],
                   "clientRoles": {"realm-management": ["realm-admin"]}}],
    })
    open_session(REALM, MANAGER)


def prove(folder):
    secrets, settings = folder / "segredos", folder / "api.env"
    settings.write_text("\n".join([
        "DB_URL=jdbc:mariadb://127.0.0.1:3306/finance", "DB_USER=finance_app", f"DB_PASSWORD={os.environ['FINANCE_APP_PASSWORD']}",
        f"FINANCE_DIRECTORY_BASE={BASE}", f"FINANCE_DIRECTORY_SECRETS={secrets.as_posix()}", f"LOGIN_ORIGIN={os.environ['LOGIN_ORIGIN']}", "",
    ]), encoding="utf-8")
    admin = Kcadm(SimpleNamespace(kcadm=KCADM, config=SESSION, base=BASE, realm=REALM), run)
    open_realm(admin)

    def register(*flags, company="Matriz D'Ávila"):
        said = []
        onboard(arguments([
            "--kcadm", KCADM, "--config", SESSION, "--env", str(settings), "--issuer", f"{os.environ['LOGIN_ORIGIN']}/auth/realms/{REALM}",
            "--web-origin", "https://financeiro.exemplo.com.br", "--group", "grupo-prova", "--name", "Grupo São João",
            "--company", "empresa-prova", "--company-name", company, "--admin-login", LOGIN, *flags,
        ]), run, fetch_json, said.append)
        print("\n".join(said))
        return said[-1]

    before, rows = erp(admin), database_rows()
    # Sem isto, a página que nunca existiu passaria por igual antes e depois.
    expect(before["erp-web"], "o realm nasceu sem o erp-web")
    expect("Nada foi alterado" in register(), "sem --apply, o script não disse que só conferiu")
    expect((before, rows, {WEB: None, DIRECTORY: None}) == (erp(admin), database_rows(), finance(admin)), "sem --apply, algo mudou")

    expect("cadastrado" in register("--apply"), "o cliente não ficou cadastrado")
    clients, registered = finance(admin), database_rows()
    expect(before == erp(admin), "o cadastro mudou a página ou uma pessoa do ERP")
    for table in TABLES:
        expect(len(registered[table]) == len(rows[table]) + 1 and set(rows[table]) < set(registered[table]), f"{table} não ganhou uma linha só")

    register("--apply")
    expect((before, clients, registered) == (erp(admin), finance(admin), database_rows()), "rodar de novo mudou alguma coisa")

    try:
        register("--apply", company="Outra Empresa")
        expect(False, "o banco aceitou outro nome para a mesma empresa")
    except SetupError as refusal:
        expect("dados diferentes dos já gravados em: company" in str(refusal), f"a recusa do banco foi outra: {refusal}")
    expect(registered == database_rows(), "o cadastro recusado deixou linhas no banco")

    token = fetch_json(f"{BASE}/realms/{REALM}/protocol/openid-connect/token", form={
        "grant_type": "client_credentials", "client_id": DIRECTORY, "client_secret": (secrets / f"{REALM}.secret").read_text(encoding="utf-8").strip(),
    })["access_token"]
    person = next(person for person in before["pessoas"] if person["username"] == LOGIN)
    address = f"{BASE}/admin/realms/{REALM}/users/{person['id']}"
    expect(fetch_json(address, token=token)["username"] == LOGIN, "o diretório não leu a pessoa")
    status = change_status(address, token)
    expect(status == 403, f"o Keycloak respondeu {status}, e não 403, ao diretório que tentou mudar uma pessoa")
    expect(before == erp(admin), "o diretório mudou uma pessoa do ERP")


if __name__ == "__main__":
    # Cria um realm e um cliente: só no projeto descartável do verify.ps1.
    if not re.fullmatch("finance-check-[0-9a-f]{32}", os.environ.get("COMPOSE_PROJECT_NAME", "")):
        sys.exit("Use ./scripts/verify.ps1 -Stage Operations")
    with tempfile.TemporaryDirectory() as temporary:
        prove(Path(temporary))
    print("O cadastro do cliente do ERP passou no Keycloak e no banco de verdade.")
