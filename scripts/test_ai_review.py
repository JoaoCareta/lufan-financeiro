"""O pedido e o comentário da revisão por IA, sem chamar a API."""
import io
import os
import sys
import tempfile
import unittest
from contextlib import redirect_stdout
from pathlib import Path
from types import SimpleNamespace
from unittest import mock

import ai_review


def response(stop_reason, *texts):
    return SimpleNamespace(stop_reason=stop_reason, content=[
        SimpleNamespace(type="thinking"), *(SimpleNamespace(type="text", text=text) for text in texts)])


class AiReviewTest(unittest.TestCase):
    def test_the_request_keeps_rules_and_diff_apart_from_the_instructions(self):
        body = ai_review.request("REGRAS", "+linha")
        self.assertEqual(ai_review.SYSTEM, body["system"])
        self.assertEqual("<regras>\nREGRAS\n</regras>\n\n<diff>\n+linha\n</diff>", body["messages"][0]["content"])

    def test_the_comment_joins_the_text(self):
        self.assertEqual(f"{ai_review.TITLE}\n\n- A.kt:3 nome\n- B.kt:9 teste\n",
                         ai_review.comment(response("end_turn", "- A.kt:3 nome", "- B.kt:9 teste")))

    def test_a_refusal_or_an_empty_answer_becomes_a_notice(self):
        for answer in (response("refusal", "texto pela metade"), response("refusal"), response("max_tokens")):
            self.assertIn("não respondeu", ai_review.comment(answer))
            self.assertNotIn("pela metade", ai_review.comment(answer))

    def test_without_the_secret_or_without_a_diff_nothing_is_called(self):
        # O `None` no lugar do módulo faz o `import anthropic` falhar: chegar a ele reprova.
        with tempfile.TemporaryDirectory() as folder, mock.patch.dict(sys.modules, {"anthropic": None}):
            empty = Path(folder) / "pr.diff"
            empty.write_text("\n", encoding="utf-8")
            for key, said in (("", "pulada"), ("chave", "nada a revisar")):
                with mock.patch.dict(os.environ, {"ANTHROPIC_API_KEY": key}), mock.patch.object(ai_review, "DIFF", empty), \
                        redirect_stdout(io.StringIO()) as out:
                    ai_review.main()
                self.assertIn(said, out.getvalue())


if __name__ == "__main__":
    unittest.main()
