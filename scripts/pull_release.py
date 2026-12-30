#!/usr/bin/env python3
"""Busca no GitHub Actions o pacote verificado deste ambiente e o ativa. Um timer do systemd o chama; a primeira versão entra à mão, com
--bootstrap, enquanto o job do deploy espera o recibo (docs/deploy.md).

    python3 pull_release.py staging [--bootstrap]
"""
import argparse
import hashlib
import json
import re
import shutil
import sys
import tempfile
from pathlib import Path
from urllib.parse import urlsplit
from urllib.request import HTTPRedirectHandler, Request, build_opener
from zipfile import ZipFile

from deploy_release import AGENT, SITES, host_lock, promote, publish_receipt, read_json, recover

REPO = "JoaoCareta/lufan-financeiro"
WORKFLOW = ".github/workflows/verify.yml"
API = f"https://api.github.com/repos/{REPO}/actions/"
# Sem o filtro `status`: o GitHub pode deixar de fora um deploy em andamento. Quem confere o estado é o eligible().
RUNS = "workflows/verify.yml/runs?event=push&branch=master&per_page=10"
# Sem versão pedida, a resposta muda sozinha quando o GitHub encerra a mais antiga.
API_VERSION = "2026-03-10"
CHUNK_BYTES = 1024 * 1024


class SecureRedirect(HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        if urlsplit(newurl).scheme != "https":
            raise ValueError("O pacote só é baixado por HTTPS.")
        return super().redirect_request(req, fp, code, msg, headers, newurl)


def api(path, token):
    request = Request(API + path, headers={"User-Agent": AGENT, "X-GitHub-Api-Version": API_VERSION})
    # O download é redirecionado para o armazenamento, com o endereço assinado: o token só vai ao GitHub.
    request.add_unredirected_header("Authorization", "Bearer " + token)
    return build_opener(SecureRedirect()).open(request, timeout=60)


def eligible(run, active_run):
    return (run["event"] == "push" and run["head_branch"] == "master" and run["head_repository"]["full_name"] == REPO
            and run["status"] == "in_progress" and run["path"] == WORKFLOW and run["run_number"] >= active_run
            and re.fullmatch("[0-9a-f]{40}", run["head_sha"]) is not None)


def select_artifact(site, artifacts, attempt):
    name = f"{site.package}-{attempt}"
    return next((artifact for artifact in artifacts if artifact["name"] == name and not artifact["expired"]), None)


def install(site, run, artifact, token, bootstrap):
    with tempfile.TemporaryDirectory(dir=str(site.store)) as temp:
        archive, bundle, digest = Path(temp) / "artifact.zip", Path(temp) / "release.tar.gz", hashlib.sha256()
        with api("artifacts/{}/zip".format(int(artifact["id"])), token) as reply, archive.open("wb") as output:
            for chunk in iter(lambda: reply.read(CHUNK_BYTES), b""):
                output.write(chunk)
                digest.update(chunk)
        if artifact["digest"] != "sha256:" + digest.hexdigest():
            raise ValueError("O pacote baixado não é o que o GitHub registrou.")
        with ZipFile(str(archive)) as package, package.open("release.tar.gz") as source, bundle.open("wb") as output:
            shutil.copyfileobj(source, output)
        promote(site, run["head_sha"], run["run_number"], bundle, bootstrap)


def poll(site, bootstrap=False):
    # Antes de perguntar ao GitHub: a versão que ficou no meio sai mesmo sem outro pacote à espera.
    recover(site)
    active = read_json(site.store / "active.json")
    if not active and not bootstrap:
        raise SystemExit("Nenhuma versão instalada: a primeira entra com --bootstrap.")
    token = (site.config / "actions-token").read_text(encoding="utf-8").strip()
    with api(RUNS, token) as reply:
        runs = json.loads(reply.read().decode())["workflow_runs"]
    for run in sorted(runs, key=lambda each: each["run_number"]):
        if not eligible(run, active["run"] if active else 1):
            continue
        with api("runs/{}/artifacts?per_page=100".format(int(run["id"])), token) as reply:
            artifact = select_artifact(site, json.loads(reply.read().decode())["artifacts"], run["run_attempt"])
        if artifact is None:
            continue
        release = {"sha": run["head_sha"], "run": run["run_number"]}
        if active != release:
            install(site, run, artifact, token, bootstrap=not active)
            active = read_json(site.store / "active.json")
        if active != release:
            raise RuntimeError("O servidor não ativou a versão esperada.")
        publish_receipt(site, dict(release, attempt=run["run_attempt"], artifact=artifact["id"]))
    if not active:
        raise SystemExit("Nenhum pacote deste ambiente à espera no GitHub Actions.")


def main(argv):
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("site", choices=sorted(SITES))
    parser.add_argument("--bootstrap", action="store_true")
    args = parser.parse_args(argv)
    with host_lock(SITES[args.site]):
        poll(SITES[args.site], args.bootstrap)


if __name__ == "__main__":
    main(sys.argv[1:])
