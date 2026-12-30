import json
import os
import tempfile
import unittest
from email.message import Message
from http.client import IncompleteRead
from http.server import BaseHTTPRequestHandler, HTTPServer
from pathlib import Path
from threading import Thread
from unittest.mock import patch
from urllib.error import HTTPError, URLError

import public_release
from deploy_release import SITES, release_proof
from public_release import confirmed, expected_headers, redirect_of, require_headers, verify

SITE = SITES["production"]
KEY = "k" * 64


class PublicReleaseTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.web, self.plain = Path(temp.name), SITE.origin + "/"
        (self.web / "assets").mkdir()
        (self.web / "assets/app.js").write_bytes(b"app")
        (self.web / "favicon.svg").write_bytes(b"icone")
        (self.web / "index.html").write_text('<script src="/assets/app.js"></script>', encoding="utf-8")
        # O que o endereço público responde: o corpo e os cabeçalhos de cada caminho.
        page = ('<script src="/cdn/loader.js"></script><script src="/assets/app.js"></script>', {"X-Frame-Options": ["DENY"]})
        self.answers = {
            SITE.origin + "/api/ready": ('{"ready":true}', {}), SITE.origin + "/": page, SITE.origin + "/index.html": page,
            SITE.issuer + "/.well-known/openid-configuration": (json.dumps({"issuer": SITE.issuer}), {}),
            SITE.origin + "/assets/app.js": ("app", {}), SITE.origin + "/favicon.svg": ("icone", {}),
        }

    def fetch(self, url):
        body, values = self.answers[url]
        if isinstance(body, Exception):
            raise body
        headers = Message()
        for name, each in values.items():
            for value in each:
                headers[name] = value
        return headers, body.encode()

    def redirect_of(self, url):
        self.assertEqual(SITE.origin.replace("https:", "http:") + "/", url)
        return self.plain

    def verify(self, **changes):
        with patch.dict(self.answers, {SITE.origin + path: answer for path, answer in changes.items()}), \
                patch("public_release.fetch", side_effect=self.fetch), patch("public_release.redirect_of", side_effect=self.redirect_of):
            verify(SITE, self.web, {"X-Frame-Options": "DENY"})

    def test_the_markup_of_the_cdn_is_accepted_and_another_version_is_not(self):
        self.verify()
        for path, answer in (("/api/ready", '{"ready":false}'), ("/", '<script src="/assets/antigo.js"></script>'), ("/assets/app.js", "antigo"),
                             ("/favicon.svg", "antigo")):
            with self.subTest(path=path), self.assertRaises(ValueError):
                self.verify(**{path: (answer, {"X-Frame-Options": ["DENY"]})})
        self.answers[SITE.issuer + "/.well-known/openid-configuration"] = ('{"issuer":"https://outro.example"}', {})
        with self.assertRaisesRegex(ValueError, "emissor"):
            self.verify()

    def test_the_page_needs_the_headers_by_both_addresses(self):
        body, _ = self.answers[SITE.origin + "/"]
        for path in ("/", "/index.html"):
            for values in ([], ["SAMEORIGIN"], ["DENY", "SAMEORIGIN"]):
                with self.subTest(path=path, values=values), self.assertRaisesRegex(ValueError, f"Em {path}, .*X-Frame-Options"):
                    self.verify(**{path: (body, {"X-Frame-Options": values})})
        self.verify(**{"/index.html": (HTTPError("", 404, "", Message(), None), {})})
        with self.assertRaises(HTTPError):
            self.verify(**{"/index.html": (HTTPError("", 500, "", Message(), None), {})})

    def test_the_headers_that_the_hosting_repeats_do_not_stop_the_deploy(self):
        # Medido em 29/12/2026: o nginx da hospedagem soma estes dois aos do .htaccess, e o Cloudflare não os junta.
        for name in SITES:
            headers = Message()
            for header, value in [*expected_headers(name).items(), ("Strict-Transport-Security", "max-age=31536000"), ("X-Content-Type-Options", "nosniff")]:
                headers[header] = value
            require_headers("/", headers, expected_headers(name))

    def test_the_address_without_https_only_leads_to_the_one_with_it(self):
        for self.plain in (None, "http://financeiro.mundoeduk.lufan.com.br/", "https://financeiro.mundoeduk.lufan.com.br.outro.example/"):
            with self.subTest(plain=self.plain), self.assertRaisesRegex(ValueError, "sem HTTPS.*docs/deploy.md"):
                self.verify()

        class Plain(BaseHTTPRequestHandler):
            def do_GET(self):
                self.send_response(301 if self.path == "/muda" else 200)
                self.send_header("Location", "https://seguro.example/")
                self.end_headers()

            def log_message(self, *_):
                """Sem o registro de cada pedido no meio do resultado."""

        with HTTPServer(("127.0.0.1", 0), Plain) as server:
            Thread(target=server.serve_forever, daemon=True).start()
            address = f"http://127.0.0.1:{server.server_port}"
            # O destino não é visitado: ele nem existe.
            self.assertEqual(("https://seguro.example/", None), (redirect_of(address + "/muda"), redirect_of(address + "/")))
            server.shutdown()

    def test_only_the_expected_receipt_confirms_and_the_wait_has_an_end(self):
        answers = [URLError("reiniciando"), ConnectionResetError(), IncompleteRead(b""), (None, b"<html>"), (None, b'{"proof":"antiga"}'), (None, b'{"proof":"esperada"}')]
        with patch("public_release.time.sleep"), patch("public_release.fetch", side_effect=answers) as fetch:
            self.assertTrue(confirmed(SITE, "esperada", 60))
        self.assertEqual(6, fetch.call_count)
        with patch("public_release.fetch", return_value=(None, b'{"proof":"outra"}')):
            self.assertFalse(confirmed(SITE, "esperada", 0))

    def test_the_job_proves_its_own_package_and_hands_the_proof_over(self):
        output = self.web / "saida"
        variables = {"GITHUB_SHA": "a" * 40, "GITHUB_RUN_NUMBER": "7", "GITHUB_RUN_ATTEMPT": "2", "RELEASE_ARTIFACT_ID": "91",
                     "RELEASE_PROOF_KEY": KEY + "\n", "GITHUB_OUTPUT": str(output)}
        proof = release_proof(KEY.encode(), {"sha": "a" * 40, "run": 7, "attempt": 2, "artifact": 91})
        with patch.dict(os.environ, variables), patch("public_release.confirmed", return_value=True) as confirm, \
                patch("public_release.verify") as check, patch("public_release.expected_headers", return_value={}):
            public_release.main(["production"])
            self.assertEqual((SITE, proof, 600), confirm.call_args.args)
            self.assertEqual((f"proof={proof}\n", 1), (output.read_text(encoding="utf-8"), check.call_count))
            confirm.return_value = False
            with self.assertRaisesRegex(SystemExit, "não confirmou"):
                public_release.main(["production"])

    def test_production_stops_when_staging_already_has_another_version(self):
        with patch("public_release.confirmed", return_value=False) as confirm:
            # A prova vazia, de um staging que não a entregou, também para.
            for proof in ("prova", ""):
                with self.assertRaisesRegex(SystemExit, "mais recente"):
                    public_release.main(["staging", "--still-serves", proof])
                self.assertEqual((SITES["staging"], proof, 60), confirm.call_args.args)
            confirm.return_value = True
            public_release.main(["staging", "--still-serves", "prova"])


if __name__ == "__main__":
    unittest.main()
