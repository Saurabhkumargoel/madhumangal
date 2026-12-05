import hashlib
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

TOOLS_DIR = Path(__file__).resolve().parent
if str(TOOLS_DIR) not in sys.path:
    sys.path.insert(0, str(TOOLS_DIR))

import generate_release_notes as grn  # noqa: E402


class ReleaseNotesGeneratorTests(unittest.TestCase):
    def _create_fake_apks(self, apk_dir: Path) -> dict[str, bytes]:
        payloads = {
            "Madhumangal-v2.0.0-arm64-v8a.apk": b"arm64-binary-payload-" * 800,
            "Madhumangal-v2.0.0-armeabi-v7a.apk": b"armv7-binary-payload-" * 600,
            "Madhumangal-v2.0.0-x86_64.apk": b"x86_64-binary-payload-" * 900,
            "Madhumangal-v2.0.0-x86.apk": b"x86-32-binary-payload-" * 500,
            "Madhumangal-v2.0.0-universal.apk": b"universal-all-abis-payload-" * 1500,
        }
        for filename, data in payloads.items():
            (apk_dir / filename).write_bytes(data)
        return payloads

    def test_checksums_and_per_apk_sidecars(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            apk_dir = root / "dist"
            apk_dir.mkdir()
            payloads = self._create_fake_apks(apk_dir)

            out_notes = apk_dir / "RELEASE_NOTES.md"
            out_sums = apk_dir / "SHA256SUMS.txt"
            rc = grn.main([
                "--tag", "v2.0.0",
                "--apk-dir", str(apk_dir),
                "--out-notes", str(out_notes),
                "--out-checksums", str(out_sums),
                "--signed-mode", "release",
                "--repo-root", str(root),
            ])
            self.assertEqual(0, rc)
            self.assertTrue(out_sums.is_file())
            self.assertTrue(out_notes.is_file())

            sums_lines = out_sums.read_text(encoding="utf-8").strip().splitlines()
            self.assertEqual(5, len(sums_lines))

            for filename, data in payloads.items():
                expected_hash = hashlib.sha256(data).hexdigest()
                expected_line = f"{expected_hash}  {filename}"
                self.assertIn(expected_line, sums_lines)
                sidecar = apk_dir / f"{filename}.sha256"
                self.assertTrue(sidecar.is_file(), f"Missing sidecar for {filename}")
                self.assertEqual(expected_line + "\n", sidecar.read_text(encoding="utf-8"))

    def test_abi_table_and_x86_vs_x86_64_disambiguation(self) -> None:
        self.assertEqual("arm64-v8a", grn.detect_abi("app-arm64-v8a-release.apk"))
        self.assertEqual("armeabi-v7a", grn.detect_abi("app-armeabi-v7a-release.apk"))
        self.assertEqual("x86_64", grn.detect_abi("app-x86_64-release.apk"))
        self.assertEqual("x86", grn.detect_abi("app-x86-release.apk"))
        self.assertEqual("universal", grn.detect_abi("app-universal-release.apk"))

        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            apk_dir = root / "dist"
            apk_dir.mkdir()
            self._create_fake_apks(apk_dir)

            out_notes = apk_dir / "RELEASE_NOTES.md"
            out_sums = apk_dir / "SHA256SUMS.txt"
            grn.main([
                "--tag", "v2.0.0",
                "--apk-dir", str(apk_dir),
                "--out-notes", str(out_notes),
                "--out-checksums", str(out_sums),
                "--signed-mode", "debug",
                "--custom-notes", "Important hotfix notes here.",
                "--repo-root", str(root),
            ])
            notes = out_notes.read_text(encoding="utf-8")
            self.assertIn("## Which APK Should I Download?", notes)
            self.assertIn("Debug Keystore Fallback", notes)
            self.assertIn("Important hotfix notes here.", notes)
            for abi in ("`arm64-v8a`", "`armeabi-v7a`", "`x86_64`", "`x86`", "`universal`"):
                self.assertIn(abi, notes)
            self.assertIn("| `x86_64` | `Madhumangal-v2.0.0-x86_64.apk` |", notes)
            self.assertIn("| `x86` | `Madhumangal-v2.0.0-x86.apk` |", notes)
            self.assertIn("sha256sum -c SHA256SUMS.txt", notes)

    def test_extracts_release_notes_kt_highlights_and_git_changelog(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            repo = Path(tmp)
            subprocess.run(["git", "init"], cwd=repo, check=True, capture_output=True)
            subprocess.run(["git", "config", "user.email", "ci@example.com"], cwd=repo, check=True)
            subprocess.run(["git", "config", "user.name", "CI"], cwd=repo, check=True)

            (repo / "README.md").write_text("v1\n", encoding="utf-8")
            subprocess.run(["git", "add", "README.md"], cwd=repo, check=True)
            subprocess.run(["git", "commit", "-m", "chore: initial v1"], cwd=repo, check=True, capture_output=True)
            subprocess.run(["git", "tag", "v1.0.0"], cwd=repo, check=True)

            (repo / "README.md").write_text("v2\n", encoding="utf-8")
            subprocess.run(["git", "add", "README.md"], cwd=repo, check=True)
            subprocess.run(["git", "commit", "-m", "feat: add multi-abi splits"], cwd=repo, check=True, capture_output=True)

            kt_file = repo / "ReleaseNotes.kt"
            kt_file.write_text(
                '''
                object ReleaseNotesRegistry {
                    val releases = listOf(
                        ReleaseEntry(
                            versionCode = 200,
                            versionName = "2.0.0",
                            releaseDate = "December 5, 2026",
                            summary = "Multi-ABI release pipeline.",
                            highlights = listOf(
                                ReleaseHighlight("NEW", "Automated GitHub release workflow"),
                                ReleaseHighlight("FIX", "R8 keep rules for Vosk")
                            )
                        )
                    )
                }
                ''',
                encoding="utf-8",
            )

            apk_dir = repo / "dist"
            apk_dir.mkdir()
            self._create_fake_apks(apk_dir)

            out_notes = apk_dir / "RELEASE_NOTES.md"
            out_sums = apk_dir / "SHA256SUMS.txt"
            rc = grn.main([
                "--tag", "v2.0.0",
                "--apk-dir", str(apk_dir),
                "--out-notes", str(out_notes),
                "--out-checksums", str(out_sums),
                "--release-notes-kt", str(kt_file),
                "--repo-root", str(repo),
            ])
            self.assertEqual(0, rc)
            notes = out_notes.read_text(encoding="utf-8")
            self.assertIn("Multi-ABI release pipeline.", notes)
            self.assertIn("**[NEW]** Automated GitHub release workflow", notes)
            self.assertIn("**[FIX]** R8 keep rules for Vosk", notes)
            self.assertIn("Changes since `v1.0.0`:", notes)
            self.assertIn("feat: add multi-abi splits", notes)
            self.assertNotIn("chore: initial v1", notes)

    def test_empty_apk_dir_raises(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            empty_dir = Path(tmp) / "empty"
            empty_dir.mkdir()
            with self.assertRaises(FileNotFoundError):
                grn.scan_apks(empty_dir)

    def test_categorizes_core_and_full_apks_in_download_table(self) -> None:
        self.assertEqual("core", grn.detect_flavor("Madhumangal-v0.1.0-alpha.2-core-arm64-v8a.apk"))
        self.assertEqual("full", grn.detect_flavor("Madhumangal-v0.1.0-alpha.2-full-universal.apk"))
        self.assertEqual("standard", grn.detect_flavor("Madhumangal-v0.1.0-alpha.1-arm64-v8a.apk"))

        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            apk_dir = root / "dist"
            apk_dir.mkdir()
            payloads = {
                "Madhumangal-v0.1.0-alpha.2-core-arm64-v8a.apk": b"core-arm64-" * 400,
                "Madhumangal-v0.1.0-alpha.2-core-armeabi-v7a.apk": b"core-armv7-" * 350,
                "Madhumangal-v0.1.0-alpha.2-core-x86_64.apk": b"core-x86_64-" * 420,
                "Madhumangal-v0.1.0-alpha.2-core-x86.apk": b"core-x86-" * 300,
                "Madhumangal-v0.1.0-alpha.2-core-universal.apk": b"core-uni-" * 700,
                "Madhumangal-v0.1.0-alpha.2-full-arm64-v8a.apk": b"full-arm64-" * 900,
                "Madhumangal-v0.1.0-alpha.2-full-universal.apk": b"full-uni-" * 1200,
            }
            for filename, data in payloads.items():
                (apk_dir / filename).write_bytes(data)

            out_notes = apk_dir / "RELEASE_NOTES.md"
            out_sums = apk_dir / "SHA256SUMS.txt"
            rc = grn.main([
                "--tag", "v0.1.0-alpha.2",
                "--apk-dir", str(apk_dir),
                "--out-notes", str(out_notes),
                "--out-checksums", str(out_sums),
                "--signed-mode", "debug",
                "--repo-root", str(root),
            ])
            self.assertEqual(0, rc)
            notes = out_notes.read_text(encoding="utf-8")
            self.assertIn("**APKs:** `7`", notes)
            self.assertIn("### Core APKs (Lightweight — Recommended)", notes)
            self.assertIn("### Full Bundle APKs (All Plugins Pre-Enabled)", notes)
            self.assertIn("| `arm64-v8a` | `Madhumangal-v0.1.0-alpha.2-core-arm64-v8a.apk` |", notes)
            self.assertIn("| `universal` | `Madhumangal-v0.1.0-alpha.2-full-universal.apk` |", notes)
            core_idx = notes.index("### Core APKs")
            full_idx = notes.index("### Full Bundle APKs")
            self.assertLess(core_idx, full_idx)
            self.assertEqual(7, len(out_sums.read_text(encoding="utf-8").strip().splitlines()))


if __name__ == "__main__":
    unittest.main()
