"""O cadastro de um cliente do ERP: o que grava, o que recusa antes de gravar e o que nunca toca."""
import ast
import base64
import copy
import json
import os
import re
import stat
import tempfile
import unittest
from pathlib import Path
from subprocess import CompletedProcess
from unittest import mock
from urllib.parse import parse_qs, urlsplit

import onboard_tenant
from modules import ROOT

ISSUER = "https://erp.exemplo.com.br/auth/realms/fabrica"
BASE = "http://127.0.0.1:38081/auth"
PAGE = "https://financeiro.exemplo.com.br"
DB_PASSWORD = "senha-do-banco"
SCOPE = "kc-admin-api"
COMPOSITES = {"view-users": ["query-users", "query-groups"], "manage-users": []}
MIGRATIONS = ROOT / "platform/access/src/main/resources/db/platform"


def erp_client(name):
    return {"id": "id-" + name, "clientId": name, "enabled": True, "secret": "segredo-do-erp"}


class Server:
    """O Keycloak, pelo kcadm e por HTTP, e o banco, pelo mariadb: tudo em memória, com cada comando anotado em [events]."""

    def __init__(self, scoped=True):
        self.realms = [{"realm": "master", "accessTokenLifespan": 60}, {"realm": "fabrica", "accessTokenLifespan": 300}]
        self.clients = [erp_client("erp-web"), erp_client("erp-directory"), {"id": "id-gestao", "clientId": "realm-management"}]
        self.users = [
            {"id": "assunto-ana", "username": "ana", "enabled": True, "firstName": "Ana", "lastName": "D'Ávila", "email": "ana@exemplo.com.br"},
            {"id": "assunto-bia", "username": "bia", "enabled": False, "firstName": "Bia"},
            {"id": "assunto-caio", "username": "caio", "enabled": True},
        ]
        self.scopes = [{"id": "id-escopo", "name": SCOPE}] if scoped else [{"id": "id-perfil", "name": "profile"}]
        self.issuer = ISSUER
        self.roles, self.given, self.events, self.conflict, self.fails = [], [], [], "", None
        self.situation = "ativo"

    # O banco e o kcadm, como processos.

    def run(self, argv, **options):
        # O Python 3.6 do servidor não conhece as duas.
        assert not {"capture_output", "text"} & set(options), options
        text = options.get("input")
        self.events.append((argv, text))
        if argv[0] == "mariadb":
            assert options["env"]["MYSQL_PWD"] == DB_PASSWORD
            return CompletedProcess(argv, 1 if self.conflict else 0, "" if self.conflict else self.situation + "\n", self.conflict)
        verb, path = argv[1:3]
        if self.fails == (verb, path):
            return CompletedProcess(argv, 1, "", "recusado " + (text or ""))
        query = {argv[i + 1].split("=", 1)[0]: argv[i + 1].split("=", 1)[1] for i, word in enumerate(argv) if word == "-q"}
        reply = self.admin(verb, path, query, json.loads(text) if text else None)
        return CompletedProcess(argv, 0, json.dumps(reply) if verb == "get" else "", "")

    def admin(self, verb, path, query, data):
        if verb == "get" and path == "realms":
            return self.realms
        if verb == "get" and path == "clients":
            return [client for client in self.clients if client["clientId"] == query["clientId"]]
        if verb == "get" and path == "users":
            assert query["exact"] == "true"
            return [user for user in self.users if user["username"] == query["username"]]
        if verb == "get" and path == "client-scopes":
            return self.scopes
        if verb == "create" and path == "clients":
            self.clients.append(dict(copy.deepcopy(data), id="id-" + data["clientId"]))
            return None
        if path.startswith("clients/id-gestao/roles/"):
            return {"id": "id-" + path.rsplit("/", 1)[1], "name": path.rsplit("/", 1)[1]}
        return self.service_client(verb, path, data)

    def service_client(self, verb, path, data):
        client = "clients/id-financeiro-directory/"
        mappings = "users/id-servico/role-mappings/clients/id-gestao"
        if (verb, path) == ("get", client + "client-secret"):
            return {"type": "secret", "value": self.client("financeiro-directory")["secret"]}
        if (verb, path) == ("get", client + "service-account-user"):
            return {"id": "id-servico", "username": "service-account-financeiro-directory"}
        if (verb, path) == ("get", client + "default-client-scopes"):
            return [scope for scope in self.scopes if scope["id"] in self.given]
        if (verb, path) == ("update", client + "default-client-scopes/id-escopo"):
            return self.given.append("id-escopo")
        if (verb, path) == ("get", mappings):
            return [{"name": name} for name in self.roles]
        if (verb, path) == ("get", mappings + "/composite"):
            return [{"name": name} for name in self.effective()]
        if (verb, path) == ("create", mappings):
            return self.roles.extend(role["name"] for role in data)
        raise AssertionError(f"chamada inesperada: {verb} {path}")

    def client(self, name):
        return next(client for client in self.clients if client["clientId"] == name)

    def in_token(self):
        """Sem o fullScopeAllowed, que o Keycloak liga quando ninguém diz, os papéis da conta ficam fora do token."""
        return self.effective() if self.client("financeiro-directory").get("fullScopeAllowed", True) else []

    def effective(self):
        return sorted({name for role in self.roles for name in [role, *COMPOSITES.get(role, [])]})

    # O Keycloak, por HTTP.

    def fetch(self, url, form=None, token=None):
        self.events.append((["http", url], None))
        if url == f"{BASE}/realms/fabrica/.well-known/openid-configuration":
            return {"issuer": self.issuer}
        if url == f"{BASE}/realms/fabrica/protocol/openid-connect/token":
            assert form["client_secret"] == self.client(form["client_id"])["secret"]
            claims = {"iss": self.issuer, "azp": form["client_id"], "resource_access": {"realm-management": {"roles": self.in_token()}}}
            return {"access_token": "cabecalho." + base64.urlsafe_b64encode(json.dumps(claims).encode()).decode().rstrip("=") + ".assinatura"}
        address = urlsplit(url)
        assert address.path == "/auth/admin/realms/fabrica/users" and token
        # Como no Keycloak: a versão que tem o escopo recusa quem não o traz.
        if "view-users" not in self.in_token() or any(scope["name"] == SCOPE for scope in self.scopes) and not self.given:
            raise onboard_tenant.SetupError("recusada")
        return [user for user in self.users if [user["username"]] == parse_qs(address.query)["username"]]

    # O que ficou.

    def writes(self):
        return [argv[1:3] for argv, _ in self.events if argv[0] == "kcadm.sh" and argv[1] != "get"]

    def sql(self):
        return [text for argv, text in self.events if argv[0] == "mariadb"]

    def commits(self):
        return [text for text in self.sql() if text.rstrip().endswith("commit;")]


class OnboardTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.folder = Path(folder.name)
        self.secret = self.folder / "segredos" / "fabrica.secret"
        self.said = []
        self.configure()

    def configure(self, **changed):
        values = {"DB_URL": "jdbc:mariadb://127.0.0.1:3306/financeiro?useSsl=false", "DB_USER": "financeiro_app", "DB_PASSWORD": f"'{DB_PASSWORD}'",
                  "FINANCE_DIRECTORY_BASE": BASE, "FINANCE_DIRECTORY_SECRETS": self.secret.parent.as_posix(),
                  "LOGIN_ORIGIN": "https://erp.exemplo.com.br", **changed}
        (self.folder / "api.env").write_text("".join(f"{key}={value}\n" for key, value in values.items()), encoding="utf-8")

    def onboard(self, server, *flags, **changed):
        options = {"kcadm": "kcadm.sh", "env": self.folder / "api.env", "issuer": ISSUER, "web-origin": PAGE, "group": "exemplo",
                   "name": "Grupo Exemplo", "company": "exemplo-matriz", "company-name": "Matriz São João", "admin-login": "ana",
                   **{key.replace("_", "-"): value for key, value in changed.items()}}
        argv = [str(word) for key, value in options.items() for word in ("--" + key, value)] + list(flags or ("--apply",))

        def say(line):
            self.said.append(line)
            server.events.append((["say", line], None))
        onboard_tenant.onboard(onboard_tenant.arguments(argv), server.run, server.fetch, say)

    def refused(self, server, message, **changed):
        """A recusa vem antes de qualquer gravação: nada no Keycloak, nada confirmado no banco e nenhum arquivo novo."""
        files = sorted(self.folder.rglob("*"))
        with self.assertRaisesRegex(onboard_tenant.SetupError, message):
            self.onboard(server, **changed)
        self.assertEqual(([], [], files), (server.writes(), server.commits(), sorted(self.folder.rglob("*"))))

    def test_the_page_only_gets_the_root_of_its_address_and_the_audience_of_the_api(self):
        server = Server()
        self.onboard(server)
        web = server.client("financeiro-web")
        self.assertEqual(([PAGE + "/"], [PAGE]), (web["redirectUris"], web["webOrigins"]))
        self.assertEqual({"pkce.code.challenge.method": "S256", "post.logout.redirect.uris": PAGE + "/"}, web["attributes"])
        self.assertEqual((True, True, False, False, False), tuple(web[key] for key in (
            "publicClient", "standardFlowEnabled", "implicitFlowEnabled", "directAccessGrantsEnabled", "serviceAccountsEnabled")))
        # O token da página não leva os papéis que a pessoa tem nos outros sistemas do realm.
        self.assertEqual((False, False), (web["fullScopeAllowed"], web["consentRequired"]))
        demo, _ = json.loads((ROOT / "infra/realm.json").read_text(encoding="utf-8"))["clients"]
        self.assertEqual(demo["protocolMappers"], web["protocolMappers"])

    def test_the_directory_client_only_reads(self):
        for scoped in (True, False):
            with self.subTest(scoped=scoped):
                self.secret.unlink(missing_ok=True)
                server = Server(scoped)
                self.onboard(server)
                self.assertEqual(["view-users", "query-users"], server.roles)
                self.assertNotIn("manage-users", json.dumps(server.writes()) + json.dumps(server.effective()))
                # Só a versão do Keycloak que tem o escopo o recebe, e a consulta de prova passa nas duas.
                self.assertEqual(["id-escopo"] if scoped else [], server.given)
                self.assertTrue(any("/admin/realms/fabrica/users?" in argv[1] for argv, _ in server.events))
                directory = server.client("financeiro-directory")
                self.assertEqual((False, False, False, False, True), tuple(directory[key] for key in (
                    "publicClient", "standardFlowEnabled", "implicitFlowEnabled", "directAccessGrantsEnabled", "serviceAccountsEnabled")))
                # Ele precisa dos dois papéis no token, e ninguém entra por ele.
                self.assertEqual((True, False, [], []), tuple(directory[key] for key in ("fullScopeAllowed", "consentRequired", "redirectUris", "webOrigins")))

    def test_a_directory_client_that_could_write_is_refused(self):
        for extra in ("manage-users", "manage-clients", "impersonation"):
            with self.subTest(extra=extra):
                server = Server()
                self.onboard(server)
                server.roles.append(extra)
                server.events.clear()
                self.refused(server, extra)

    def test_a_new_client_that_ends_up_writing_never_reaches_the_database(self):
        # O papel que um realm dá a todo login novo só aparece depois de o cliente existir: quem mostra é o token dele.
        server = Server()
        server.roles.append("manage-users")
        with self.assertRaisesRegex(onboard_tenant.SetupError, "manage-users"):
            self.onboard(server)
        self.assertEqual([], server.commits())

    def test_the_database_gets_the_client_with_its_people_in_the_erp(self):
        server = Server()
        self.onboard(server)
        rehearsal, sql = server.sql()
        # O ensaio é a mesma gravação, desfeita no fim: o conflito aparece antes de o Keycloak mudar.
        self.assertEqual(rehearsal.replace("rollback;", "commit;"), sql)
        self.assertLess(server.events.index((["say", self.said[0]], None)), next(
            i for i, (argv, _) in enumerate(server.events) if argv[:2] == ["kcadm.sh", "create"]))
        self.assertIn("insert ignore into business_group(id,name) values('exemplo','Grupo Exemplo');", sql)
        self.assertIn("insert ignore into tenant(group_id,issuer,jwks_uri,realm,web_host,people_source) values('exemplo','" + ISSUER + "','"
                      + BASE + "/realms/fabrica/protocol/openid-connect/certs','fabrica','financeiro.exemplo.com.br','shared');", sql)
        self.assertIn("insert ignore into company(id,group_id,name) values('exemplo-matriz','exemplo','Matriz São João');", sql)
        self.assertRegex(sql, r"insert ignore into account\(id,group_id,issuer,subject,name,directory_login,email\) values\('[0-9a-f-]{36}','exemplo','"
                         + re.escape(ISSUER) + r"','assunto-ana','Ana D''Ávila','ana','ana@exemplo.com.br'\);")
        self.assertLess(sql.index("signal sqlstate"), sql.index("commit;"))
        for argv in (argv for argv, _ in server.events if argv[0] == "mariadb"):
            self.assertEqual(["--default-character-set=utf8mb4", "--batch", "--skip-column-names", "-h", "127.0.0.1", "-P", "3306", "-u", "financeiro_app", "financeiro"], argv[1:])

    def test_who_has_no_name_or_email_there_appears_by_the_login(self):
        server = Server()
        self.onboard(server, admin_login="caio")
        self.assertIn("'assunto-caio','caio','caio',null);", server.commits()[0])

    def test_the_columns_written_are_the_ones_the_migrations_create(self):
        server = Server()
        self.onboard(server)
        schema = "\n".join(path.read_text(encoding="utf-8") for path in sorted(MIGRATIONS.glob("V*.sql")))
        written = dict(re.findall(r"insert ignore into (\w+)\(([\w,]+)\)", server.commits()[0]))
        self.assertEqual({"business_group", "tenant", "company", "account", "user_policy"}, set(written))
        for table, columns in written.items():
            with self.subTest(table=table):
                created = re.search(rf"create table {table} \((.*?)\n\)", schema, re.DOTALL)[1]
                required = re.findall(r"^  (?!constraint|check)(\w+) (?!.*\bdefault\b).*\bnot null\b", created, re.MULTILINE)
                known = re.findall(r"^  (\w+) \w+", created, re.MULTILINE) + re.findall(rf"alter table {table} add column (\w+)", schema)
                self.assertLessEqual(set(required), set(columns.split(",")))
                self.assertLessEqual(set(columns.split(",")), set(known))

    def test_running_again_changes_nothing(self):
        server = Server()
        self.onboard(server)
        before = copy.deepcopy((server.clients, server.roles, server.given, self.secret.read_text(encoding="utf-8")))
        server.events.clear()
        self.onboard(server)
        self.assertEqual([], server.writes())
        self.assertEqual(before, (server.clients, server.roles, server.given, self.secret.read_text(encoding="utf-8")))
        # No banco, a repetição só inclui o que falta: nada é alterado nem apagado.
        self.assertNotRegex(server.commits()[0], r"(?i)\b(update|delete|replace|truncate|alter|drop)\b")
        self.assertNotRegex(server.commits()[0], r"insert (?!ignore )")

    def test_an_interrupted_run_is_finished_by_the_next(self):
        steps = [("create", "clients"), ("create", "users/id-servico/role-mappings/clients/id-gestao"),
                 ("update", "clients/id-financeiro-directory/default-client-scopes/id-escopo")]
        for step in steps:
            with self.subTest(step=step):
                self.secret.unlink(missing_ok=True)
                server = Server()
                server.fails = step
                with self.assertRaises(onboard_tenant.SetupError) as failure:
                    self.onboard(server)
                self.assertEqual([], server.commits())
                self.assertNotIn(self.secret.read_text(encoding="utf-8").strip(), str(failure.exception))
                server.fails = None
                self.onboard(server)
                self.assertEqual((["view-users", "query-users"], ["id-escopo"], 1), (server.roles, server.given, len(server.commits())))

    def test_the_scope_that_a_new_version_brings_is_given_by_running_again(self):
        server = Server(scoped=False)
        self.onboard(server)
        server.scopes.append({"id": "id-escopo", "name": SCOPE})
        server.events.clear()
        self.onboard(server)
        self.assertEqual([["update", "clients/id-financeiro-directory/default-client-scopes/id-escopo"]], server.writes())

    def test_it_never_creates_a_realm_a_person_or_a_password_nor_touches_the_erp(self):
        server = Server()
        before = copy.deepcopy((server.realms, server.users, server.clients))
        self.onboard(server)
        self.assertEqual(before, (server.realms, server.users, server.clients[:3]))
        self.assertEqual([["create", "clients"], ["create", "clients"],
                          ["create", "users/id-servico/role-mappings/clients/id-gestao"],
                          ["update", "clients/id-financeiro-directory/default-client-scopes/id-escopo"]], server.writes())
        for argv, text in server.events:
            if argv[0] == "kcadm.sh":
                self.assertNotRegex(" ".join(argv) + (text or ""), r"\berp-|credentials|password")

    def test_no_secret_reaches_the_command_line_the_screen_or_the_address(self):
        server = Server()
        self.onboard(server)
        self.onboard(server)
        secret = self.secret.read_text(encoding="utf-8").strip()
        self.assertRegex(secret, r"^[\w-]{43}$")
        self.assertEqual(secret, server.client("financeiro-directory")["secret"])
        seen = "\n".join([*self.said, *(" ".join(argv) for argv, _ in server.events)])
        for value in (secret, DB_PASSWORD):
            self.assertNotIn(value, seen)
        if os.name == "posix":
            self.assertEqual((0o600, 0o700), tuple(stat.S_IMODE(path.stat().st_mode) for path in (self.secret, self.secret.parent)))

    def test_the_lost_file_of_the_secret_comes_back_and_a_different_one_is_refused(self):
        server = Server()
        self.onboard(server)
        self.secret.unlink()
        self.onboard(server)
        self.assertEqual(server.client("financeiro-directory")["secret"], self.secret.read_text(encoding="utf-8").strip())
        server.events.clear()
        for wrong in ("x" * 43 + "\n", "curto\n", ""):
            self.secret.write_text(wrong, encoding="utf-8")
            self.refused(server, "fabrica.secret")
            self.assertEqual(wrong, self.secret.read_text(encoding="utf-8"))

    def test_what_is_missing_in_keycloak_is_refused(self):
        for message, change in {
            "realm fabrica não existe": lambda server: server.realms.pop(),
            "600 segundos": lambda server: server.realms[1].update(accessTokenLifespan=600),
            "não informou": lambda server: server.realms[1].pop("accessTokenLifespan"),
            "outro emissor": lambda server: setattr(server, "issuer", "http://127.0.0.1:38081/auth/realms/fabrica"),
            "128 caracteres": lambda server: server.users[0].update(lastName="x" * 128),
            "e-mail": lambda server: server.users[0].update(email="ana"),
            # A barra invertida muda de sentido com o sql_mode do servidor; sem ela, o mesmo texto vale nos dois.
            "barra invertida": lambda server: server.users[0].update(lastName="D\\' or 1=1 -- "),
        }.items():
            with self.subTest(message=message):
                server = Server()
                change(server)
                self.refused(server, message)

    def test_the_administrator_needs_a_login_that_already_works_there(self):
        for login in ("bia", "ninguem"):
            with self.subTest(login=login):
                self.refused(Server(), "não existe ou está desativado", admin_login=login)

    def test_the_address_of_the_login_is_the_one_the_page_accepts(self):
        for declared in ("https://outro.exemplo.com.br", "https://erp.exemplo.com.br:8443", ""):
            with self.subTest(declared=declared):
                self.configure(LOGIN_ORIGIN=declared)
                self.refused(Server(), "LOGIN_ORIGIN")

    def test_what_is_typed_wrong_is_refused(self):
        for changed in ({"issuer": "http://erp.exemplo.com.br/auth/realms/fabrica"}, {"issuer": ISSUER + "/"}, {"issuer": "https://erp.exemplo.com.br"},
                        {"issuer": "https://erp.exemplo.com.br/auth/realms/master"}, {"issuer": "https://erp.exemplo.com.br/auth/realms/../x"},
                        {"web_origin": "http://financeiro.exemplo.com.br"}, {"web_origin": PAGE + "/"}, {"web_origin": "https://*.exemplo.com.br"},
                        {"web_origin": "https://Financeiro.exemplo.com.br"}, {"group": "Exemplo"}, {"group": "a b"}, {"company": "a/b"},
                        {"company": "x" * 65}, {"name": " "}, {"name": "x" * 129}, {"company_name": "a\nb"}, {"admin_login": "Ana"}, {"admin_login": "a*"}):
            with self.subTest(changed=changed):
                server = Server()
                self.refused(server, "", **changed)
                self.assertEqual([], server.events)

    def test_the_configuration_needs_every_value_and_a_safe_address(self):
        for changed in ({"DB_PASSWORD": ""}, {"DB_URL": "jdbc:postgresql://127.0.0.1/x"}, {"FINANCE_DIRECTORY_SECRETS": ""},
                        {"FINANCE_DIRECTORY_BASE": "http://erp.exemplo.com.br/auth"}, {"FINANCE_DIRECTORY_BASE": ""}):
            with self.subTest(changed=changed):
                self.configure(**changed)
                self.refused(Server(), next(iter(changed)))

    def test_a_client_that_already_exists_with_other_settings_is_left_alone(self):
        for name, change in (("financeiro-web", {"redirectUris": [PAGE + "/*"]}), ("financeiro-web", {"webOrigins": ["+"]}),
                             ("financeiro-web", {"directAccessGrantsEnabled": True}), ("financeiro-web", {"protocolMappers": []}),
                             ("financeiro-web", {"fullScopeAllowed": True}), ("financeiro-web", {"consentRequired": True}),
                             ("financeiro-directory", {"publicClient": True}), ("financeiro-directory", {"standardFlowEnabled": True}),
                             ("financeiro-directory", {"fullScopeAllowed": False}), ("financeiro-directory", {"consentRequired": True}),
                             ("financeiro-directory", {"redirectUris": ["*"]}), ("financeiro-directory", {"webOrigins": ["*"]})):
            with self.subTest(change=change):
                self.secret.unlink(missing_ok=True)
                server = Server()
                self.onboard(server)
                server.client(name).update(change)
                server.events.clear()
                self.refused(server, name + ".*" + next(iter(change)))

    def test_the_page_token_is_not_longer_than_the_realm_allows(self):
        server = Server()
        self.onboard(server)
        server.client("financeiro-web")["attributes"]["access.token.lifespan"] = "3600"
        server.events.clear()
        self.refused(server, "3600 segundos")

    def test_without_the_order_to_apply_it_only_checks_and_shows_the_plan(self):
        server = Server()
        self.onboard(server, "--config", "sessao")
        self.assertEqual(([], [], 1), (server.writes(), server.commits(), len(server.sql())))
        self.assertFalse(self.secret.parent.exists())
        self.assertIn("financeiro-directory", "\n".join(self.said))
        self.assertRegex(self.said[-1], "Nada foi alterado.*--apply")

    def test_a_suspended_client_is_not_announced_as_ready(self):
        server = Server()
        self.onboard(server)
        self.assertRegex(self.said[-1], "cadastrado")
        # A situação vem da mesma transação que confere as linhas.
        self.assertIn("select if(suspended_at is null,'ativo','suspenso') from tenant where group_id='exemplo';\ncommit;", server.commits()[0])
        server.situation = "suspenso"
        self.onboard(server)
        self.assertRegex(self.said[-1], "suspenso.*ninguém entra")
        self.assertNotIn("cadastrado", self.said[-1])

    def test_the_plan_says_that_the_client_is_suspended(self):
        for situation, warnings in (("ativo", 0), ("suspenso", 1)):
            with self.subTest(situation=situation):
                server = Server()
                server.situation, self.said = situation, []
                self.onboard(server, "--config", "sessao")
                self.assertEqual((warnings, []), (len([line for line in self.said if "está suspenso" in line]), server.commits()))
                self.assertIn("Nada foi alterado", self.said[-1])

    def test_only_the_owner_of_the_services_runs_it(self):
        self.secret.parent.mkdir()
        owner = self.secret.parent.stat().st_uid
        for user, message in ((0, "root"), (owner + 1, "dono")):
            with self.subTest(user=user), mock.patch.object(onboard_tenant.os, "geteuid", return_value=user, create=True):
                self.refused(Server(), message)

    def test_a_crash_while_keeping_the_secret_leaves_no_file_behind(self):
        for step in ("fsync", "replace"):
            with self.subTest(step=step):
                server = Server()
                with mock.patch.object(onboard_tenant.os, step, side_effect=OSError("queda")), self.assertRaises(OSError):
                    self.onboard(server)
                self.assertEqual(([], []), (server.writes(), list(self.secret.parent.iterdir())))

    def test_the_script_keeps_to_the_language_of_the_server(self):
        # O servidor tem o Python 3.6; o 3.7 é a versão mais antiga cuja gramática o ast confere.
        source = (ROOT / "scripts/onboard_tenant.py").read_text(encoding="utf-8")
        ast.parse(source, feature_version=(3, 7))
        self.assertEqual([], re.findall(r"capture_output|text=True|missing_ok|removeprefix|removesuffix", source))

    def test_what_the_database_refuses_stops_before_keycloak(self):
        server = Server()
        server.conflict = "--------------\nsignal ...\n--------------\nERROR 1644 (45000) at line 9: dados diferentes dos já gravados em: tenant"
        self.refused(server, "^O banco recusou o cadastro: ERROR 1644.*tenant$")


if __name__ == "__main__":
    unittest.main()
