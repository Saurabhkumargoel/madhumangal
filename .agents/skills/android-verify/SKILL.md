---
name: android-verify
description: Runs unit tests, debug APK build, cross-platform disk verification of .shared/Madhumangal_v*.apk, and static quality gates across all Kotlin and build files.
---
# Android Build, Artifact & Static Gate Verification (`android-verify`)

Execute this verification suite before any branch commit or push.

## 1. Gradle Unit Tests & Debug APK Build
```bash
./gradlew testDebugUnitTest && ./gradlew assembleDebug
```

## 2. Cross-Platform APK Verification
### Bash / WSL / Linux / macOS
```bash
LATEST_APK="$(ls -1t .shared/Madhumangal_v*.apk 2>/dev/null | head -n 1)"
test -n "$LATEST_APK" && test -s "$LATEST_APK" && ls -lh "$LATEST_APK"
```

### Windows PowerShell
```powershell
$apk = Get-Item .shared\Madhumangal_v*.apk | Sort-Object LastWriteTime -Descending | Select-Object -First 1
if (-not $apk -or $apk.Length -le 0) { throw "Missing or empty APK in .shared/" }
$apk | Format-Table Name, Length, LastWriteTime -AutoSize
```

## 3. Exact Static Gate Verification Script (Bash)
```bash
#!/usr/bin/env bash
set -euo pipefail

FAIL=0
MAIN_KT=$(find . -path "*/src/main/*" -name "*.kt" 2>/dev/null || true)
ALL_KT=$(find . -path "*/src/*" -name "*.kt" 2>/dev/null || true)

echo "[1/6] Checking Kotlin files <= 400 lines..."
while IFS= read -r file; do
  [ -z "$file" ] && continue
  lines=$(wc -l < "$file")
  if [ "$lines" -gt 400 ]; then
    echo "FAIL (>400 lines): $file ($lines lines)"
    FAIL=1
  fi
done <<< "$ALL_KT"

echo "[2/6] Checking zero runBlocking in src/main..."
if [ -n "$MAIN_KT" ] && echo "$MAIN_KT" | xargs grep -Hn "runBlocking" 2>/dev/null; then
  echo "FAIL: runBlocking found in src/main"
  FAIL=1
fi

echo "[3/6] Checking zero fallbackToDestructiveMigration..."
if [ -n "$ALL_KT" ] && echo "$ALL_KT" | xargs grep -Hn "fallbackToDestructiveMigration" 2>/dev/null; then
  echo "FAIL: fallbackToDestructiveMigration found"
  FAIL=1
fi

echo "[4/6] Checking zero retired gemini-1.5-flash..."
if [ -n "$ALL_KT" ] && echo "$ALL_KT" | xargs grep -Hn "gemini-1\.5-flash" 2>/dev/null; then
  echo "FAIL: gemini-1.5-flash found"
  FAIL=1
fi

echo "[5/6] Checking zero '?key=' API key query params..."
if [ -n "$ALL_KT" ] && echo "$ALL_KT" | xargs grep -Hn "?key=" 2>/dev/null; then
  echo "FAIL: '?key=' query parameter found"
  FAIL=1
fi

echo "[6/6] Checking zero legacy GoodEcho / com.echo identifiers..."
BUILD_AND_MANIFEST=$(find . \( -path "*/src/*" -o -name "*.gradle.kts" \) -not -path "*/build/*" 2>/dev/null || true)
if [ -n "$BUILD_AND_MANIFEST" ] && echo "$BUILD_AND_MANIFEST" | xargs grep -HnE "GoodEcho|com\.echo" 2>/dev/null; then
  echo "FAIL: Legacy GoodEcho or com.echo reference found"
  FAIL=1
fi

if [ "$FAIL" -ne 0 ]; then
  echo "STATIC GATES FAILED"
  exit 1
fi
echo "ALL STATIC GATES PASSED"
```
