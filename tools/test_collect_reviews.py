import json
import sys
import tempfile
import unittest
from pathlib import Path

TOOLS_DIR = Path(__file__).resolve().parent
if str(TOOLS_DIR) not in sys.path:
    sys.path.insert(0, str(TOOLS_DIR))

import collect_reviews as cr  # noqa: E402


class CollectReviewsTests(unittest.TestCase):
    def test_deduplication_grouping_and_reaction_ranking(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            issues_json = root / "issues.json"
            issues_json.write_text(
                json.dumps([
                    {
                        "number": 10,
                        "title": "[Bug]: Crash when stopping recording",
                        "body": "App crashes with exception on stop.",
                        "html_url": "https://github.com/org/repo/issues/10",
                        "labels": [{"name": "bug"}],
                        "reactions": {"+1": 5},
                        "comments": 2,
                    },
                    {
                        "number": 14,
                        "title": "Crash when stopping recording!",
                        "body": "Same crash when stopping recording in Reply mode.",
                        "html_url": "https://github.com/org/repo/issues/14",
                        "labels": [{"name": "crash"}],
                        "reactions": {"+1": 4},
                        "comments": 1,
                    },
                    {
                        "number": 11,
                        "title": "[Bug]: Audio buffer glitch on low battery",
                        "body": "Minor audio glitch.",
                        "html_url": "https://github.com/org/repo/issues/11",
                        "labels": [{"name": "bug"}],
                        "reactions": {"+1": 2},
                        "comments": 0,
                    },
                    {
                        "number": 12,
                        "title": "[UX]: Settings tabs are hard to find",
                        "body": "Too many nested rows.",
                        "html_url": "https://github.com/org/repo/issues/12",
                        "labels": [{"name": "ux"}],
                        "reactions": {"+1": 7},
                        "comments": 3,
                    },
                    {
                        "number": 13,
                        "title": "[Feature]: Add quick tile toggle",
                        "body": "Quick Settings tile for Reply mode.",
                        "html_url": "https://github.com/org/repo/issues/13",
                        "labels": [{"name": "enhancement"}],
                        "reactions": {"+1": 12},
                        "comments": 4,
                    },
                    {
                        "number": 15,
                        "title": "Pull request should be ignored",
                        "pull_request": {"url": "https://api.github.com/repos/org/repo/pulls/15"},
                        "labels": [{"name": "bug"}],
                        "reactions": {"+1": 99},
                    },
                    {
                        "number": 16,
                        "title": "General question about model size",
                        "body": "How big is the Hindi small pack?",
                        "html_url": "https://github.com/org/repo/issues/16",
                        "labels": [],
                        "reactions": {"+1": 1},
                    },
                ]),
                encoding="utf-8",
            )

            drops_dir = root / "drops"
            drops_dir.mkdir()
            (drops_dir / "reddit.md").write_text(
                "# Add quick tile toggle\n"
                "Source: Reddit r/fossdroid\n"
                "Reactions: 3\n\n"
                "Would love a quick tile.\n"
                "---\n"
                "# Theme contrast looks washed out on OLED\n"
                "Source: Telegram\n"
                "+1: 9\n\n"
                "The dark theme button contrast is confusing.\n",
                encoding="utf-8",
            )

            out_dir = root / "out"
            rc = cr.main([
                "--offline-input", str(issues_json),
                "--manual-drop-dir", str(drops_dir),
                "--out-dir", str(out_dir),
                "--date", "20261205",
            ])
            self.assertEqual(0, rc)

            digest_path = out_dir / "review_digest_20261205.md"
            self.assertTrue(digest_path.is_file())
            text = digest_path.read_text(encoding="utf-8")

            self.assertIn("**Unique Items:** `6` | **Duplicates Merged:** `2`", text)
            self.assertIn("| Crashes & Data Bugs | 2 |", text)
            self.assertIn("| UX Friction | 2 |", text)
            self.assertIn("| Feature Asks | 1 |", text)
            self.assertIn("| Other | 1 |", text)

            # Deduplicated crash item ranks (+9) above (+2)
            idx_crash_top = text.index("(+9)** [Bug]: Crash when stopping recording")
            idx_crash_low = text.index("(+2)** [Bug]: Audio buffer glitch on low battery")
            self.assertLess(idx_crash_top, idx_crash_low)
            self.assertIn("`2x merged`", text)

            # Deduplicated feature item combines GitHub (+12) + Reddit (+3) = (+15)
            self.assertIn("(+15)** [Feature]: Add quick tile toggle", text)

            # UX Friction ranks Telegram (+9) above GitHub (+7)
            idx_ux_top = text.index("(+9)** Theme contrast looks washed out on OLED")
            idx_ux_low = text.index("(+7)** [UX]: Settings tabs are hard to find")
            self.assertLess(idx_ux_top, idx_ux_low)

            # Pull requests must be filtered out
            self.assertNotIn("Pull request should be ignored", text)


if __name__ == "__main__":
    unittest.main()
