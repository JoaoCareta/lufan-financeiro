"""Junta a API e a página que o CI verificou num pacote só, o que o servidor baixa e ativa (deploy_release.py)."""
import tarfile
import tempfile
from pathlib import Path

from deploy_release import BUILT_PAGE, ROOT_FILES

# O aviso que o proxy do login mostra quando ele cai. No servidor o login fica no endereço do ERP, e nada aqui o abriria.
LOCAL_ONLY = {"login-indisponivel.html"}


def build_bundle(api, web, bundle):
    archives = sorted(api.glob("*.tar"))
    if len(archives) != 1 or not (web / BUILT_PAGE).is_file():
        raise ValueError("Faltam a distribuição da API, num .tar só, e a página compilada.")
    files = [item for item in sorted(web.iterdir()) if item.name not in LOCAL_ONLY]
    if unexpected := [item.name for item in files if item.name not in (BUILT_PAGE, "assets", *ROOT_FILES)]:
        raise ValueError(f"A página trouxe arquivos que ninguém publica: {', '.join(unexpected)}. Inclua-os em ROOT_FILES ou em LOCAL_ONLY.")
    with tempfile.TemporaryDirectory() as temp:
        with tarfile.open(archives[0]) as distribution:
            distribution.extractall(temp, filter="data")
        roots = list(Path(temp).iterdir())
        if len(roots) != 1 or not (roots[0] / "lib/lufan-financeiro.jar").is_file():
            raise ValueError("A distribuição da API está incompleta.")
        with tarfile.open(bundle, "w:gz", compresslevel=1) as release:
            release.add(roots[0], arcname="api")
            for item in files:
                release.add(item, arcname="web/" + item.name)


if __name__ == "__main__":
    build_bundle(Path("artifacts/api"), Path("artifacts/web"), Path("release.tar.gz"))
