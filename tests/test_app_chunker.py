import ast
import re
import unittest
from pathlib import Path


APP_PATH = Path(__file__).resolve().parents[1] / "app.py"
SOURCE = APP_PATH.read_text(encoding="utf-8")
TREE = ast.parse(SOURCE, filename=str(APP_PATH))
FUNCTION = next(
    node for node in TREE.body
    if isinstance(node, ast.FunctionDef) and node.name == "split_japanese_text"
)
NAMESPACE = {"re": re}
exec(compile(ast.Module(body=[FUNCTION], type_ignores=[]), str(APP_PATH), "exec"), NAMESPACE)
split_japanese_text = NAMESPACE["split_japanese_text"]


class JapaneseChunkingTests(unittest.TestCase):
    def test_short_text_is_returned_as_single_chunk(self):
        text = "こんにちは。今日はいい天気ですね。"
        self.assertEqual(split_japanese_text(text), [text])

    def test_long_text_is_split_without_losing_characters(self):
        text = ("これは音声生成の動作確認用の文章です。" * 12)
        chunks = split_japanese_text(text)
        self.assertGreater(len(chunks), 1)
        self.assertTrue(all(0 < len(chunk) <= 90 for chunk in chunks))
        self.assertEqual("".join(chunks), text)

    def test_whitespace_is_normalized(self):
        chunks = split_japanese_text("こんにちは。\n\n今日は晴れです。")
        self.assertEqual(chunks, ["こんにちは。 今日は晴れです。"])

    def test_empty_text_returns_no_chunks(self):
        self.assertEqual(split_japanese_text("   "), [])


if __name__ == "__main__":
    unittest.main()
