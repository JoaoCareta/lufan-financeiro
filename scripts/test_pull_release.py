"""A busca do pacote no GitHub e o ensaio completo da publicação, do pacote do CI à conferência do endereço público."""
import hashlib
import io
import json
import os
import unittest
from contextlib import nullcontext
from email.message import Message
from unittest.mock import patch
from urllib.error import URLError
from zipfile import ZipFile

import public_release
import pull_release
from deploy_release import SITES, release_proof
from pull_release import RUNS, SecureRedirect, api, eligible, poll, select_artifact
from test_deploy_release import KEY, A, B, C, Host

RUN = {"event": "push", "head_branch": "master", "status": "in_progress", "run_number": 15, "path": ".github/workflows/verify.yml", "head_sha": A,
       "head_repository": {"full_name": "JoaoCareta/lufan-financeiro"}, "id": 22, "run_attempt": 1}


class SelectionTest(unittest.TestCase):
    def test_only_a_running_push_to_the_master_of_this_repository_is_eligible(self):
        self.assertTrue(eligible(RUN, 15))
        for change in ({"event": "pull_request"}, {"head_branch": "outra"}, {"status": "completed"}, {"run_number": 14}, {"head_sha": "abc"},
                       {"path": ".github/workflows/mutation.yml"}, {"head_repository": {"full_name": "outro/lufan-financeiro"}}):
            with self.subTest(change=change):
                self.assertFalse(eligible({**RUN, **change}, 15))

    def test_each_site_only_accepts_its_own_package_of_this_attempt(self):
        artifacts = [{"name": f"{site.package}-{attempt}", "expired": False} for site in SITES.values() for attempt in (1, 2)]
        for site in SITES.values():
            self.assertEqual({"name": site.package + "-2", "expired": False}, select_artifact(site, artifacts, 2))
            self.assertIsNone(select_artifact(site, artifacts, 3))
            self.assertIsNone(select_artifact(site, [{"name": site.package + "-1", "expired": True}], 1))

    def test_the_token_goes_only_to_github_and_the_package_only_comes_by_https(self):
        with patch("pull_release.build_opener") as opener:
            api(RUNS, "segredo")
        request, = opener.return_value.open.call_args.args
        self.assertEqual(("https", "api.github.com", "2026-03-10"), (request.type, request.host, request.get_header("X-github-api-version")))
        # O urllib repete no destino do redirecionamento só o que está em `headers`.
        self.assertEqual((False, "Bearer segredo"), ("Authorization" in request.headers, request.get_header("Authorization")))
        with self.assertRaisesRegex(ValueError, "HTTPS"):
            SecureRedirect().redirect_request(request, None, 302, "", {}, "http://armazenamento.example/pacote")


class PullTest(Host):
    """O servidor com o GitHub ao lado: cada execução da lista tem os pacotes que o workflow subiu."""
    site_name = "staging"

    def setUp(self):
        super().setUp()
        (self.site.config / "actions-token").write_text("token\n", encoding="utf-8")
        self.runs, self.packages = [], {}
        self.replace(patch("pull_release.api", side_effect=self.github))
        if os.name == "nt":
            self.replace(patch("pull_release.host_lock", return_value=nullcontext()))

    def offer(self, version, sha, number, attempt=1):
        """O job do deploy subiu o pacote de [version] e espera o recibo."""
        zipped = io.BytesIO()
        with ZipFile(zipped, "w") as package:
            package.write(self.bundle(version), "release.tar.gz")
        identifier = number * 10 + attempt
        self.runs = [{**RUN, "head_sha": sha, "run_number": number, "id": number, "run_attempt": attempt}]
        self.packages[identifier] = zipped.getvalue()
        self.artifacts = [{"id": identifier, "name": f"{self.site.package}-{attempt}", "expired": False,
                           "digest": "sha256:" + hashlib.sha256(zipped.getvalue()).hexdigest()}]
        return {"sha": sha, "run": number, "attempt": attempt, "artifact": identifier}

    def github(self, path, token):
        self.assertEqual("token", token)
        if path == RUNS:
            return io.BytesIO(json.dumps({"workflow_runs": self.runs}).encode())
        if path.startswith("runs/"):
            return io.BytesIO(json.dumps({"artifacts": self.artifacts}).encode())
        return io.BytesIO(self.packages[int(path.split("/")[1])])

    def receipt(self):
        return json.loads(self.public()["financeiro-release.json"])


class PollTest(PullTest):
    def test_the_receipt_names_the_package_of_this_attempt_without_a_new_activation(self):
        self.offer("um", A, 1)
        poll(self.site, bootstrap=True)
        self.commands.clear()
        again = self.offer("um", A, 1, attempt=2)
        # O pacote da versão que já está no ar não é baixado de novo.
        self.packages.clear()
        poll(self.site)
        self.assertEqual(({"proof": release_proof(KEY, again)}, []), (self.receipt(), self.commands))

    def test_a_package_that_github_did_not_register_is_refused(self):
        self.offer("um", A, 1)
        self.artifacts[0]["digest"] = "sha256:" + "0" * 64
        with self.assertRaisesRegex(ValueError, "GitHub registrou"):
            poll(self.site, bootstrap=True)
        self.assertEqual(({".htaccess": b"Apache"}, []), (self.public(), self.commands))

    def test_an_interrupted_update_is_undone_even_without_a_package_waiting(self):
        self.offer("um", A, 1)
        poll(self.site, bootstrap=True)
        self.offer("quebrada", B, 2)
        self.broken_by = KeyboardInterrupt()
        with self.assertRaises(KeyboardInterrupt):
            poll(self.site)
        # O job terminou, e o GitHub nem responde: a versão que ficou no meio não espera por outro pacote para sair.
        with patch("pull_release.api", side_effect=URLError("sem rede")), self.assertRaises(URLError):
            poll(self.site)
        self.assertEqual(({"lufan-financeiro.jar": b"um"}, {"sha": A, "run": 1}), (self.running, self.state()))
        self.assertFalse((self.site.store / "pending.json").exists())

    def test_the_timer_never_does_the_first_installation(self):
        self.offer("um", A, 1)
        with self.assertRaisesRegex(SystemExit, "--bootstrap"):
            poll(self.site)
        self.artifacts = []
        with self.assertRaisesRegex(SystemExit, "Nenhum pacote"):
            poll(self.site, bootstrap=True)
        self.assertEqual(({".htaccess": b"Apache"}, []), (self.public(), self.commands))


class RehearsalTest(PullTest):
    """Instalar, atualizar, falhar e voltar, com os mesmos programas do CI e do servidor; só a rede e o systemd são de mentira."""
    HEADERS = {"X-Frame-Options": "DENY"}

    def internet(self, url):
        """O endereço público, servido da pasta pública, e o login do ERP."""
        headers = Message()
        headers["X-Frame-Options"] = "DENY"
        path = url.removeprefix(self.site.origin)
        if path == "/api/ready":
            return self.fetch(f"http://127.0.0.1:{self.site.port}/api/ready")
        if url == self.site.issuer + "/.well-known/openid-configuration":
            return headers, json.dumps({"issuer": self.site.issuer}).encode()
        return headers, self.public()[{"/": "index.page", "/index.html": "index.page"}.get(path, path[1:])]

    def job(self, folder, receipt):
        """O que o job do deploy confere no GitHub depois de subir o pacote."""
        with patch("public_release.fetch", side_effect=self.internet), patch("public_release.redirect_of", return_value=self.site.origin + "/"):
            self.assertTrue(public_release.confirmed(self.site, release_proof(KEY, receipt), 0))
            public_release.verify(self.site, folder / "web", self.HEADERS)

    def test_install_update_fail_and_go_back(self):
        first = self.offer("um", A, 1)
        pull_release.main(["staging", "--bootstrap"])
        self.job(self.built("um"), first)
        # O timer, dali em diante: sem pacote novo, nada muda.
        pull_release.main(["staging"])
        self.assertEqual(["restart"], self.commands)

        second = self.offer("dois", B, 2)
        pull_release.main(["staging"])
        self.job(self.built("dois"), second)
        installed = self.public()

        third = self.offer("quebrada", C, 3)
        with self.assertRaisesRegex(RuntimeError, "não ficou pronta"):
            pull_release.main(["staging"])
        # A versão anterior continua no ar inteira, e o job da que falhou não a aceita no lugar da dele.
        self.job(self.built("dois"), second)
        self.assertEqual({**installed, "assets/app-quebrada.js": b"quebrada"}, self.public())
        with patch("public_release.fetch", side_effect=self.internet):
            self.assertFalse(public_release.confirmed(self.site, release_proof(KEY, third), 0))

        fourth = self.offer("tres", C, 4)
        pull_release.main(["staging"])
        self.job(self.built("tres"), fourth)


if __name__ == "__main__":
    unittest.main()
