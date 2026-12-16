"""O que os workflows, o proxy e os scripts do PowerShell não podem perder sem que ninguém note."""
import os
import re
import subprocess
import unittest

import coverage
from modules import ROOT, modules, present

WORKFLOWS = present(sorted((ROOT / ".github/workflows").glob("*.y*ml")), "workflow")
PINNED = re.compile(r"@[0-9a-f]{40}( |$)")
PULL_REQUEST = re.compile(r"\$\{\{[^}]*\bgithub\.(event|head_ref)\b")


def lines(pattern):
    """As linhas dos workflows que têm [pattern], como `arquivo: linha`."""
    return [f"{path.name}: {line.strip()}" for path in WORKFLOWS
            for line in path.read_text(encoding="utf-8").splitlines() if re.search(pattern, line)]


def outside_data(workflow):
    """As linhas do [workflow] com dado do PR fora de onde ele é só dado: uma variável de `env:` e o grupo de `concurrency:`. Nas
    outras ele vira código: num `run:`, mas também no `script:` ou em outra entrada de uma action."""
    found, parents = [], []
    for line in workflow.splitlines():
        content = line.lstrip("- ")
        depth = len(line) - len(content)
        above = [(indent, key) for indent, key in parents if indent < depth]
        if PULL_REQUEST.search(line) and not (above and above[-1][1] in ("env:", "concurrency:")):
            found.append(line.strip())
        if content and not content.startswith("#"):
            parents = [*above, (depth, content)]
    return found


class WorkflowTest(unittest.TestCase):
    def test_every_action_is_pinned_by_its_commit(self):
        used = present(lines(r"^\s*(- )?uses:"), "uses: nos workflows")
        self.assertEqual([], [line for line in used if not PINNED.search(line)])

    def test_only_the_scripts_of_the_package_run(self):
        # O npx baixa e executa um pacote fora do package-lock.json.
        self.assertEqual([], lines(r"\bnpx\b"))

    def test_the_text_of_a_pull_request_never_becomes_a_command(self):
        # O repositório é público: a branch, o título e o corpo de um PR são texto de qualquer pessoa, e o `${{ }}` num comando o executa.
        self.assertEqual([], lines(r"\bpull_request_target\b"))
        self.assertEqual([], [line for path in WORKFLOWS for line in outside_data(path.read_text(encoding="utf-8"))])
        for code in ("- run: echo ${{ github.head_ref }}", "- run: |\n    echo ${{ github.event.pull_request.title }}",
                     "- uses: a/script\n  with:\n    script: ${{ github.event.pull_request.body }}",
                     "- with: {script: '${{ toJSON(github.event) }}'}", "- env:\n    A: b\n  run: echo ${{ github.head_ref }}",
                     "- run: |\n    # ${{ github.event.pull_request.body }}"):
            self.assertEqual([code.splitlines()[-1].strip()], outside_data(code))
        for data in ("- env:\n    # Comentário\n    TITLE: ${{ github.event.pull_request.title }}", "concurrency:\n  group: ${{ github.head_ref }}",
                     "cancel-in-progress: ${{ github.event_name == 'push' }}"):
            self.assertEqual([], outside_data(data))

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


class SonarTest(unittest.TestCase):
    def test_sonar_sees_every_module_and_the_reports_the_build_writes(self):
        # A pasta fora das fontes e o relatório fora do lugar não quebram a análise: só a deixam cega.
        text = (ROOT / "sonar-project.properties").read_text(encoding="utf-8")
        sonar = {key: value for key, _, value in (line.partition("=") for line in text.splitlines() if line.startswith("sonar."))}
        sources = sonar["sonar.sources"].split(",")
        folders = [module.relative_to(ROOT).parts[0] for module in modules()]
        self.assertEqual([], [folder for folder in folders if folder not in sources])
        self.assertEqual([], [folder for folder in sources + sonar["sonar.tests"].split(",") if not (ROOT / folder).is_dir()])
        self.assertEqual(coverage.JACOCO, sonar["sonar.coverage.jacoco.xmlReportPaths"])
        self.assertEqual(coverage.LCOV, sonar["sonar.javascript.lcov.reportPaths"])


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
