import sys
import tempfile
import unittest
from pathlib import Path

TOOLS_DIR = Path(__file__).resolve().parent
if str(TOOLS_DIR) not in sys.path:
    sys.path.insert(0, str(TOOLS_DIR))

import check_static_gates as csg  # noqa: E402


class StaticGatesTests(unittest.TestCase):
    def test_counts_blank_lines_toward_400_line_ceiling(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            kt_dir = root / "app" / "src" / "main" / "java" / "com" / "madhumangal"
            kt_dir.mkdir(parents=True)
            # 385 non-blank lines + 17 blank lines = 402 physical lines (the exact PowerShell 5.1 blind spot)
            lines = ["// line" for _ in range(385)] + ["" for _ in range(17)]
            (kt_dir / "OversizedWithBlanks.kt").write_text("\n".join(lines) + "\n", encoding="utf-8")

            failures = csg.run_static_gates(root)
            self.assertEqual(1, len(failures))
            self.assertIn("402 lines", failures[0])

    def test_400_lines_passes_and_401_fails(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            kt_dir = root / "app" / "src" / "main" / "java" / "com" / "madhumangal"
            kt_dir.mkdir(parents=True)
            target = kt_dir / "ExactLimit.kt"

            target.write_text("\n".join(["val x = 1"] * 400) + "\n", encoding="utf-8")
            self.assertEqual([], csg.run_static_gates(root))

            target.write_text("\n".join(["val x = 1"] * 401) + "\n", encoding="utf-8")
            failures = csg.run_static_gates(root)
            self.assertEqual(1, len(failures))
            self.assertIn("401 lines", failures[0])

    def test_detects_banned_patterns_in_appropriate_scopes(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            main_dir = root / "app" / "src" / "main" / "java"
            test_dir = root / "app" / "src" / "test" / "java"
            wake_dir = root / "plugins" / "voice-interrupter" / "src" / "main" / "kotlin"
            main_dir.mkdir(parents=True)
            test_dir.mkdir(parents=True)
            wake_dir.mkdir(parents=True)

            # runBlocking in src/test is allowed; in src/main is forbidden
            (test_dir / "OkTest.kt").write_text("fun t() = runBlocking {}\n", encoding="utf-8")
            self.assertEqual([], csg.run_static_gates(root))

            (main_dir / "Bad.kt").write_text(
                'fun b() = runBlocking { val u = "https://x?key=1"; val m = "gemini-1.5-flash" }\n',
                encoding="utf-8",
            )
            (wake_dir / "Wake.kt").write_text('const val W = "madhu"\n', encoding="utf-8")
            failures = csg.run_static_gates(root)
            self.assertTrue(any("[2/9]" in f for f in failures))
            self.assertTrue(any("[4/9]" in f for f in failures))
            self.assertTrue(any("[5/9]" in f for f in failures))
            self.assertTrue(any("[7/9]" in f for f in failures))

    def test_repository_passes_all_7_static_gates(self) -> None:
        repo_root = TOOLS_DIR.parent
        failures = csg.run_static_gates(repo_root)
        self.assertEqual([], failures, f"Repo static gate failures: {failures}")

    def test_voice_interaction_gate_detects_missing_recognition_service(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            xml_dir = root / "app" / "src" / "main" / "res" / "xml"
            xml_dir.mkdir(parents=True)
            (xml_dir / "voice_interaction_service.xml").write_text(
                '<voice-interaction-service xmlns:android="http://schemas.android.com/apk/res/android"\n'
                '    android:sessionService=".BadSessionService"\n'
                '    android:supportsAssist="false" />\n',
                encoding="utf-8",
            )
            (root / "app" / "src" / "main" / "AndroidManifest.xml").write_text(
                '<manifest xmlns:android="http://schemas.android.com/apk/res/android">\n'
                '    <application>\n'
                '        <service android:name=".assist.MadhumangalVoiceInteractionService" />\n'
                '    </application>\n'
                '</manifest>\n',
                encoding="utf-8",
            )
            failures = csg.run_static_gates(root)
            self.assertTrue(any("[10/10]" in f for f in failures))
            self.assertTrue(any("recognitionService" in f for f in failures))
            self.assertTrue(any("RecognitionService" in f for f in failures))

    def test_authorities_gate_detects_hardcoded_manifest_and_kotlin_authorities(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            manifest_dir = root / "app" / "src" / "main"
            kt_dir = manifest_dir / "java" / "com" / "madhumangal"
            kt_dir.mkdir(parents=True)
            (manifest_dir / "AndroidManifest.xml").write_text(
                '<manifest xmlns:android="http://schemas.android.com/apk/res/android">\n'
                '    <application>\n'
                '        <provider android:name="androidx.core.content.FileProvider"\n'
                '            android:authorities="com.madhumangal.fileprovider" />\n'
                '    </application>\n'
                '</manifest>\n',
                encoding="utf-8",
            )
            (kt_dir / "BadShare.kt").write_text(
                'val a = "com.madhumangal.fileprovider"\n'
                'val b = "io.github.fossrevive.madhumangal.fileprovider"\n',
                encoding="utf-8",
            )
            failures = csg.run_static_gates(root)
            gate11 = [f for f in failures if "[11/11]" in f]
            self.assertGreaterEqual(len(gate11), 3)

            (manifest_dir / "AndroidManifest.xml").write_text(
                '<manifest xmlns:android="http://schemas.android.com/apk/res/android">\n'
                '    <application>\n'
                '        <provider android:name="androidx.core.content.FileProvider"\n'
                '            android:authorities="${applicationId}.fileprovider" />\n'
                '    </application>\n'
                '</manifest>\n',
                encoding="utf-8",
            )
            (kt_dir / "BadShare.kt").write_text(
                'val a = "${BuildConfig.APPLICATION_ID}.fileprovider"\n',
                encoding="utf-8",
            )
            failures_clean = [f for f in csg.run_static_gates(root) if "[11/11]" in f]
            self.assertEqual([], failures_clean)

    def test_secret_leak_gate_detects_keystore_and_private_key(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            (root / "leak.jks").write_bytes(b"secret")
            (root / "notes.txt").write_text("-----" + "BEGIN " + "PRIVATE KEY-----\n", encoding="utf-8")
            failures = csg._check_secret_leak_gate(root)
            self.assertEqual(2, len(failures))
            self.assertTrue(all("[12/13]" in f for f in failures))


if __name__ == "__main__":
    unittest.main()
