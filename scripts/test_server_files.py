"""O que se instala à mão no servidor (infra/production, infra/staging e infra/backup) diz o mesmo que o deploy_release.py, não alcança
nada do ERP e, com o Apache de verdade, faz o que promete."""
import http.client
import os
import re
import shutil
import socket
import subprocess
import tempfile
import time
import unittest
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from threading import Thread

from deploy_release import PAGE, SITES
from modules import ROOT
from public_release import expected_headers

SUFFIX = {"production": "", "staging": "-staging"}
MEMORY = {"production": 512, "staging": 384}
FILES = sorted(path for folder in ("production", "staging", "backup") for path in (ROOT / "infra" / folder).iterdir())


def installed(name, file):
    """O texto do arquivo [file] do ambiente [name], sem os comentários."""
    lines = (ROOT / "infra" / name / file).read_text(encoding="utf-8").splitlines()
    return "\n".join(line for line in lines if not line.startswith("#"))


def login(site):
    return site.issuer.split("/auth/")[0]


class UnitTest(unittest.TestCase):
    def test_the_api_runs_the_active_version_in_the_folder_and_port_of_the_site(self):
        for name, site in SITES.items():
            with self.subTest(site=name):
                unit = installed(name, f"{site.service}.service")
                self.assertIn(f"EnvironmentFile=%h/.config/{site.folder}/api.env\n", unit)
                command, = re.findall(r"^ExecStart=(.+)$", unit, re.M)
                self.assertTrue(command.startswith(f"%h/.local/lib/{site.folder}/java/bin/java "), command)
                # Só a própria máquina alcança a API, e o api.env não muda isso: o comando vale mais que ele.
                self.assertTrue(command.endswith(f" -cp %h/.local/share/{site.folder}/api/lib/* finance.ApplicationKt"
                                                 f" --server.address=127.0.0.1 --server.port={site.port}"), command)

    def test_the_heap_leaves_room_below_the_limit_of_the_service(self):
        for name, site in SITES.items():
            unit = installed(name, f"{site.service}.service")
            self.assertIn(f"\nMemoryMax={MEMORY[name]}M\n", unit)
            heap = int(re.search(r" -Xmx(\d+)m ", unit)[1])
            # Fora do heap ficam as classes, o código compilado e as threads. Sem folga, o Linux mataria a API no meio do uso.
            self.assertLessEqual(heap, MEMORY[name] // 2)

    def test_the_timer_looks_for_the_package_of_its_own_site(self):
        for name, site in SITES.items():
            with self.subTest(site=name):
                unit = f"financeiro-pull-release{SUFFIX[name]}"
                service = installed(name, f"{unit}.service")
                self.assertIn(f"ExecStart=/usr/bin/python3 %h/.local/lib/{site.folder}/pull_release.py {name}\n", service + "\n")
                self.assertIn(f"ConditionPathExists=%h/.config/{site.folder}/actions-token\n", service)
                self.assertIn("\nOnUnitInactiveSec=", installed(name, f"{unit}.timer"))

    def test_the_backup_reads_the_production_and_runs_away_from_the_one_of_the_erp(self):
        folder = SITES["production"].folder
        service = installed("backup", "financeiro-backup.service")
        self.assertIn(f"EnvironmentFile=%h/.config/{folder}/api.env\nExecStart=%h/.local/lib/{folder}/backup.sh", service)
        # O do ERP começa às 3h15, no mesmo servidor de banco.
        self.assertIn("OnCalendar=*-*-* 04:15:00\nPersistent=true\n", installed("backup", "financeiro-backup.timer"))


class SharedAccountTest(unittest.TestCase):
    def test_no_file_names_anything_of_the_erp(self):
        # As pastas, os serviços e as portas do ERP na mesma conta; o endereço dele só aparece como o do login.
        taken = re.compile(r"\berp\b|erp-|3808[01]\b|3818[01]\b|keycloak", re.I)
        found = [f"{path.name}: {line}" for path in FILES for line in path.read_text(encoding="utf-8").splitlines()
                 if not line.lstrip().startswith("#") and taken.search(line)]
        self.assertEqual([], found)

    def test_every_unit_has_a_name_of_its_own(self):
        units = [path.name for path in FILES if path.suffix in (".service", ".timer")]
        self.assertEqual((8, len(set(units))), (len(units), len(units)))
        self.assertEqual([], [name for name in units if not name.startswith("financeiro-")])

    def test_the_files_reach_the_server_with_the_line_break_of_linux(self):
        ran = subprocess.run(["git", "check-attr", "eol", "--", *(path.relative_to(ROOT).as_posix() for path in FILES)], cwd=ROOT,
                             capture_output=True, encoding="utf-8", check=True)
        self.assertEqual([], [line for line in ran.stdout.splitlines() if not line.endswith(": eol: lf")])


class HeadersTest(unittest.TestCase):
    def test_the_apache_sends_the_headers_of_the_local_proxy_with_the_login_of_the_site(self):
        conf = (ROOT / "infra/nginx.conf").read_text(encoding="utf-8")
        local = {name: quoted or plain for name, quoted, plain in re.findall(r'add_header ([\w-]+) (?:"([^"]+)"|([^"$;]+)) always;', conf)}
        local["X-Frame-Options"] = re.search(r'\$frame_options \{\s*"1" "([^"]+)"', conf)[1]
        policy = re.search(r'\$content_policy \{\s*"1" "([^"]+)"', conf)[1]
        for name, site in SITES.items():
            with self.subTest(site=name):
                # O Strict-Transport-Security é o do nginx da hospedagem, que soma o dele a este: dois diferentes, e o navegador só leria um.
                wanted = {**local, "Strict-Transport-Security": "max-age=31536000", "Content-Security-Policy": policy.replace("${LOGIN_SOURCE}", " " + login(site))}
                robots = {"X-Robots-Tag": "noindex, nofollow"} if name == "staging" else {}
                self.assertEqual({**wanted, **robots}, expected_headers(name))
        self.assertEqual(6, len(wanted))

    def test_only_the_address_and_the_robots_change_between_the_sites(self):
        production, staging = (installed(name, "htaccess") for name in ("production", "staging"))
        for field in ("origin", "port"):
            production = production.replace(str(getattr(SITES["production"], field)).split("//")[-1],
                                            str(getattr(SITES["staging"], field)).split("//")[-1])
        production = production.replace(login(SITES["production"]) + ";", login(SITES["staging"]) + ";")
        self.assertEqual(production, staging.replace('    Header always set X-Robots-Tag "noindex, nofollow"\n', ""))


APACHE = shutil.which("apache2")
MODULES = Path("/usr/lib/apache2/modules")
CONFIGURATION = """
ServerRoot "{root}"
ServerName localhost
DefaultRuntimeDir "{root}"
PidFile "{root}/apache.pid"
ErrorLog "{root}/error.log"
Listen 127.0.0.1:{port}
{modules}
TypesConfig /etc/mime.types
DocumentRoot "{docroot}"
<Directory "{root}/public_html">
    AllowOverride All
    Options FollowSymLinks
    Require all granted
</Directory>
"""


# A pasta de cima, na forma do .htaccess do ERP. A regra, se valesse aqui, recusaria tudo; os cabeçalhos são herdados, e os de dentro do <If>
# valem depois de tudo o que a pasta de baixo diz fora de um.
ABOVE = """
RewriteEngine On
RewriteRule ^ - [F]
<If "%{REQUEST_URI} !~ m#^/(api|auth)/#">
    Header always set X-Frame-Options "SAMEORIGIN"
    Header always set Content-Security-Policy-Report-Only "default-src 'self'; frame-ancestors 'none'; object-src 'none'; base-uri 'none'"
    Header always set Permissions-Policy "camera=(self), microphone=(), geolocation=()"
</If>
<If "%{REQUEST_URI} =~ m#^/assets/#">
    Header always set Cache-Control "public, max-age=31536000, immutable"
</If>
<ElseIf "%{REQUEST_URI} !~ m#^/(api|auth)/#">
    Header always set Cache-Control "no-cache"
</ElseIf>
"""


# No CI o Apache vem na imagem: sem ele, este teste reprova em vez de se calar.
@unittest.skipUnless(APACHE or os.environ.get("CI"), "sem o Apache nesta máquina")
class ApacheTest(unittest.TestCase):
    """O .htaccess de cada ambiente num Apache de verdade, com uma API de mentira na porta dele e o .htaccess de outro sistema na pasta de cima."""

    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name).resolve()
        self.asked = []

    def api(self, port):
        test = self

        class Api(BaseHTTPRequestHandler):
            def do_GET(self):
                test.asked.append((self.path, self.headers.get_all("X-Forwarded-Host")))
                self.send_response(200)
                self.end_headers()
                self.wfile.write(b'{"ready":true}')

            def log_message(self, *_):
                """Sem o registro de cada pedido no meio do resultado."""

        server = ThreadingHTTPServer(("127.0.0.1", port), Api)
        Thread(target=server.serve_forever, daemon=True).start()
        self.addCleanup(server.server_close)
        self.addCleanup(server.shutdown)

    def start(self, name, site):
        docroot = self.root / site.public
        (docroot / "assets").mkdir(parents=True)
        (docroot / PAGE).write_text("pagina", encoding="utf-8")
        (docroot / "assets/app.js").write_text("app", encoding="utf-8")
        shutil.copy(ROOT / "infra" / name / "htaccess", docroot / ".htaccess")
        (self.root / "public_html/.htaccess").write_text(ABOVE, encoding="utf-8")
        with socket.socket() as probe:
            probe.bind(("127.0.0.1", 0))
            self.port = probe.getsockname()[1]
        modules = "\n".join(f"LoadModule {module}_module {MODULES}/mod_{module}.so" for module in
                            ("mpm_event", "authz_core", "mime", "dir", "headers", "rewrite", "proxy", "proxy_http"))
        conf = self.root / "apache.conf"
        conf.write_text(CONFIGURATION.format(root=self.root, port=self.port, docroot=docroot, modules=modules), encoding="utf-8")
        self.assertIsNotNone(APACHE, "a imagem do CI já não traz o Apache")
        process = subprocess.Popen([APACHE, "-X", "-f", str(conf)])
        self.addCleanup(process.wait)
        self.addCleanup(process.terminate)
        for _ in range(100):
            with socket.socket() as probe:
                if probe.connect_ex(("127.0.0.1", self.port)) == 0:
                    return process
            time.sleep(0.1)
        log = self.root / "error.log"
        return self.fail(log.read_text(encoding="utf-8") if log.exists() else "o Apache não subiu")

    def get(self, host, path, **headers):
        connection = http.client.HTTPConnection("127.0.0.1", self.port, timeout=10)
        self.addCleanup(connection.close)
        # O endereço que o navegador inventa nunca chega à API: por ele a API escolhe o cliente.
        connection.request("GET", path, headers={"Host": host, "X-Forwarded-Host": "outro.example", **headers})
        response = connection.getresponse()
        return response.status, response.headers, response.read()

    def check(self, name, site):
        self.api(site.port)
        self.start(name, site)
        host = site.origin.split("//")[1]
        for path in ("/", "/index.html", "/?tela=titulos"):
            status, headers, body = self.get(host, path)
            self.assertEqual((200, b"pagina", "text/html; charset=utf-8", "no-cache"),
                             (status, body, headers["Content-Type"], ", ".join(headers.get_all("Cache-Control"))), path)
            self.assertEqual({header: [value] for header, value in expected_headers(name).items()},
                             {header: headers.get_all(header) for header in expected_headers(name)}, path)
            self.assertIsNone(headers["Content-Security-Policy-Report-Only"], path)
        self.assertEqual((200, b'{"ready":true}'), self.get(host, "/api/ready?a=1")[::2])
        self.assertEqual([("/api/ready?a=1", [host])], self.asked)

        self.assertEqual("public, max-age=31536000, immutable", ", ".join(self.get(host, "/assets/app.js")[1].get_all("Cache-Control")))
        status, headers, _ = self.get(host, "/assets/ausente.js")
        self.assertEqual((404, None), (status, headers["Cache-Control"]))

        # Quem chega sem HTTPS vai para ele, sem alcançar a API. O nginx diz como chegou; se não disser, como acima, não há laço.
        for path in ("/", "/?tela=titulos", "/api/ready?a=1"):
            status, headers, _ = self.get(host, path, **{"X-Forwarded-Proto": "http"})
            self.assertEqual((301, site.origin + path), (status, headers["Location"]))
        self.assertEqual(200, self.get(host, "/", **{"X-Forwarded-Proto": "https"})[0])

        # O login não passa por aqui, e a pasta não abre por outro endereço.
        self.assertEqual(404, self.get(host, "/auth/realms/industrial")[0])
        for path in ("/", "/index.html", "/api/ready"):
            self.assertEqual(404, self.get(login(site).split("//")[1], path)[0], path)
        self.assertEqual(1, len(self.asked))

    def test_production(self):
        self.check("production", SITES["production"])

    def test_staging(self):
        self.check("staging", SITES["staging"])


if __name__ == "__main__":
    unittest.main()
