import re
import tempfile
import unittest
import zipfile
from pathlib import Path

TOOLS_DIR = Path(__file__).resolve().parent
REPO_ROOT = TOOLS_DIR.parent

import sys

if str(TOOLS_DIR) not in sys.path:
    sys.path.insert(0, str(TOOLS_DIR))

import generate_release_notes as grn  # noqa: E402


class BetaSigningGatesTests(unittest.TestCase):
    def test_build_gradle_prevents_release_override_and_enforces_fail_fast(self) -> None:
        gradle_text = (REPO_ROOT / "app" / "build.gradle.kts").read_text(encoding="utf-8")

        # Must fail fast with GradleException when REQUIRE_BETA_SIGNING or BETA_KEYSTORE_PATH is invalid
        self.assertIn("import org.gradle.api.GradleException", gradle_text)
        self.assertIn("REQUIRE_BETA_SIGNING", gradle_text)
        self.assertIn("BETA_KEYSTORE_PATH", gradle_text)
        self.assertIn("throw GradleException(", gradle_text)
        self.assertIn("BETA_KEYSTORE_PASSWORD is blank", gradle_text)
        self.assertIn("BETA_KEY_ALIAS is blank", gradle_text)
        self.assertIn("BETA_KEY_PASSWORD is blank", gradle_text)

        # buildTypes.release must not unconditionally assign signingConfig when hasBetaSigning is true
        self.assertIn("if (hasReleaseSigning && !hasBetaSigning)", gradle_text)
        self.assertIn("else if (!hasBetaSigning)", gradle_text)

        # productFlavors.beta must still bind to beta signingConfig
        self.assertIn('create("beta")', gradle_text)
        self.assertIn('signingConfigs.getByName("beta")', gradle_text)

        # normal / F-Droid flavor rules remain intact
        self.assertIn('create("normal")', gradle_text)
        self.assertIn('buildConfigField("boolean", "IS_DEV_FLAVOR", "false")', gradle_text)
        self.assertIn('buildConfigField("String", "DISTRIBUTION_FLAVOR", "\\"normal\\"")', gradle_text)

    def test_beta_release_workflow_enforces_apksigner_gate_before_upload(self) -> None:
        wf_text = (REPO_ROOT / ".github" / "workflows" / "beta_release.yml").read_text(encoding="utf-8")

        # Fail fast if secrets missing; no debug fallback
        self.assertNotIn("using debug signing fallback", wf_text)
        self.assertIn("Debug signing fallback is forbidden for beta releases", wf_text)
        self.assertIn("REQUIRE_BETA_SIGNING=true", wf_text)
        self.assertIn("-PREQUIRE_BETA_SIGNING=true", wf_text)

        # keytool + apksigner gate before release notes and upload
        self.assertIn("-storepass:env BETA_KEYSTORE_PASSWORD", wf_text)
        self.assertIn('"$APKSIGNER" verify --verbose --print-certs', wf_text)
        self.assertIn("Android Debug", wf_text)
        self.assertIn("--cert-sha256-prefix", wf_text)

        gate_idx = wf_text.index("Verify beta APK signatures with apksigner")
        notes_idx = wf_text.index("Generate SHA-256 checksums and Beta release notes")
        upload_idx = wf_text.index("Publish GitHub Beta Pre-Release")
        self.assertLess(gate_idx, notes_idx)
        self.assertLess(notes_idx, upload_idx)

    def test_resign_workflow_is_dispatch_only_and_ordered_safely(self) -> None:
        wf_text = (REPO_ROOT / ".github" / "workflows" / "resign_beta_releases.yml").read_text(encoding="utf-8")

        # Trigger ONLY on workflow_dispatch
        self.assertIn("workflow_dispatch:", wf_text)
        self.assertNotIn("\n  push:", wf_text)
        self.assertNotIn("\n  pull_request:", wf_text)
        self.assertNotIn("\n  schedule:", wf_text)
        self.assertIn("contents: write", wf_text)
        self.assertIn("dry_run:", wf_text)
        self.assertIn('default: "all"', wf_text)

        # Passwords via env, never raw CLI flags
        self.assertIn("-storepass:env BETA_KEYSTORE_PASSWORD", wf_text)
        self.assertIn('--ks-pass "env:BETA_KEYSTORE_PASSWORD"', wf_text)
        self.assertIn('--key-pass "env:BETA_KEY_PASSWORD"', wf_text)

        # zipalign before apksigner sign, and verify before upload
        strip_idx = wf_text.index("sig_pattern = re.compile(")
        zipalign_idx = wf_text.index('"$ZIPALIGN" -f -p 4')
        sign_idx = wf_text.index('"$APKSIGNER" sign')
        verify_idx = wf_text.index('"$APKSIGNER" verify --verbose --print-certs "$SIGNED_APK"')
        upload_idx = wf_text.index("gh release upload")

        self.assertLess(strip_idx, zipalign_idx)
        self.assertLess(zipalign_idx, sign_idx)
        self.assertLess(sign_idx, verify_idx)
        self.assertLess(verify_idx, upload_idx)

        # Must support skipping already-valid APKs and recomputing SHA256SUMS.txt
        self.assertIn("Skipping $APK (already signed with persistent beta cert)", wf_text)
        self.assertIn("sha256sum *.apk > SHA256SUMS.txt", wf_text)
        self.assertIn("--clobber", wf_text)

    def test_workflows_resolve_key_password_and_clean_base64(self) -> None:
        for wf_name in ("beta_release.yml", "resign_beta_releases.yml"):
            wf_text = (REPO_ROOT / ".github" / "workflows" / wf_name).read_text(encoding="utf-8")
            self.assertIn("tr -d '[:space:]' | base64 --decode", wf_text, wf_name)
            self.assertIn("keytool -importkeystore", wf_text, wf_name)
            self.assertIn("-srckeypass:env BETA_KEY_PASSWORD", wf_text, wf_name)
            self.assertIn("-srckeypass:env BETA_KEYSTORE_PASSWORD", wf_text, wf_name)
            self.assertIn("BETA_KEY_PASSWORD=$RESOLVED_KEY_PASSWORD", wf_text, wf_name)
            self.assertIn("Failed to unlock beta signing key", wf_text, wf_name)

        resign_text = (REPO_ROOT / ".github" / "workflows" / "resign_beta_releases.yml").read_text(encoding="utf-8")
        self.assertIn("retrying with BETA_KEYSTORE_PASSWORD", resign_text)
        self.assertIn('--key-pass "env:BETA_KEYSTORE_PASSWORD"', resign_text)

    def test_meta_inf_strip_regex_preserves_non_signature_entries(self) -> None:
        sig_pattern = re.compile(r"^META-INF/(?:MANIFEST\.MF|[^/]+\.(?:SF|RSA|DSA|EC))$", re.IGNORECASE)
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            src_apk = root / "in.apk"
            dst_apk = root / "out.apk"
            entries = {
                "classes.dex": b"dex",
                "META-INF/MANIFEST.MF": b"manifest",
                "META-INF/CERT.SF": b"sf",
                "META-INF/CERT.RSA": b"rsa",
                "META-INF/KEY.DSA": b"dsa",
                "META-INF/ECKEY.EC": b"ec",
                "META-INF/services/com.example.Plugin": b"svc",
                "META-INF/androidx.core_core.version": b"1.12.0",
                "META-INF/app_release.kotlin_module": b"kmod",
            }
            with zipfile.ZipFile(src_apk, "w") as zin:
                for name, data in entries.items():
                    zin.writestr(name, data)

            with zipfile.ZipFile(src_apk, "r") as zin, zipfile.ZipFile(dst_apk, "w") as zout:
                for info in zin.infolist():
                    if sig_pattern.match(info.filename):
                        continue
                    zout.writestr(info, zin.read(info.filename))

            with zipfile.ZipFile(dst_apk, "r") as zchk:
                names = set(zchk.namelist())

        self.assertEqual(
            {
                "classes.dex",
                "META-INF/services/com.example.Plugin",
                "META-INF/androidx.core_core.version",
                "META-INF/app_release.kotlin_module",
            },
            names,
        )

    def test_release_notes_includes_cert_sha256_prefix_when_provided(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            apk_dir = root / "dist"
            apk_dir.mkdir()
            (apk_dir / "Madhumangal-Beta-0.2.0-beta.1-arm64-v8a.apk").write_bytes(b"apk-data")
            out_notes = apk_dir / "RELEASE_NOTES.md"
            out_sums = apk_dir / "SHA256SUMS.txt"

            rc = grn.main([
                "--tag", "v0.2.0-beta.1",
                "--apk-dir", str(apk_dir),
                "--out-notes", str(out_notes),
                "--out-checksums", str(out_sums),
                "--signed-mode", "release",
                "--channel", "beta",
                "--cert-sha256-prefix", "0123456789abcdef",
                "--repo-root", str(root),
            ])
            self.assertEqual(0, rc)
            notes = out_notes.read_text(encoding="utf-8")
            self.assertIn("**Cert SHA-256:** `0123456789abcdef`", notes)


if __name__ == "__main__":
    unittest.main()
