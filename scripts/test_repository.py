"""O legado, os documentos de apoio e os segredos nunca entram no repositório, que é público; e o índice dos ADRs diz o que eles dizem."""

import re
import subprocess
import unittest

from modules import ROOT

PRIVATE_FOLDERS = ("legado/", "docs/erp/", "docs/mapeamento/")


def git(*args):
    return subprocess.run(["git", *args], capture_output=True, text=True, check=False)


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


class DecisionsTest(unittest.TestCase):
    def test_the_index_repeats_the_title_of_every_decision(self):
        folder = ROOT / "docs/adr"
        index = re.findall(r"^\| \[(\d{4})\]\((.+?)\) \| (.+) \|$", (folder / "README.md").read_text(encoding="utf-8"), re.MULTILINE)
        titles = [(path.name, path.read_text(encoding="utf-8").splitlines()[0]) for path in sorted(folder.glob("[0-9]*.md"))]
        self.assertNotEqual([], titles)
        self.assertEqual(titles, [(name, f"# {number}: {title}") for number, name, title in index])


if __name__ == "__main__":
    unittest.main()
