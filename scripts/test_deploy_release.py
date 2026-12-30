"""A ativação de uma versão num servidor de mentira: a pasta da conta é temporária, e o systemd e a API são simulados. A API "no ar" é a
que estava instalada na última vez em que o serviço reiniciou, como no servidor."""
import ast
import io
import json
import os
import subprocess
import tarfile
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch
from urllib.error import URLError

import deploy_release
from deploy_release import SITES, promote, publish_assets, release_proof, unpack_release
from package_release import build_bundle

KEY = b"k" * 64
A, B, C = "a" * 40, "b" * 40, "c" * 40


class Host(unittest.TestCase):
    """O servidor. Quem herda ganha a pasta da conta com o que se instala à mão: a chave do recibo, a pasta pública e o .htaccess."""
    site_name = "production"

    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.home = Path(temp.name).resolve()
        self.site = SITES[self.site_name]
        self.running, self.commands, self.clock, self.broken_by = None, [], 0, URLError("a API não subiu")
        self.replace(patch.object(Path, "home", return_value=self.home))
        self.replace(patch("subprocess.run", side_effect=self.systemctl))
        self.replace(patch("deploy_release.fetch", side_effect=self.fetch))
        self.replace(patch("deploy_release.time.sleep", side_effect=self.sleep))
        self.replace(patch("deploy_release.time.monotonic", side_effect=lambda: self.clock))
        self.replace(patch("builtins.print"))
        if os.name == "nt":
            # A sessão do Windows pode não ter a permissão de criar links: aqui o link é um arquivo com o destino.
            self.replace(patch("deploy_release.linked_api", side_effect=lambda site: Path(site.api.read_text(encoding="utf-8"))))
            self.replace(patch("deploy_release.switch_api", side_effect=lambda site, target: site.api.write_text(str(target), encoding="utf-8")))
        for folder in (self.site.config, self.site.store, self.site.web):
            folder.mkdir(parents=True)
        (self.site.config / "release-proof-key").write_bytes(KEY + b"\n")
        (self.site.web / ".htaccess").write_bytes(b"Apache")

    def replace(self, patcher):
        patcher.start()
        self.addCleanup(patcher.stop)

    def sleep(self, seconds):
        self.clock += seconds

    def lib(self):
        """O conteúdo da pasta de bibliotecas que a unidade do systemd carrega."""
        return {jar.name: jar.read_bytes() for jar in (deploy_release.linked_api(self.site) / "lib").iterdir()}

    def systemctl(self, command, check, **_):
        self.commands.append(command[2])
        self.assertEqual(["systemctl", "--user", command[2], self.site.service], command)
        self.running = self.lib() if command[2] == "restart" else None

    def fetch(self, url):
        self.assertEqual(f"http://127.0.0.1:{self.site.port}/api/ready", url)
        if not self.running or self.running["lufan-financeiro.jar"].startswith(b"quebrada"):
            raise self.broken_by
        return {}, b'{"ready":true}'

    def built(self, version, web=None, jars=None):
        """O que o CI compila: a distribuição do Gradle e a pasta do Vite."""
        folder = Path(tempfile.mkdtemp(dir=str(self.home)))
        (folder / "api").mkdir()
        with tarfile.open(folder / "api/lufan-financeiro.tar", "w") as distribution:
            for name, content in {"lib/lufan-financeiro.jar": version.encode(), "bin/lufan-financeiro": b"sh", **(jars or {})}.items():
                entry = tarfile.TarInfo("lufan-financeiro/" + name)
                entry.size = len(content)
                distribution.addfile(entry, io.BytesIO(content))
        page = f'<script src="/assets/app-{version}.js"></script>'.encode()
        for name, content in {"index.html": page, "login-indisponivel.html": b"aviso", "favicon.svg": version.encode(),
                              f"assets/app-{version}.js": version.encode(), **(web or {})}.items():
            (folder / "web" / name).parent.mkdir(parents=True, exist_ok=True)
            (folder / "web" / name).write_bytes(content)
        return folder

    def bundle(self, version, **changes):
        folder = self.built(version, **changes)
        build_bundle(folder / "api", folder / "web", folder / "release.tar.gz")
        return folder / "release.tar.gz"

    def public(self):
        """A pasta pública inteira, com as pastas."""
        return {path.relative_to(self.site.web).as_posix(): path.read_bytes() if path.is_file() else None for path in self.site.web.rglob("*")}

    def published(self, *versions):
        """A pasta pública com a última de [versions] no ar e os assets de todas."""
        page = f'<script src="/assets/app-{versions[-1]}.js"></script>'.encode()
        return {".htaccess": b"Apache", "index.page": page, "favicon.svg": versions[-1].encode(), "assets": None,
                **{f"assets/app-{version}.js": version.encode() for version in versions}}

    def state(self):
        return deploy_release.read_json(self.site.store / "active.json")

    def install(self, version="um", sha=A, run=1):
        promote(self.site, sha, run, self.bundle(version), bootstrap=True)
        self.commands.clear()


class UpdateTest(Host):
    def test_the_new_version_replaces_the_page_and_the_whole_api_and_keeps_the_old_assets(self):
        self.install()
        promote(self.site, B, 2, self.bundle("dois", jars={"lib/finance-novo.jar": b"modulo"}))
        self.assertEqual({"lufan-financeiro.jar": b"dois", "finance-novo.jar": b"modulo"}, self.running)
        promote(self.site, C, 3, self.bundle("tres"))
        self.assertEqual({"lufan-financeiro.jar": b"tres"}, self.running)
        self.assertEqual(["restart", "restart"], self.commands)
        receipt = {"financeiro-release.json": json.dumps({"proof": release_proof(KEY, {"sha": C, "run": 3})}).encode()}
        self.assertEqual({**self.published("um", "dois", "tres"), **receipt}, self.public())
        self.assertEqual({"sha": C, "run": 3}, self.state())

    def test_a_repeated_or_older_run_changes_nothing(self):
        self.install(run=5)
        before = self.public()
        promote(self.site, A, 5, self.bundle("um"))
        promote(self.site, B, 4, self.bundle("dois"))
        with self.assertRaisesRegex(ValueError, "outro commit"):
            promote(self.site, B, 5, self.bundle("dois"))
        self.assertEqual((before, []), (self.public(), self.commands))

    def test_a_version_that_does_not_get_ready_gives_the_previous_one_back(self):
        self.install()
        before = self.public()
        with self.assertRaisesRegex(RuntimeError, "120 segundos"):
            promote(self.site, B, 2, self.bundle("quebrada"))
        self.assertEqual({"lufan-financeiro.jar": b"um"}, self.running)
        self.assertEqual({**before, "assets/app-quebrada.js": b"quebrada"}, self.public())
        self.assertEqual(({"sha": A, "run": 1}, False), (self.state(), (self.site.store / "pending.json").exists()))
        promote(self.site, C, 3, self.bundle("tres"))
        self.assertEqual({"sha": C, "run": 3}, self.state())

    def test_an_interrupted_update_is_undone_before_the_next_one(self):
        self.install()
        # O processo morto no meio não passa pelo `except`.
        self.broken_by = KeyboardInterrupt()
        with self.assertRaises(KeyboardInterrupt):
            promote(self.site, B, 2, self.bundle("quebrada"))
        self.assertEqual({"lufan-financeiro.jar": b"quebrada"}, self.running)
        promote(self.site, A, 1, self.bundle("um"))
        self.assertEqual(({"lufan-financeiro.jar": b"um"}, {"sha": A, "run": 1}), (self.running, self.state()))
        self.assertFalse((self.site.store / "pending.json").exists())

    def test_the_update_stays_open_until_the_previous_version_answers(self):
        self.install()
        with patch("deploy_release.fetch", side_effect=URLError("o banco caiu")), self.assertRaises(RuntimeError):
            promote(self.site, B, 2, self.bundle("dois"))
        self.assertTrue((self.site.store / "pending.json").exists())
        promote(self.site, C, 3, self.bundle("tres"))
        self.assertEqual((["restart"] * 4, {"sha": C, "run": 3}), (self.commands, self.state()))

    def test_the_journal_left_after_the_end_does_not_undo_the_version(self):
        self.install()
        (self.site.store / "pending.json").write_text(json.dumps({"release": {"sha": A, "run": 1}, "directory": "x", "previous": None}))
        promote(self.site, A, 1, self.bundle("um"))
        self.assertEqual(([], False), (self.commands, (self.site.store / "pending.json").exists()))
        (self.site.store / "pending.json").write_text(json.dumps({"release": {"sha": A, "run": 1}, "directory": "x", "previous": None}))
        promote(self.site, B, 2, self.bundle("dois"))
        self.assertEqual((["restart"], {"sha": B, "run": 2}), (self.commands, self.state()))

    def test_an_asset_with_other_content_is_refused_without_a_restart(self):
        self.install()
        (self.site.web / "assets/app-dois.js").write_bytes(b"outro")
        before = self.public()
        with self.assertRaisesRegex(ValueError, "outro conteúdo"):
            promote(self.site, B, 2, self.bundle("dois"))
        self.assertEqual((before, []), (self.public(), self.commands))

    def test_without_the_key_of_the_receipt_nothing_starts(self):
        self.install()
        before = self.public()
        key = self.site.config / "release-proof-key"
        key.write_bytes(b"curta")
        with self.assertRaisesRegex(ValueError, "32 bytes"):
            promote(self.site, B, 2, self.bundle("dois"))
        key.unlink()
        with self.assertRaises(FileNotFoundError):
            promote(self.site, B, 2, self.bundle("dois"))
        self.assertEqual((before, []), (self.public(), self.commands))


class BootstrapTest(Host):
    EMPTY = {".htaccess": b"Apache"}

    def test_the_first_version_enters_an_empty_folder(self):
        promote(self.site, A, 1, self.bundle("um"), bootstrap=True)
        receipt = {"financeiro-release.json": json.dumps({"proof": release_proof(KEY, {"sha": A, "run": 1})}).encode()}
        self.assertEqual({**self.published("um"), **receipt}, self.public())
        self.assertEqual((["restart"], {"lufan-financeiro.jar": b"um"}, {"sha": A, "run": 1}), (self.commands, self.running, self.state()))

    def test_an_occupied_folder_is_refused_and_stays_as_it_is(self):
        (self.site.web / "index.php").write_bytes(b"de outro sistema")
        before = self.public()
        with self.assertRaisesRegex(ValueError, "index.php"):
            promote(self.site, A, 1, self.bundle("um"), bootstrap=True)
        self.assertEqual((before, [], False), (self.public(), self.commands, os.path.lexists(self.site.api)))

    def test_an_installed_site_is_never_installed_again(self):
        self.install()
        before = self.public()
        with self.assertRaisesRegex(ValueError, "primeira instalação"):
            promote(self.site, B, 2, self.bundle("dois"), bootstrap=True)
        self.assertEqual((before, []), (self.public(), self.commands))
        # Com a pasta pública esvaziada à mão, a API instalada ainda conta.
        for path in sorted(self.site.web.rglob("*"), reverse=True):
            path.rmdir() if path.is_dir() else path.unlink()
        with self.assertRaisesRegex(ValueError, "primeira instalação"):
            promote(self.site, B, 2, self.bundle("dois"), bootstrap=True)
        self.assertEqual([], self.commands)

    def test_without_the_option_nothing_enters_an_empty_folder(self):
        with self.assertRaisesRegex(ValueError, "--bootstrap"):
            promote(self.site, A, 1, self.bundle("um"))
        self.site.web.rename(self.home / "outra")
        with self.assertRaisesRegex(ValueError, "pasta pública"):
            promote(self.site, A, 1, self.bundle("um"), bootstrap=True)
        self.assertEqual([], self.commands)

    def test_a_failure_leaves_the_folder_empty_and_the_service_stopped(self):
        with self.assertRaisesRegex(RuntimeError, "não ficou pronta"):
            promote(self.site, A, 1, self.bundle("quebrada"), bootstrap=True)
        self.assertEqual((self.EMPTY, ["restart", "stop"], None), (self.public(), self.commands, self.state()))
        self.assertEqual((False, False), (os.path.lexists(self.site.api), (self.site.store / "pending.json").exists()))
        promote(self.site, B, 2, self.bundle("um"), bootstrap=True)
        self.assertEqual({"sha": B, "run": 2}, self.state())

    def test_a_failure_while_the_files_are_copied_leaves_the_folder_empty(self):
        written = deploy_release.atomic_write

        def full_disk(path, *args, **options):
            if path.suffix == ".js":
                raise OSError("disco cheio")
            written(path, *args, **options)

        with patch("deploy_release.atomic_write", side_effect=full_disk), self.assertRaisesRegex(OSError, "disco cheio"):
            promote(self.site, A, 1, self.bundle("um"), bootstrap=True)
        self.assertEqual(self.EMPTY, self.public())

    def test_a_missing_service_leaves_the_folder_empty(self):
        def missing(command, check, **_):
            if check:
                raise subprocess.CalledProcessError(5, command)

        with patch("subprocess.run", side_effect=missing), self.assertRaises(subprocess.CalledProcessError):
            promote(self.site, A, 1, self.bundle("um"), bootstrap=True)
        self.assertEqual(self.EMPTY, self.public())

    def test_an_interrupted_first_installation_is_undone_by_the_next_call(self):
        self.broken_by = KeyboardInterrupt()
        with self.assertRaises(KeyboardInterrupt):
            promote(self.site, A, 1, self.bundle("quebrada"), bootstrap=True)
        self.assertIn("assets/app-quebrada.js", self.public())
        with self.assertRaisesRegex(ValueError, "--bootstrap"):
            promote(self.site, B, 2, self.bundle("um"))
        self.assertEqual(self.EMPTY, self.public())
        promote(self.site, B, 2, self.bundle("um"), bootstrap=True)
        self.assertEqual({"sha": B, "run": 2}, self.state())

    def test_the_undoing_never_removes_a_file_that_is_not_of_the_version(self):
        self.broken_by = KeyboardInterrupt()
        with self.assertRaises(KeyboardInterrupt):
            promote(self.site, A, 1, self.bundle("quebrada"), bootstrap=True)
        (self.site.web / "assets/de-outro.js").write_bytes(b"outro")
        with self.assertRaises(OSError):
            promote(self.site, B, 2, self.bundle("um"), bootstrap=True)
        self.assertEqual(b"outro", self.public()["assets/de-outro.js"])

    @unittest.skipIf(os.name == "nt", "as permissões do Linux")
    def test_the_web_server_reads_what_a_private_service_publishes(self):
        self.addCleanup(os.umask, os.umask(0o077))
        promote(self.site, A, 1, self.bundle("um", web={"assets/fontes/a.woff2": b"fonte"}), bootstrap=True)
        modes = {path.relative_to(self.site.web).as_posix(): path.stat().st_mode & 0o777 for path in self.site.web.rglob("*")}
        del modes[".htaccess"]
        self.assertEqual({name: 0o755 if name in ("assets", "assets/fontes") else 0o644 for name in modes}, modes)


class BundleTest(Host):
    def archive(self, entries):
        """Um pacote escrito à mão: nome e conteúdo, ou o destino de um link."""
        bundle = self.home / "feito-a-mao.tar.gz"
        with tarfile.open(bundle, "w:gz") as tar:
            for name, content in entries.items():
                entry = tarfile.TarInfo(name)
                if isinstance(content, str):
                    entry.type, entry.linkname = tarfile.SYMTYPE, content
                    tar.addfile(entry)
                else:
                    entry.size = len(content)
                    tar.addfile(entry, io.BytesIO(content))
        return bundle

    def test_a_package_that_escapes_links_or_misses_a_part_is_refused(self):
        whole = {"web/index.html": b"pagina", "web/favicon.svg": b"icone", "api/lib/lufan-financeiro.jar": b"jar"}
        for number, (entries, message) in enumerate([
            ({**whole, "../fora": b"x"}, "Caminho"), ({**whole, "web/../../fora": b"x"}, "Caminho"), ({**whole, "/fora": b"x"}, "Caminho"),
            ({**whole, "outra/coisa": b"x"}, "Caminho"), ({**whole, "web/assets": "/etc"}, "Entrada"),
            *(({name: content for name, content in whole.items() if name != missing}, missing) for missing in whole),
        ]):
            with self.subTest(entries=list(entries)), self.assertRaisesRegex(ValueError, message):
                unpack_release(self.archive(entries), self.home / f"destino/{number}")
        self.assertEqual([], list(self.home.rglob("fora")))
        unpack_release(self.archive(whole), self.home / "destino/inteiro")
        self.assertEqual(b"pagina", (self.home / "destino/inteiro/web/index.html").read_bytes())

    def test_a_file_that_nobody_expects_on_the_site_is_refused(self):
        bundle = self.archive({"web/index.html": b"pagina", "web/favicon.svg": b"icone", "web/.htaccess": b"outro", "api/lib/lufan-financeiro.jar": b"jar"})
        with self.assertRaisesRegex(ValueError, ".htaccess"):
            promote(self.site, A, 1, bundle, bootstrap=True)
        self.assertEqual({".htaccess": b"Apache"}, self.public())

    def test_an_asset_below_a_linked_folder_does_not_leave_the_public_one(self):
        source, outside = self.home / "compilado", self.home / "fora"
        (source / "assets").mkdir(parents=True)
        (source / "assets/app.js").write_bytes(b"app")
        outside.mkdir()
        linked = self.site.web / "assets"
        if os.name == "nt":
            linked.mkdir()
            resolve = Path.resolve
            self.replace(patch.object(Path, "resolve", lambda path, **options: outside if path == linked else resolve(path, **options)))
        else:
            linked.symlink_to(outside, target_is_directory=True)
        with self.assertRaisesRegex(ValueError, "Link inesperado"):
            publish_assets(source, self.site.web)
        self.assertEqual([], list(outside.iterdir()))


class ServerPythonTest(unittest.TestCase):
    def test_what_runs_on_the_server_has_no_new_syntax(self):
        # O /usr/bin/python3 é o da hospedagem, e quem o atualiza não somos nós.
        for name in ("deploy_release.py", "pull_release.py"):
            ast.parse((Path(__file__).parent / name).read_text(encoding="utf-8"), feature_version=(3, 6))


class SiteTest(unittest.TestCase):
    # O que o ERP usa na mesma conta (docs/deploy.md do repositório dele). O emissor do login é o único valor em comum, de propósito.
    ERP = {"ports": {38080, 38081, 38180, 38181}, "services": {"erp-api", "erp-keycloak", "erp-api-staging", "erp-keycloak-staging"},
           "folders": {"erp-industrial", "erp-industrial-staging"}, "public": {"public_html", "public_html/staging"},
           "origins": {"https://mundoeduk.lufan.com.br", "https://staging.mundoeduk.lufan.com.br"}}

    def test_staging_shares_nothing_with_production(self):
        production, staging = SITES["production"], SITES["staging"]
        self.assertEqual([], [name for name in production._fields if getattr(production, name) == getattr(staging, name)])

    def test_nothing_of_the_financeiro_is_of_the_erp(self):
        for name, site in SITES.items():
            with self.subTest(site=name):
                for value, taken in ((site.port, "ports"), (site.service, "services"), (site.folder, "folders"), (site.public, "public"),
                                     (site.origin, "origins")):
                    self.assertNotIn(value, self.ERP[taken])
                self.assertIn(site.issuer.split("/auth/")[0], self.ERP["origins"])


if __name__ == "__main__":
    unittest.main()
