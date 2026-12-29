"""O infra/backup/backup.sh, com um mariadb-dump de mentira no PATH."""
import gzip
import os
import subprocess
import tempfile
import unittest
from datetime import date
from pathlib import Path

from modules import ROOT
from test_infrastructure import posix_shell

# O nome do banco é o último argumento. O `quebrado` sai com erro, embora escreva a linha final; o `cortado` sai sem erro e sem ela.
DUMP = """#!/bin/bash
echo "conteudo de ${@: -1} por $MYSQL_PWD com $*"
[[ ${@: -1} == cortado ]] || echo '-- Dump completed on hoje'
[[ ${@: -1} != quebrado ]]
"""
TODAY = f"financeiro-{date.today()}.sql.gz"


class BackupTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.home = Path(temp.name)
        self.folder = self.home / ".local/share/lufan-financeiro/backup"
        self.folder.mkdir(parents=True)
        (self.home / "bin").mkdir()
        dump = self.home / "bin/mariadb-dump"
        dump.write_text(DUMP, encoding="utf-8", newline="\n")
        dump.chmod(0o755)

    def run_backup(self, database):
        # O bash do Git, no Windows, traduz o PATH que recebe.
        env = {**os.environ, "HOME": self.home.as_posix(), "PATH": str(self.home / "bin") + os.pathsep + os.environ["PATH"],
               "DB_URL": f"jdbc:mariadb://127.0.0.1:3306/{database}?a=b", "DB_USER": "dados", "DB_PASSWORD": "senha-dados",
               "DB_MIGRATE_USER": "dono", "DB_MIGRATE_PASSWORD": "senha-dono"}
        bash = Path(posix_shell()).with_name("bash.exe" if os.name == "nt" else "bash")
        return subprocess.run([bash, str(ROOT / "infra/backup/backup.sh")], env=env, capture_output=True, check=False)

    def old(self, *names):
        """Arquivos de 1970."""
        for name in names:
            (self.folder / name).parent.mkdir(exist_ok=True)
            (self.folder / name).write_bytes(b"")
            os.utime(self.folder / name, (0, 0))

    def names(self):
        return {path.relative_to(self.folder).as_posix() for path in self.folder.rglob("*") if path.is_file()}

    def test_copies_the_database_with_the_migration_account_and_drops_only_its_own_old_copies(self):
        others = {"erp-2026-01-01.sql.gz", "login-2026-01-01.sql.gz", "financeiro-antes-do-corte.sql.gz", "financeiro-2026-01-01.sql.gz.bak",
                  "guardado/financeiro-2026-01-01.sql.gz", "../financeiro-2026-01-01.sql.gz"}
        self.old("financeiro-2026-01-01.sql.gz", *others)
        recent = self.folder / "financeiro-2026-01-02.sql.gz"
        recent.write_bytes(b"")
        ran = self.run_backup("financeiro")
        self.assertEqual(0, ran.returncode, ran.stderr)
        with gzip.open(self.folder / TODAY, "rt", encoding="utf-8") as copy:
            text = copy.read()
        self.assertIn("conteudo de financeiro por senha-dono", text)
        for option in ("--single-transaction", "--triggers", "--routines", "--user=dono"):
            self.assertIn(option, text)
        self.assertEqual({TODAY, recent.name, "ultimo-erro.log", *others} - {"../financeiro-2026-01-01.sql.gz"}, self.names())
        self.assertTrue((self.folder.parent / "financeiro-2026-01-01.sql.gz").exists())
        self.assertEqual("", (self.folder / "ultimo-erro.log").read_text(encoding="utf-8"))

    def test_a_copy_that_fails_or_ends_early_is_reported_and_keeps_the_previous_ones(self):
        for database in ("quebrado", "cortado"):
            with self.subTest(database=database):
                self.old("financeiro-2026-01-01.sql.gz")
                self.assertEqual(1, self.run_backup(database).returncode)
                self.assertIn("O backup falhou", (self.folder / "ultimo-erro.log").read_text(encoding="utf-8"))
                self.assertEqual({"financeiro-2026-01-01.sql.gz", "ultimo-erro.log"}, self.names())

    @unittest.skipIf(os.name == "nt", "as permissões do Linux")
    def test_only_the_owner_reads_the_copy(self):
        self.assertEqual(0, self.run_backup("financeiro").returncode)
        self.assertEqual(0o600, (self.folder / TODAY).stat().st_mode & 0o777)


if __name__ == "__main__":
    unittest.main()
