"""Confere de fora, no GitHub Actions, que o endereço público entrega a versão verificada, com os cabeçalhos de segurança do .htaccess.

    python scripts/public_release.py staging                        # espera o recibo deste pacote e confere o site
    python scripts/public_release.py staging --still-serves PROVA   # antes da produção: o staging ainda tem a versão aprovada?
"""
import argparse
import json
import os
import re
import sys
import time
from html.parser import HTMLParser
from http.client import HTTPException
from pathlib import Path
from urllib.error import HTTPError
from urllib.request import HTTPRedirectHandler, Request, build_opener

from deploy_release import AGENT, BUILT_PAGE, RECEIPT, ROOT_FILES, SITES, fetch, release_proof, require_ready

ROOT = Path(__file__).resolve().parent.parent
ACTIVATION_SECONDS, STILL_SECONDS, RETRY_SECONDS = 600, 60, 10
NOT_FOUND = 404


class AssetLinks(HTMLParser):
    def __init__(self):
        super().__init__()
        self.paths = set()

    def handle_starttag(self, tag, attrs):
        self.paths.update(value for name, value in attrs if name in ("src", "href") and value and value.startswith("/assets/"))


def links(markup):
    parser = AssetLinks()
    parser.feed(markup)
    return parser.paths


def expected_headers(name):
    """Os cabeçalhos que o .htaccess do ambiente [name] põe em toda resposta."""
    text = (ROOT / "infra" / name / "htaccess").read_text(encoding="utf-8")
    return dict(re.findall(r'^ *Header always set ([\w-]+) "([^"]*)"$', text, re.MULTILINE))


def confirmed(site, proof, seconds):
    """Se o recibo público chega a esta prova dentro do prazo; o site reiniciando só é perguntado de novo."""
    deadline = time.monotonic() + seconds
    while True:
        try:
            if json.loads(fetch(f"{site.origin}/{RECEIPT}")[1]) == {"proof": proof}:
                return True
        except (OSError, HTTPException, ValueError):
            pass
        if time.monotonic() >= deadline:
            return False
        time.sleep(RETRY_SECONDS)


def require_headers(path, headers, expected):
    # Todos os valores: com um segundo Content-Security-Policy, o navegador obedeceria aos dois.
    wrong = [name for name, value in expected.items() if set(headers.get_all(name, [])) != {value}]
    if wrong:
        raise ValueError(f"Em {path}, estes cabeçalhos não são os do .htaccess do repositório: {', '.join(wrong)}")


class StayHere(HTTPRedirectHandler):
    def redirect_request(self, *_):
        """Nulo: o redirecionamento não é seguido e volta como um HTTPError."""


def redirect_of(url):
    """Para onde [url] redireciona, ou nulo se ele mesmo responde."""
    try:
        with build_opener(StayHere()).open(Request(url, headers={"User-Agent": AGENT}), timeout=5):
            return None
    except HTTPError as error:
        with error:
            return error.headers["Location"]


def verify(site, web, expected):
    require_ready(fetch(site.origin + "/api/ready")[1])
    if json.loads(fetch(site.issuer + "/.well-known/openid-configuration")[1])["issuer"] != site.issuer:
        raise ValueError("O login responde por outro emissor.")
    headers, page = fetch(site.origin + "/")
    require_headers("/", headers, expected)
    try:
        require_headers("/" + BUILT_PAGE, fetch(f"{site.origin}/{BUILT_PAGE}")[0], expected)
    except HTTPError as error:
        # O nginx da hospedagem pode responder ele mesmo que o arquivo não existe: também serve.
        if error.code != NOT_FOUND:
            raise
    if not (redirect_of(site.origin.replace("https:", "http:") + "/") or "").startswith(site.origin + "/"):
        raise ValueError("O endereço também abre sem HTTPS. Ligue o redirecionamento no painel da hospedagem (docs/deploy.md).")
    wanted = links((web / BUILT_PAGE).read_text(encoding="utf-8"))
    if not wanted or links(page.decode("utf-8")) != wanted:
        raise ValueError("A página pública é de outra versão.")
    for item in [*sorted((web / "assets").rglob("*")), *(web / name for name in ROOT_FILES)]:
        path = item.relative_to(web).as_posix()
        if item.is_file() and fetch(f"{site.origin}/{path}")[1] != item.read_bytes():
            raise ValueError("Arquivo público diferente do verificado: " + path)


def main(argv):
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("site", choices=sorted(SITES))
    parser.add_argument("--still-serves", metavar="PROVA")
    args = parser.parse_args(argv)
    site = SITES[args.site]
    if args.still_serves is not None:
        # A aprovação pode vir horas depois, com outro merge já em teste no lugar deste.
        if not confirmed(site, args.still_serves, STILL_SECONDS):
            sys.exit("O endereço já não tem esta versão: aprove a execução mais recente.")
        return
    receipt = {"sha": os.environ["GITHUB_SHA"], "run": int(os.environ["GITHUB_RUN_NUMBER"]),
               "attempt": int(os.environ["GITHUB_RUN_ATTEMPT"]), "artifact": int(os.environ["RELEASE_ARTIFACT_ID"])}
    proof = release_proof(os.environ["RELEASE_PROOF_KEY"].strip().encode(), receipt)
    if not confirmed(site, proof, ACTIVATION_SECONDS):
        sys.exit("O servidor não confirmou esta versão em dez minutos.")
    with open(os.environ["GITHUB_OUTPUT"], "a", encoding="utf-8") as output:
        output.write(f"proof={proof}\n")
    verify(site, Path("artifacts/web"), expected_headers(args.site))


if __name__ == "__main__":
    main(sys.argv[1:])
