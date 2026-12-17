"""Que aviso reprova uma dependência Maven, sem consultar a rede."""
import tempfile
import unittest
from pathlib import Path
from unittest import mock

import advisories


def osv(levels, scores=None):
    """Um OSV de mentira: um aviso por pacote, com a severidade de [levels] ou só a nota de [scores]."""
    def fetch(url, body=None):
        name = url.rsplit("/", 1)[-1]
        if body:
            return {"results": [{"vulns": [{"id": query["package"]["name"]}]} for query in body["queries"]]}
        if "deps.dev" in url:
            return {"cvss3Score": (scores or {}).get(name)}
        return {"database_specific": {"severity": levels[name]}} if name in levels else {}
    return mock.patch("advisories.fetch", fetch)


class AdvisoriesTest(unittest.TestCase):
    def refused(self, levels, scores=None):
        with osv(levels, scores):
            return advisories.blocking(advisories.inspect([f"{name}:1.0" for name in sorted({*levels, *(scores or {})})]))

    def test_high_and_critical_fail_and_lower_levels_pass(self):
        self.assertEqual(self.refused({"g:high": "HIGH"}), ["g:high HIGH: g:high:1.0"])
        self.assertEqual(self.refused({"g:critical": "CRITICAL"}), ["g:critical CRITICAL: g:critical:1.0"])
        self.assertEqual(self.refused({"g:medium": "MEDIUM", "g:moderate": "MODERATE", "g:low": "LOW"}), [])

    def test_an_unknown_level_fails(self):
        self.assertEqual(self.refused({"g:new": "SEVERE"}), ["g:new SEVERE: g:new:1.0"])

    def test_without_a_level_the_score_decides(self):
        self.assertEqual(self.refused({}, {"g:high": 7.0, "g:medium": 6.9}), ["g:high HIGH: g:high:1.0"])
        for score in (None, 0):
            with self.subTest(score=score), self.assertRaisesRegex(SystemExit, "pendente"):
                self.refused({}, {"g:unrated": score})

    def test_an_incomplete_answer_fails(self):
        with mock.patch("advisories.fetch", lambda *_: {"results": []}), self.assertRaisesRegex(SystemExit, "incompleto"):
            advisories.inspect(["g:a:1.0"])
        page = {"results": [{"vulns": [{"id": "A"}], "next_page_token": "x"}]}
        with mock.patch("advisories.fetch", lambda *_: page), self.assertRaisesRegex(SystemExit, "cortou a lista de avisos de g:a:1.0"):
            advisories.inspect(["g:a:1.0"])

    def test_the_plugins_of_the_build_stay_out(self):
        with tempfile.TemporaryDirectory() as folder:
            locks = [Path(folder) / name / "gradle.lockfile" for name in ("app", "build-logic")]
            for lock in locks:
                lock.parent.mkdir()
                lock.write_text(f"# gerado\norg.example:{lock.parent.name}:1.0=runtimeClasspath\nempty=\n", encoding="utf-8")
            self.assertEqual(advisories.coordinates(locks), ["org.example:app:1.0"])


if __name__ == "__main__":
    unittest.main()
