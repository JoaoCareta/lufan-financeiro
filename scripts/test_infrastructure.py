"""O que os workflows, o proxy e os scripts do PowerShell não podem perder sem que ninguém note."""
import os
import re
import subprocess
import unittest

from modules import ROOT, present

WORKFLOWS = present(sorted((ROOT / ".github/workflows").glob("*.y*ml")), "workflow")
PINNED = re.compile(r"@[0-9a-f]{40}( |$)")


def lines(pattern):
    """As linhas dos workflows que têm [pattern], como `arquivo: linha`."""
    return [f"{path.name}: {line.strip()}" for path in WORKFLOWS
            for line in path.read_text(encoding="utf-8").splitlines() if re.search(pattern, line)]


class WorkflowTest(unittest.TestCase):
    def test_every_action_is_pinned_by_its_commit(self):
        used = present(lines(r"^\s*(- )?uses:"), "uses: nos workflows")
        self.assertEqual([], [line for line in used if not PINNED.search(line)])

    def test_only_the_scripts_of_the_package_run(self):
        # O npx baixa e executa um pacote fora do package-lock.json.
        self.assertEqual([], lines(r"\bnpx\b"))

    def test_the_final_check_waits_for_every_job(self):
        # O GitHub exige só a "Verificação final": um job fora do `needs` dela falharia sem barrar o merge.
        jobs = (ROOT / ".github/workflows/verify.yml").read_text(encoding="utf-8").split("\njobs:\n")[1]
        names = present(re.findall(r"^  ([\w-]+):$", jobs, re.M), "job no verify.yml")
        needs = jobs.split("\n  verify:\n")[1].split("needs: [")[1].split("]")[0].split(", ")
        self.assertCountEqual([name for name in names if name != "verify"], needs)


class ProxyTest(unittest.TestCase):
    def test_the_api_receives_the_address_of_the_connection(self):
        # A prova com o proxy no ar é a da jornada do histórico (frontend/e2e/history.spec.ts).
        conf = (ROOT / "infra/nginx.conf").read_text(encoding="utf-8")
        blocks = present([block for block in re.findall(r"location [^{]*\{([^}]*)\}", conf) if "http://api:" in block], "repasse à API")
        for block in blocks:
            self.assertIn("proxy_set_header X-Forwarded-For $remote_addr;", block)

    def test_the_login_out_of_reach_has_a_page_of_its_own(self):
        conf = (ROOT / "infra/nginx.conf").read_text(encoding="utf-8")
        login = next(block for block in re.findall(r"location [^{]*\{([^}]*)\}", conf) if "http://identity:" in block)
        page = re.search(r"error_page 502 503 504 /([\w-]+\.html);", login)
        self.assertIsNotNone(page, "o login fora do ar mostraria o erro do nginx")
        # O Vite só leva ao dist a página que o vite.config.ts cita.
        self.assertIn(f'"{page[1]}"', (ROOT / "frontend/vite.config.ts").read_text(encoding="utf-8"))
        self.assertIn("Login indisponível", (ROOT / "frontend" / page[1]).read_text(encoding="utf-8"))


class EnvironmentTest(unittest.TestCase):
    def test_a_script_leaves_the_environment_as_it_was(self):
        script = """
            . scripts/common.ps1
            try { Invoke-Isolated { $env:COMPOSE_FILE = 'outro'; $env:FINANCE_NEW = 'x'; $env:FINANCE_GONE = $null; throw 'falha' } } catch {}
            "$env:COMPOSE_FILE|$(Test-Path Env:FINANCE_NEW)|$env:FINANCE_GONE"
        """
        ran = subprocess.run(["pwsh", "-NoProfile", "-Command", script], cwd=ROOT, capture_output=True, text=True, check=True,
                             env={**os.environ, "COMPOSE_FILE": "meu", "FINANCE_GONE": "fica"})
        self.assertEqual("meu|False|fica", ran.stdout.strip())

    def test_every_script_isolates_what_it_changes_and_names_its_compose_file(self):
        for path in present(sorted((ROOT / "scripts").glob("*.ps1")), "script do PowerShell"):
            text = path.read_text(encoding="utf-8")
            # O common.ps1 só define as funções: quem as chama é que escolhe o ambiente.
            if path.name == "common.ps1":
                continue
            with self.subTest(script=path.name):
                before = text.split("Invoke-Isolated {")[0]
                self.assertNotRegex(before, r"\$env:\w+\s*(=|,)", "variável de ambiente fora do Invoke-Isolated")
                if re.search(r"docker compose|Start-Finance", text):
                    self.assertRegex(text, r"\$env:COMPOSE_FILE = \$(Local|Verify)Compose")


if __name__ == "__main__":
    unittest.main()
