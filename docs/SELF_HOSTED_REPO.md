# Self-Hosted F-Droid Repository (Neo Store, F-Droid & Obtainium)

Madhumangal ships an automated GitHub Pages F-Droid repository workflow (`.github/workflows/fdroid_repo.yml`).
Because you control the repo index and signing key, **Neo Store**, **F-Droid**, and **Obtainium** work cleanly regardless of your chosen root `LICENSE`.

## 1. One-Time Repo Keystore Setup (Permanent Fingerprint)
F-Droid clients pin a repository's SHA-256 signing certificate fingerprint on first add. Generate **one** dedicated repo-index keystore outside git and never rotate it:

```bash
keytool -genkeypair \
  -keystore fdroid-repo.keystore \
  -alias madhumangal-fdroid \
  -keyalg RSA -keysize 4096 -validity 10000 \
  -dname "CN=Madhumangal Repo, O=Madhumangal"
```

Extract the SHA-256 fingerprint to share with users:

```bash
keytool -list -v -keystore fdroid-repo.keystore -alias madhumangal-fdroid | grep -i SHA256
```

Encode the keystore to Base64 (single line) and add these **4 GitHub Repository Secrets** (`Settings -> Secrets and variables -> Actions`):

| Secret Name | Value |
|---|---|
| `FDROID_KEYSTORE_BASE64` | `base64 -w 0 fdroid-repo.keystore` |
| `FDROID_KEYSTORE_PASSWORD` | Keystore password |
| `FDROID_KEY_ALIAS` | `madhumangal-fdroid` |
| `FDROID_KEY_PASSWORD` | Key password |

> Until `FDROID_KEYSTORE_BASE64` is configured, `.github/workflows/fdroid_repo.yml` skips signing cleanly with a notice so releases never fail.

## 2. Enable GitHub Pages (`gh-pages` branch)
1. Trigger **Actions -> Self-Hosted F-Droid Repo -> Run workflow** once (after publishing a GitHub Release and setting the 4 secrets).
2. Open **Settings -> Pages** on GitHub.
3. Under **Build and deployment**, set **Source** to **Deploy from a branch**, select **`gh-pages`** and **`/ (root)`**, and click **Save**.
4. Your live repository URL is:
   `https://saurabhkumargoel.github.io/madhumangal/repo`

## 3. Add to Neo Store, F-Droid, or Obtainium

### Neo Store (Recommended)
1. Open **Neo Store -> Repositories -> `+` (Add Repository)**.
2. Enter URL: `https://saurabhkumargoel.github.io/madhumangal/repo`
3. Paste your SHA-256 fingerprint (without colons if prompted) and tap **Save & Sync**.

### F-Droid Client
1. Open **F-Droid -> Settings -> Repositories -> `+`**.
2. Paste `https://saurabhkumargoel.github.io/madhumangal/repo` and the SHA-256 fingerprint, then pull down to update indexes.

### Obtainium (Direct GitHub Releases Alternative)
1. Open **Obtainium -> Add App**.
2. Enter `https://github.com/Saurabhkumargoel/madhumangal`.
3. Filter APK regex (e.g. `core-arm64-v8a` or `full-arm64-v8a`) to track GitHub Releases directly with zero repo setup.
