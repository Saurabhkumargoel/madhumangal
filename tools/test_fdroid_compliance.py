import sys
import tempfile
import unittest
from pathlib import Path

TOOLS_DIR = Path(__file__).resolve().parent
if str(TOOLS_DIR) not in sys.path:
    sys.path.insert(0, str(TOOLS_DIR))

import check_fdroid_compliance as cfc  # noqa: E402


def _create_valid_repo(root: Path, version_code: str = "101") -> None:
    (root / "LICENSE").write_text("GNU AFFERO GENERAL PUBLIC LICENSE\nVersion 3, 19 November 2007\n", encoding="utf-8")
    (root / "COMMERCIAL_LICENSE.md").write_text(
        "# Dual Licensing\nOpen source under AGPL-3.0-or-later; commercial license available.\n",
        encoding="utf-8",
    )
    (root / "fdroid").mkdir(parents=True, exist_ok=True)
    (root / "fdroid" / "io.github.fossrevive.madhumangal.yml").write_text("License: AGPL-3.0-or-later\n", encoding="utf-8")
    (root / "version.properties").write_text(
        f"VERSION_CODE={version_code}\nVERSION_NAME=0.1.0-alpha.1\n",
        encoding="utf-8",
    )
    (root / "app").mkdir(parents=True, exist_ok=True)
    (root / "app" / "build.gradle.kts").write_text(
        "android {\n"
        "    defaultConfig {\n"
        "        versionCode = 101\n"
        "    }\n"
        "    dependenciesInfo {\n"
        "        includeInApk = false\n"
        "        includeInBundle = false\n"
        "    }\n"
        "}\n",
        encoding="utf-8",
    )
    (root / "gradle").mkdir(parents=True, exist_ok=True)
    (root / "gradle" / "libs.versions.toml").write_text(
        '[libraries]\njunit = { group = "junit", name = "junit", version = "4.13.2" }\n',
        encoding="utf-8",
    )
    en_us = root / "fastlane" / "metadata" / "android" / "en-US"
    (en_us / "changelogs").mkdir(parents=True, exist_ok=True)
    (en_us / "title.txt").write_text("Madhumangal\n", encoding="utf-8")
    (en_us / "short_description.txt").write_text(
        "Offline-first Hindi & English voice assistant with local STT and smart modes\n",
        encoding="utf-8",
    )
    (en_us / "full_description.txt").write_text("Privacy-first voice assistant.\n", encoding="utf-8")
    (en_us / "changelogs" / f"{version_code}.txt").write_text("Initial reproducible build.\n", encoding="utf-8")


class FdroidComplianceTests(unittest.TestCase):
    def test_valid_repo_passes(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            _create_valid_repo(root)
            self.assertEqual([], cfc.check_fdroid_compliance(root))

    def test_detects_proprietary_dependency(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            _create_valid_repo(root)
            (root / "gradle" / "libs.versions.toml").write_text(
                'gms = { group = "com.google.android.gms", name = "play-services-location", version = "21.0.0" }\n',
                encoding="utf-8",
            )
            failures = cfc.check_fdroid_compliance(root)
            self.assertTrue(any("com.google.android.gms" in f for f in failures))

    def test_detects_missing_include_in_apk_false(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            _create_valid_repo(root)
            (root / "app" / "build.gradle.kts").write_text(
                "android {\n    dependenciesInfo {\n        includeInBundle = false\n    }\n}\n",
                encoding="utf-8",
            )
            failures = cfc.check_fdroid_compliance(root)
            self.assertTrue(any("includeInApk = false" in f for f in failures))

    def test_rejects_short_description_over_80_chars(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            _create_valid_repo(root)
            short_path = root / "fastlane" / "metadata" / "android" / "en-US" / "short_description.txt"
            short_path.write_text("x" * 81 + "\n", encoding="utf-8")
            failures = cfc.check_fdroid_compliance(root)
            self.assertTrue(any("exceeds 80 chars" in f for f in failures))

    def test_rejects_changelog_over_500_chars(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            _create_valid_repo(root)
            changelog = root / "fastlane" / "metadata" / "android" / "en-US" / "changelogs" / "101.txt"
            changelog.write_text("x" * 501 + "\n", encoding="utf-8")
            failures = cfc.check_fdroid_compliance(root)
            self.assertTrue(any("exceeds 500 chars" in f for f in failures))

    def test_detects_missing_commercial_or_non_agpl_license(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            _create_valid_repo(root)
            (root / "LICENSE").write_text("Apache License 2.0\n", encoding="utf-8")
            (root / "COMMERCIAL_LICENSE.md").unlink()
            (root / "fdroid" / "io.github.fossrevive.madhumangal.yml").write_text("License: GPL-3.0-or-later\n", encoding="utf-8")
            failures = cfc.check_fdroid_compliance(root)
            self.assertTrue(any("AGPL" in f for f in failures))
            self.assertTrue(any("COMMERCIAL_LICENSE.md" in f for f in failures))
            self.assertTrue(any("io.github.fossrevive.madhumangal.yml" in f for f in failures))

    def test_repository_is_fdroid_compliant(self) -> None:
        repo_root = TOOLS_DIR.parent
        failures = cfc.check_fdroid_compliance(repo_root)
        self.assertEqual([], failures, f"Repo F-Droid compliance failures: {failures}")

    def test_dev_flavor_avoids_double_alpha_version_suffix(self) -> None:
        build_gradle = (TOOLS_DIR.parent / "app" / "build.gradle.kts").read_text(encoding="utf-8")
        self.assertIn('val hasAlpha = defaultVersionName.contains("-alpha")', build_gradle)
        self.assertIn('hasAlpha && betaStamp != null -> "-$betaStamp"', build_gradle)
        self.assertIn('hasAlpha -> "-dev"', build_gradle)
        self.assertNotIn('versionNameSuffix = if (betaStamp != null) "-alpha-$betaStamp" else "-alpha"', build_gradle)


if __name__ == "__main__":
    unittest.main()
