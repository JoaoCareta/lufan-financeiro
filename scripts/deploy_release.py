#!/usr/bin/env python3
"""Ativa no servidor uma versão verificada da API e da página, e devolve a anterior se ela não ficar pronta. Roda na conta que roda os
serviços; quem o chama no dia a dia é o pull_release.py. À mão, com o release.tar.gz ao lado (docs/deploy.md):

    python3 deploy_release.py production SHA EXECUÇÃO
    python3 deploy_release.py production SHA EXECUÇÃO --bootstrap    # a primeira instalação, com a pasta pública vazia

Roda com o Python do servidor, que pode ser antigo: sem sintaxe nova aqui nem no pull_release.py.
"""
import argparse
import hashlib
import hmac
import json
import os
import re
import shutil
import subprocess
import sys
import tarfile
import tempfile
import time
from contextlib import contextmanager
from http.client import HTTPException
from pathlib import Path, PurePosixPath
from typing import NamedTuple
from urllib.request import Request, urlopen
from uuid import uuid4

BUILT_PAGE = "index.html"
# O nginx da hospedagem entrega sozinho o que termina em .html, sem os cabeçalhos do .htaccess. Com outro nome, a página só sai pelo Apache.
PAGE = "index.page"
RECEIPT = "financeiro-release.json"
# O que a página tem fora de assets/. Sem um hash no nome, troca junto com ela, depois de a API ficar pronta.
ROOT_FILES = ("favicon.svg",)
READY_SECONDS, RETRY_SECONDS = 120, 2
KEY_BYTES = 32
AGENT = "Lufan-Financeiro-Deployment/1.0"


class Site(NamedTuple):
    """Uma instalação do Financeiro. O login é o do ERP do mesmo ambiente; o resto é só dela."""
    origin: str
    issuer: str
    port: int
    service: str
    folder: str
    public: str
    package: str

    @property
    def config(self):
        return Path.home() / ".config" / self.folder

    @property
    def store(self):
        return Path.home() / ".local/share" / self.folder

    @property
    def web(self):
        return Path.home() / self.public

    @property
    def api(self):
        """O link para a API da versão no ar, que a unidade do systemd usa."""
        return self.store / "api"


SITES = {
    "production": Site("https://financeiro.mundoeduk.lufan.com.br", "https://mundoeduk.lufan.com.br/auth/realms/industrial", 38082,
                       "financeiro-api", "lufan-financeiro", "public_html/financeiro", "financeiro-production"),
    "staging": Site("https://staging-financeiro.mundoeduk.lufan.com.br", "https://staging.mundoeduk.lufan.com.br/auth/realms/industrial", 38182,
                    "financeiro-api-staging", "lufan-financeiro-staging", "public_html/staging-financeiro", "financeiro-staging"),
}


# Arquivos.

def read_json(path):
    return json.loads(path.read_text(encoding="utf-8")) if path.exists() else None


def atomic_write(path, data, mode=0o644):
    """Escreve ao lado e troca de uma vez: quem lê nunca vê o arquivo pela metade."""
    handle, staged = tempfile.mkstemp(dir=str(path.parent))
    try:
        with os.fdopen(handle, "wb") as stream:
            stream.write(data)
            stream.flush()
            os.fsync(stream.fileno())
        os.chmod(staged, mode)
        os.replace(staged, str(path))
    finally:
        remove(Path(staged))


def remove(path):
    if os.path.lexists(str(path)):
        path.unlink()


def linked_api(site):
    if not site.api.is_symlink():
        raise ValueError(f"{site.api} precisa ser o link para a versão no ar.")
    return site.api.resolve(strict=True)


def switch_api(site, target):
    with tempfile.TemporaryDirectory(dir=str(site.store)) as temp:
        staged = Path(temp) / "api"
        staged.symlink_to(target, target_is_directory=True)
        os.replace(str(staged), str(site.api))


def web_files(web):
    """O que a versão põe na pasta pública além da página, com as pastas antes do que há nelas."""
    found = [item.relative_to(web) for item in sorted(web.rglob("*")) if item != web / BUILT_PAGE]
    unexpected = [path.as_posix() for path in found if path.parts[0] != "assets" and path.as_posix() not in ROOT_FILES]
    if unexpected:
        raise ValueError("A página trouxe arquivos que ninguém publica: " + ", ".join(unexpected))
    return found


def unpack_release(bundle, destination):
    """Extrai só arquivos e pastas comuns, dentro de api/ e web/."""
    with tarfile.open(str(bundle), "r:gz") as archive:
        for member in archive:
            path = PurePosixPath(member.name)
            if not path.parts or path.parts[0] not in ("api", "web") or ".." in path.parts or "\\" in member.name or ":" in member.name:
                raise ValueError("Caminho inesperado no pacote: " + member.name)
            target = destination / path
            if member.isdir():
                target.mkdir(parents=True, exist_ok=True)
            elif member.isfile():
                target.parent.mkdir(parents=True, exist_ok=True)
                with archive.extractfile(member) as source, target.open("xb") as output:
                    shutil.copyfileobj(source, output)
            else:
                raise ValueError("Entrada inesperada no pacote: " + member.name)
    for name in ["api/lib/lufan-financeiro.jar", *("web/" + name for name in (BUILT_PAGE, *ROOT_FILES))]:
        if not (destination / name).is_file():
            raise ValueError("Pacote incompleto: falta " + name)


def stored_release(site, bundle, release):
    """A pasta da versão, extraída uma vez por execução do Actions."""
    releases = site.store / "releases"
    releases.mkdir(exist_ok=True)
    directory = releases / "{run}-{sha}".format(**release)
    if not directory.exists():
        with tempfile.TemporaryDirectory(dir=str(releases)) as temp:
            staged = Path(temp) / "release"
            unpack_release(bundle, staged)
            web_files(staged / "web")
            os.rename(str(staged), str(directory))
    return directory


def publish_assets(source, web):
    """Os antigos ficam: a página já aberta ainda carrega o código dela."""
    docroot = web.resolve()
    for relative in web_files(source):
        if relative.as_posix() in ROOT_FILES:
            continue
        item, target = source / relative, docroot / relative
        if target.is_symlink() or target.resolve() != target:
            raise ValueError("Link inesperado na pasta pública: " + relative.as_posix())
        if item.is_dir():
            if not target.is_dir():
                target.mkdir()
                # O serviço roda com umask 077, e quem lê a pasta pública é outro usuário.
                target.chmod(0o755)
        elif not target.exists():
            atomic_write(target, item.read_bytes())
        elif target.read_bytes() != item.read_bytes():
            raise ValueError("Um asset já publicado tem outro conteúdo: " + relative.as_posix())


# O recibo e a prontidão.

def release_proof(key, receipt):
    """A prova do recibo: quem tem a mesma chave confirma a versão, e o site não a conta a ninguém."""
    canonical = json.dumps(receipt, sort_keys=True, separators=(",", ":")).encode()
    return hmac.new(key, canonical, hashlib.sha256).hexdigest()


def proof_key(site):
    key = (site.config / "release-proof-key").read_bytes().strip()
    if len(key) < KEY_BYTES:
        raise ValueError(f"A chave do recibo precisa de ao menos {KEY_BYTES} bytes.")
    return key


def publish_receipt(site, receipt):
    atomic_write(site.web / RECEIPT, json.dumps({"proof": release_proof(proof_key(site), receipt)}).encode())


def fetch(url):
    """Os cabeçalhos e o corpo, sem passar por cache."""
    request = Request(url + "?check=" + uuid4().hex, headers={"Cache-Control": "no-cache", "User-Agent": AGENT})
    with urlopen(request, timeout=5) as response:
        return response.headers, response.read()


def require_ready(answer):
    if json.loads(answer) != {"ready": True}:
        raise ValueError("A API não está pronta.")


def wait_ready(site):
    """Só a API: o login é do ERP, e a queda dele não pode devolver uma versão boa do Financeiro."""
    deadline = time.monotonic() + READY_SECONDS
    while True:
        try:
            return require_ready(fetch(f"http://127.0.0.1:{site.port}/api/ready")[1])
        except (OSError, HTTPException, ValueError) as error:
            if time.monotonic() >= deadline:
                raise RuntimeError(f"A API não ficou pronta em {READY_SECONDS} segundos: {error}") from error
            time.sleep(RETRY_SECONDS)


def systemctl(site, verb, check=True):
    subprocess.run(["systemctl", "--user", verb, site.service], check=check, stdin=subprocess.DEVNULL, timeout=READY_SECONDS)


# A ativação.

def previous_api(site, bootstrap):
    """A API no ar, ou nulo na primeira instalação, que só entra numa pasta pública vazia: o .htaccess, posto antes, não conta."""
    if not site.web.is_dir():
        raise ValueError(f"Falta a pasta pública {site.web}.")
    installed = os.path.lexists(str(site.api))
    if not bootstrap:
        if not installed or not (site.web / PAGE).is_file():
            raise ValueError("Nenhuma versão instalada: a primeira entra com --bootstrap.")
        return linked_api(site)
    found = sorted({item.name for item in site.web.iterdir()} - {".htaccess"})
    if installed or found:
        raise ValueError("--bootstrap só serve à primeira instalação, com a pasta pública vazia. Encontrei: " + (", ".join(found) or str(site.api)))
    return None


def undo_first(site, directory):
    """Volta ao que havia antes da primeira versão: nada. Apaga só o que ela trouxe."""
    # Sem conferir: com a unidade ainda por instalar, não há o que parar, e a pasta pública precisa voltar a ficar vazia.
    systemctl(site, "stop", check=False)
    remove(site.web / PAGE)
    for relative in reversed(web_files(directory / "web")):
        target = site.web / relative
        if target.is_dir():
            target.rmdir()
        else:
            remove(target)
    remove(site.api)


def restore(site, attempt):
    """Desfaz a ativação que não terminou. O diário só some no fim: se isto parar no meio, a próxima chamada recomeça daqui."""
    if attempt["previous"] is None:
        undo_first(site, Path(attempt["directory"]))
    else:
        atomic_write(site.web / PAGE, (site.store / "previous.page").read_bytes())
        switch_api(site, Path(attempt["previous"]))
        systemctl(site, "restart")
        wait_ready(site)
    remove(site.store / "pending.json")


def recover(site):
    """Desfaz a ativação que foi interrompida; a que terminou só perde o diário."""
    pending = site.store / "pending.json"
    interrupted = read_json(pending)
    if not interrupted:
        return
    if read_json(site.store / "active.json") == interrupted["release"]:
        remove(pending)
    else:
        restore(site, interrupted)


def activate(site, directory, attempt):
    if attempt["previous"] is None:
        publish_assets(directory / "web", site.web)
    switch_api(site, directory / "api")
    systemctl(site, "restart")
    wait_ready(site)
    for built, name in [(BUILT_PAGE, PAGE), *((name, name) for name in ROOT_FILES)]:
        atomic_write(site.web / name, (directory / "web" / built).read_bytes())
    atomic_write(site.store / "active.json", json.dumps(attempt["release"]).encode(), mode=0o600)


def promote(site, sha, run_number, bundle, bootstrap=False):
    """Ativa a versão, com a trava do servidor na mão. O diário, pending.json, desfaz a ativação interrompida."""
    if not re.fullmatch("[0-9a-f]{40}", sha) or run_number < 1:
        raise ValueError("O commit ou o número da execução não é válido.")
    proof_key(site)
    recover(site)
    pending = site.store / "pending.json"
    release, state = {"sha": sha, "run": run_number}, read_json(site.store / "active.json")
    if state and state["run"] >= run_number:
        if state["run"] == run_number and state != release:
            raise ValueError("Esta execução já publicou outro commit.")
        print("Esta versão, ou uma mais nova, já está no ar.")
        return
    previous = previous_api(site, bootstrap)
    directory = stored_release(site, bundle, release)
    if previous:
        # Antes do diário: um asset recusado aqui não reinicia a API que está no ar.
        publish_assets(directory / "web", site.web)
        atomic_write(site.store / "previous.page", (site.web / PAGE).read_bytes(), mode=0o600)
    attempt = {"release": release, "directory": str(directory), "previous": str(previous) if previous else None}
    atomic_write(pending, json.dumps(attempt).encode(), mode=0o600)
    try:
        activate(site, directory, attempt)
    except Exception:
        restore(site, attempt)
        raise
    remove(pending)
    publish_receipt(site, release)
    print("No ar: " + sha)


@contextmanager
def host_lock(site):
    """Uma ativação por vez neste ambiente, seja do timer ou de quem roda à mão."""
    import fcntl
    site.store.mkdir(mode=0o700, parents=True, exist_ok=True)
    with (site.store / "deploy.lock").open("a") as lock:
        fcntl.flock(lock.fileno(), fcntl.LOCK_EX)
        yield


def main(argv):
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("site", choices=sorted(SITES))
    parser.add_argument("sha")
    parser.add_argument("run_number", type=int)
    parser.add_argument("--bootstrap", action="store_true")
    args = parser.parse_args(argv)
    site = SITES[args.site]
    with host_lock(site):
        promote(site, args.sha, args.run_number, Path(__file__).resolve().with_name("release.tar.gz"), args.bootstrap)


if __name__ == "__main__":
    main(sys.argv[1:])
