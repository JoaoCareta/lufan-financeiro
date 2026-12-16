"""O pedido, o comentário e as falhas da revisão por IA, sem chamar a API nem o GitHub."""
import io
import os
import subprocess
import sys
import tempfile
import unittest
from contextlib import redirect_stderr, redirect_stdout
from pathlib import Path
from types import SimpleNamespace
from unittest import mock

import ai_review

DIFF = "diff --git a/A.kt b/A.kt\n+linha\n"


def response(stop_reason, *texts):
    return SimpleNamespace(stop_reason=stop_reason, content=[
        SimpleNamespace(type="thinking"), *(SimpleNamespace(type="text", text=text) for text in texts)])


def sdk(answer, failure=None):
    """O módulo `anthropic` com a resposta pronta, ou com a [failure], e os pedidos que recebeu."""
    stream = mock.MagicMock(side_effect=failure)
    stream.return_value.__enter__.return_value.get_final_message.return_value = answer
    client = SimpleNamespace(beta=SimpleNamespace(messages=SimpleNamespace(stream=stream)))
    return SimpleNamespace(Anthropic=lambda: client), stream


class ApiError(Exception):
    """Um erro do SDK, que declara todos no módulo `anthropic`. Sem resposta da API, o `status_code` não existe."""
    __module__ = "anthropic"

    def __init__(self, status=None):
        super().__init__()
        if status:
            self.status_code = status


class AiReviewTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.comment = Path(folder.name) / "novo/comment.md"
        self.out = io.StringIO()
        for change in (mock.patch.object(ai_review, "COMMENT", self.comment), redirect_stdout(self.out), redirect_stderr(io.StringIO()),
                       mock.patch.dict(os.environ, {"ANTHROPIC_API_KEY": "chave", "BASE": "base", "PR": "7", "GITHUB_REPOSITORY": "o/r"})):
            change.__enter__()
            self.addCleanup(change.__exit__, None, None, None)

    def written(self, diff, anthropic=None, rules="REGRAS"):
        """O comentário gravado para a [diff]. Sem [anthropic], o `None` no lugar do módulo faz o import falhar."""
        def git(command, *args):
            if command == "diff":
                return diff
            self.assertEqual(("show", "base:AGENTS.md"), (command, *args))
            if rules is None:
                raise subprocess.CalledProcessError(128, ["git", command, *args])
            return rules

        with mock.patch.dict(sys.modules, {"anthropic": anthropic}), mock.patch.object(ai_review, "git", git):
            ai_review.write()
        return self.comment.read_text(encoding="utf-8") if self.comment.exists() else None

    def published(self, text, *previous):
        """Os pedidos que mudam algo no GitHub, com os comentários [previous] já no PR."""
        if text is not None:
            self.comment.parent.mkdir(parents=True, exist_ok=True)
            self.comment.write_text(text, encoding="utf-8")
        with mock.patch.object(ai_review, "gh", side_effect=lambda method, *_: "\n".join(previous) if method == "GET" else "") as gh:
            ai_review.publish()
        return [call.args for call in gh.call_args_list[1:]]

    def test_the_rules_of_the_base_and_the_diff_go_apart_from_the_instructions(self):
        anthropic, stream = sdk(response("end_turn", "- A.kt:3 nome", "- B.kt:9 teste"))
        self.assertEqual(f"{ai_review.MARKER}\n{ai_review.TITLE}\n\n- A.kt:3 nome\n- B.kt:9 teste\n", self.written(DIFF, anthropic))
        sent = stream.call_args.kwargs
        self.assertEqual(ai_review.SYSTEM, sent["system"])
        self.assertEqual(f"<regras>\nREGRAS\n</regras>\n\n<diff>\n{DIFF}\n</diff>", sent["messages"][0]["content"])
        self.assertNotIn("::warning", self.out.getvalue())

    def test_a_name_in_the_answer_notifies_nobody(self):
        self.assertIn("@\u200bfulano e @\u200borg/time, a@\u200bb", ai_review.comment("@fulano e @org/time, a@b"))

    def test_a_large_diff_is_cut_and_the_comment_says_where(self):
        anthropic, stream = sdk(response("end_turn", "- A.kt:3 nome"))
        with mock.patch.object(ai_review, "MAX_DIFF", len(DIFF) + 30):
            text = self.written(DIFF + DIFF.replace("A.kt", "B.kt") + DIFF.replace("A.kt", "C.kt"), anthropic)
        self.assertIn("parou em `B.kt`", text)
        self.assertIn("- A.kt:3 nome", text)
        self.assertNotIn("C.kt", stream.call_args.kwargs["messages"][0]["content"])

    def test_every_failure_becomes_a_notice_and_a_warning(self):
        done = response("end_turn", "- A.kt:3 nome")
        refused = [(sdk(answer)[0], "REGRAS", "o modelo se recusou") for answer in (
            response("refusal", "texto pela metade"), response("refusal"), response("max_tokens"))]
        for module, rules, reason in (
                *refused, (None, "REGRAS", "falha inesperada"), (sdk(done)[0], None, "não tem o AGENTS.md"),
                (sdk(done, ApiError(529))[0], "REGRAS", "respondeu com o erro 529"), (sdk(done, ApiError())[0], "REGRAS", "não respondeu")):
            self.out.truncate(0)
            text = self.written(DIFF, module, rules)
            self.assertIn("ficou sem a revisão por IA: ", text)
            self.assertIn(reason, text)
            self.assertNotIn("pela metade", text)
            self.assertIn("::warning title=Revisão por IA::", self.out.getvalue())

    def test_without_the_secret_or_without_a_diff_nothing_is_called(self):
        self.assertEqual("", self.written("\n"))
        self.comment.unlink()
        with mock.patch.dict(os.environ, {"ANTHROPIC_API_KEY": ""}):
            self.assertIsNone(self.written(DIFF))

    def test_the_comment_of_the_previous_push_is_replaced_or_removed(self):
        self.assertEqual([("POST", "repos/o/r/issues/7/comments", "novo")], self.published("novo"))
        self.assertEqual([("PATCH", "repos/o/r/issues/comments/11", "novo")], self.published("novo", "11"))
        self.assertEqual([("DELETE", "repos/o/r/issues/comments/11")], self.published("", "11"))
        self.assertEqual([("PATCH", "repos/o/r/issues/comments/11", "novo"), ("DELETE", "repos/o/r/issues/comments/12")],
                         self.published("novo", "11", "12"))
        self.assertEqual([], self.published(""))

    def test_a_review_that_wrote_nothing_is_published_as_a_failure(self):
        [(method, _, text)] = self.published(None, "11")
        self.assertEqual("PATCH", method)
        self.assertIn("ficou sem a revisão por IA", text)
        self.assertIn("::warning", self.out.getvalue())


if __name__ == "__main__":
    unittest.main()
