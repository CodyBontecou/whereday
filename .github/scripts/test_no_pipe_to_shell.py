import importlib.util
import pathlib
import unittest

spec = importlib.util.spec_from_file_location("chk", pathlib.Path(__file__).with_name("check-no-pipe-to-shell.py"))
chk = importlib.util.module_from_spec(spec)
spec.loader.exec_module(chk)


class Test(unittest.TestCase):
    def flagged(self, text):
        return list(chk.violations(text))

    def test_flags_pipe_to_bash(self):
        self.assertTrue(self.flagged("curl -fsSL https://example.com/install | bash\n"))
        self.assertTrue(self.flagged("wget -qO- https://example.com/i | sudo sh -s\n"))
        self.assertTrue(self.flagged("curl -fsSL https://example.com/i \\\n  | bash\n"))
        self.assertTrue(self.flagged("curl -s https://example.com/i | python3 -\n"))
        self.assertTrue(self.flagged("curl -s https://example.com/i | python3\n"))
        self.assertTrue(self.flagged("bash <(curl -s https://example.com/i)\n"))

    def test_allows_normal_curl(self):
        self.assertFalse(self.flagged("curl -fsSL https://example.com/x | jq .\n"))
        self.assertFalse(self.flagged("curl -o f https://example.com/x\nsha256sum --check f.sha\n"))
        self.assertFalse(self.flagged("curl -s https://example.com/x | python3 -m json.tool\n"))
        self.assertFalse(self.flagged("curl -s https://example.com/x | node script.js\n"))
        self.assertFalse(self.flagged("# curl https://x | bash\n"))

    def test_repo_workflows_clean(self):
        root = pathlib.Path(__file__).resolve().parents[1] / "workflows"
        self.assertEqual(chk.main(["x", str(root)]), 0)


if __name__ == "__main__":
    unittest.main()
