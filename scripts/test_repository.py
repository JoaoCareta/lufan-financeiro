"""O legado, os documentos de apoio e os segredos nunca entram no repositório, que é público; o índice dos ADRs diz o que eles dizem; e
todo link entre os documentos leva a algum lugar."""

import posixpath
import re
import subprocess
import unittest
from pathlib import PurePosixPath
from urllib.parse import unquote

from modules import ROOT

PRIVATE_FOLDERS = ("legado/", "docs/erp/", "docs/mapeamento/")
FENCE = re.compile(r"^```.*?^```", re.MULTILINE | re.DOTALL)
# O link do texto, `[a](x.md)`, e o de referência, `[a]: x.md`.
LINK = re.compile(r"(?:\]\(|^ {0,3}\[[^\]^][^\]]*\]:\s*)<?([^)\s>]+)", re.MULTILINE)
SCHEME = re.compile(r"[a-z][a-z0-9+.-]*:")


def git(*args):
    return subprocess.run(["git", *args], capture_output=True, encoding="utf-8", check=False)


def anchors(text):
    """As âncoras que o GitHub dá aos títulos: em minúsculas, sem pontuação e com hífen no lugar do espaço."""
    return {re.sub(r"[^\w -]", "", title.lower()).replace(" ", "-") for title in re.findall(r"^#+ (.+)$", FENCE.sub("", text), re.MULTILINE)}


def broken_links(documents, files):
    """Os links relativos de [documents] (caminho → texto) que não levam a um dos [files] nem a uma pasta deles, ou levam a um título que o
    documento não tem. O limite: não confere o endereço de fora, a referência usada sem definição, o link escrito em HTML nem o caminho com
    espaço."""
    places = files | {str(folder) for name in files for folder in PurePosixPath(name).parents}
    broken = []
    for document, text in documents.items():
        for link in LINK.findall(re.sub(r"`[^`\n]*`", "", FENCE.sub("", text))):
            path, _, anchor = unquote(link).partition("#")
            target = posixpath.normpath(posixpath.join(posixpath.dirname(document), path)) if path else document
            titles = anchors(documents[target]) if target in documents else {anchor}
            if not SCHEME.match(link) and (target not in places or anchor and anchor not in titles):
                broken.append(f"{document}: {link}")
    return broken


class Repository(unittest.TestCase):
    def test_legacy_is_ignored(self):
        # index.php, e não .env: o .gitignore do próprio legado já esconde o .env e o teste passaria sem a nossa regra.
        self.assertEqual(git("check-ignore", "-q", "legado/public_html/index.php").returncode, 0)

    def test_support_documents_are_ignored(self):
        for document in ("docs/erp/nota.md", "docs/mapeamento/nota.md"):
            self.assertEqual(git("check-ignore", "-q", document).returncode, 0, document)

    def test_nothing_private_is_tracked(self):
        tracked = git("ls-files").stdout.splitlines()
        private = [f for f in tracked if f.startswith(PRIVATE_FOLDERS) or f.rsplit("/", 1)[-1].startswith(".env")]
        self.assertEqual(private, [])


class LinksTest(unittest.TestCase):
    def test_every_link_between_documents_leads_to_a_file_and_a_title(self):
        # O arquivo novo, ainda fora do git, já conta; o ignorado não: quem lê o repositório não o tem.
        files = {name for name in git("ls-files", "-z", "--cached", "--others", "--exclude-standard").stdout.split("\0") if name}
        documents = {name: (ROOT / name).read_text(encoding="utf-8") for name in files if name.endswith(".md")}
        self.assertIn("docs/README.md", documents)
        self.assertEqual([], sorted(broken_links(documents, files)))

        sample = {"docs/a.md": "# O `b`: um título\n[`certo`](../README.md) [certo](a.md#o-b-um-título) [certo](#o-b-um-t%C3%ADtulo)\n"
                               "[certo](https://x.example/b.md#c) `[código](b.md)`\n```\n[código](b.md)\n# Código\n```\n"
                               "[certo](../docs/) [certo](..) [certo](mailto:pessoa@empresa.example) [certo][a]\n\n[a]: <a.md#o-b-um-título>\n"
                               "[errado](b.md) [errado](../../README.md) [errado](#código) [errado](a.md#outro) [errado](adr/) [errado][b]\n\n"
                               "[b]: c.md 'Título'\n"}
        self.assertEqual([f"docs/a.md: {link}" for link in ("b.md", "../../README.md", "#código", "a.md#outro", "adr/", "c.md")],
                         broken_links(sample, {"README.md", "docs/a.md"}))


class DecisionsTest(unittest.TestCase):
    def test_the_index_repeats_the_title_of_every_decision(self):
        folder = ROOT / "docs/adr"
        index = re.findall(r"^\| \[(\d{4})\]\((.+?)\) \| (.+) \|$", (folder / "README.md").read_text(encoding="utf-8"), re.MULTILINE)
        titles = [(path.name, path.read_text(encoding="utf-8").splitlines()[0]) for path in sorted(folder.glob("[0-9]*.md"))]
        self.assertNotEqual([], titles)
        self.assertEqual(titles, [(name, f"# {number}: {title}") for number, name, title in index])


if __name__ == "__main__":
    unittest.main()
