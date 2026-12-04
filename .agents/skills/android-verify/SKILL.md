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

## 3. Static Gate Ratchet Script (Git Bash / WSL / Linux / macOS)
Enforces `<= 400 lines` strictly on ALL new and modified `.kt` files plus all `:core:*` and `:plugins:*` modules immediately. Only untouched legacy `:app` UI monoliths in `LEGACY_UI_ALLOWLIST` (`SettingsTab.kt`, `DashboardTab.kt`, `MainViewModel.kt`, `AudioPlayerCard.kt`, `DumbHomeTab.kt`, `MainScreen.kt`) are temporarily grandfathered until Phase 5 removes the allowlist.

```bash
#!/usr/bin/env bash
set -euo pipefail

FAIL=0
BASE_REF="v2/autopilot"
git rev-parse --verify "$BASE_REF" >/dev/null 2>&1 || BASE_REF="HEAD~1"

LEGACY_UI_ALLOWLIST="SettingsTab.kt DashboardTab.kt MainViewModel.kt AudioPlayerCard.kt DumbHomeTab.kt MainScreen.kt"

echo "[1/7] Checking Kotlin file size ratchet (<= 400 lines on all new/modified & core/plugin files)..."
CHANGED_KT=$( { git diff --name-only "$BASE_REF" -- '*.kt' 2>/dev/null || true; git ls-files --others --exclude-standard -- '*.kt' 2>/dev/null || true; } | sort -u )
while IFS= read -r file; do
  [ -z "$file" ] || [ ! -f "$file" ] && continue
  lines=$(wc -l < "$file")
  if [ "$lines" -gt 400 ]; then
    echo "FAIL (new/modified >400 lines): $file ($lines lines)"
    FAIL=1
  fi
done <<< "$CHANGED_KT"

ALL_KT=$(find . -path "*/src/*" -name "*.kt" -not -path "*/build/*" 2>/dev/null || true)
while IFS= read -r file; do
  [ -z "$file" ] && continue
  base=$(basename "$file")
  if [[ "$file" == *"/core/"* || "$file" == *"/plugins/"* ]]; then
    lines=$(wc -l < "$file")
    if [ "$lines" -gt 400 ]; then
      echo "FAIL (module >400 lines): $file ($lines lines)"
      FAIL=1
    fi
  elif echo " $LEGACY_UI_ALLOWLIST " | grep -q " $base "; then
    lines=$(wc -l < "$file")
    if [ "$lines" -gt 400 ]; then
      echo "WARN (grandfathered until Phase 5, untouched): $file ($lines lines)"
    fi
  fi
done <<< "$ALL_KT"

echo "[2/7] Checking zero runBlocking in src/main..."
MAIN_KT=$(find . -path "*/src/main/*" -name "*.kt" -not -path "*/build/*" 2>/dev/null || true)
if [ -n "$MAIN_KT" ] && echo "$MAIN_KT" | xargs grep -Hn "runBlocking" 2>/dev/null; then
  echo "FAIL: runBlocking found in src/main"
  FAIL=1
fi

echo "[3/7] Checking zero fallbackToDestructiveMigration..."
if [ -n "$ALL_KT" ] && echo "$ALL_KT" | xargs grep -Hn "fallbackToDestructiveMigration" 2>/dev/null; then
  echo "FAIL: fallbackToDestructiveMigration found"
  FAIL=1
fi

echo "[4/7] Checking zero retired gemini-1.5-flash..."
if [ -n "$ALL_KT" ] && echo "$ALL_KT" | xargs grep -Hn "gemini-1\.5-flash" 2>/dev/null; then
  echo "FAIL: gemini-1.5-flash found"
  FAIL=1
fi

echo "[5/7] Checking zero '?key=' API key query params..."
if [ -n "$ALL_KT" ] && echo "$ALL_KT" | xargs grep -Hn "?key=" 2>/dev/null; then
  echo "FAIL: '?key=' query parameter found"
  FAIL=1
fi

echo "[6/7] Checking zero legacy GoodEcho / com.echo identifiers..."
BUILD_AND_MANIFEST=$(find . \( -path "*/src/*" -o -name "*.gradle.kts" \) -not -path "*/build/*" 2>/dev/null || true)
if [ -n "$BUILD_AND_MANIFEST" ] && echo "$BUILD_AND_MANIFEST" | xargs grep -HnE "GoodEcho|com\.echo" 2>/dev/null; then
  echo "FAIL: Legacy GoodEcho or com.echo reference found"
  FAIL=1
fi

echo "[7/7] Checking zero hardcoded 'Madhu' / 'मधु' wake literals in plugins/voice-interrupter/src/main..."
if [ -d "plugins/voice-interrupter/src/main" ] && grep -rniE "(^|[^a-zA-Z])madhu([^a-zA-Z]|$)|मधु" plugins/voice-interrupter/src/main; then
  echo "FAIL: Hardcoded 'Madhu' or 'मधु' wake literal found in plugins/voice-interrupter/src/main"
  FAIL=1
fi

if [ "$FAIL" -ne 0 ]; then
  echo "STATIC GATES FAILED"
  exit 1
fi
echo "ALL STATIC GATES PASSED"
```

## 4. Static Gate Ratchet Script (Windows PowerShell)
```powershell
$ErrorActionPreference = "Stop"
$fail = 0
$ErrorActionPreference = "Continue"
$baseRef = if (git rev-parse --verify v2/autopilot 2>$null) { "v2/autopilot" } else { "HEAD~1" }
$ErrorActionPreference = "Stop"
$allowlist = @("SettingsTab.kt", "DashboardTab.kt", "MainViewModel.kt", "AudioPlayerCard.kt", "DumbHomeTab.kt", "MainScreen.kt")

Write-Host "[1/7] Checking Kotlin file size ratchet (<= 400 lines)..."
$ErrorActionPreference = "Continue"
$changedKt = @(git diff --name-only $baseRef -- '*.kt' 2>$null) + @(git ls-files --others --exclude-standard -- '*.kt' 2>$null) | Sort-Object -Unique
$ErrorActionPreference = "Stop"
foreach ($f in $changedKt) {
    if ($f -and (Test-Path $f)) {
        $lines = (Get-Content $f | Measure-Object -Line).Lines
        if ($lines -gt 400) { Write-Host "FAIL (new/modified >400 lines): $f ($lines lines)"; $fail = 1 }
    }
}

$allKt = Get-ChildItem -Recurse -Filter *.kt | Where-Object { $_.FullName -match '\\src\\' -and $_.FullName -notmatch '\\build\\' }
foreach ($f in $allKt) {
    $lines = (Get-Content $f.FullName | Measure-Object -Line).Lines
    $isModule = ($f.FullName -match '\\(core|plugins)\\')
    if ($isModule -and $lines -gt 400) {
        Write-Host "FAIL (module >400 lines): $($f.FullName) ($lines lines)"; $fail = 1
    } elseif ($allowlist -contains $f.Name -and $lines -gt 400) {
        Write-Host "WARN (grandfathered until Phase 5): $($f.Name) ($lines lines)"
    }
}

$mainKt = $allKt | Where-Object { $_.FullName -match '\\src\\main\\' }
Write-Host "[2/7] Checking zero runBlocking in src/main..."
$m = $mainKt | Select-String -Pattern '\brunBlocking\b'
if ($m) { $m | Format-Table Path, LineNumber, Line; $fail = 1 }

Write-Host "[3/7] Checking zero fallbackToDestructiveMigration..."
$m = $allKt | Select-String -Pattern 'fallbackToDestructiveMigration'
if ($m) { $m | Format-Table Path, LineNumber, Line; $fail = 1 }

Write-Host "[4/7] Checking zero retired gemini-1.5-flash..."
$m = $allKt | Select-String -Pattern 'gemini-1\.5-flash'
if ($m) { $m | Format-Table Path, LineNumber, Line; $fail = 1 }

Write-Host "[5/7] Checking zero '?key=' API key query params..."
$m = $allKt | Select-String -SimpleMatch '?key='
if ($m) { $m | Format-Table Path, LineNumber, Line; $fail = 1 }

Write-Host "[6/7] Checking zero legacy GoodEcho / com.echo identifiers..."
$scope = @($allKt) + @(Get-ChildItem -Recurse -Include *.gradle.kts, AndroidManifest.xml | Where-Object { $_.FullName -notmatch '\\build\\' })
$m = $scope | Select-String -Pattern 'GoodEcho|com\.echo'
if ($m) { $m | Format-Table Path, LineNumber, Line; $fail = 1 }

Write-Host "[7/7] Checking zero hardcoded 'Madhu' / 'मधु' wake literals in plugins/voice-interrupter/src/main..."
if (Test-Path "plugins/voice-interrupter/src/main") {
    $m = Get-ChildItem -Recurse plugins/voice-interrupter/src/main -Filter *.kt | Select-String -Pattern '(?<![a-zA-Z])madhu(?![a-zA-Z])|मधु'
    if ($m) { $m | Format-Table Path, LineNumber, Line; $fail = 1 }
}

if ($fail -ne 0) { throw "STATIC GATES FAILED" }
Write-Host "ALL STATIC GATES PASSED"
```

## 5. Optional Desktop Completion Notifier (`tools/notify_build.py`)
Strictly runs on the developer workstation after verification succeeds (never bundled into Android APKs). Configure opt-in channels in `.shared/notify.env` using `tools/notify.env.example`.

```powershell
python tools/notify_build.py --phase "Phase 3" --branch (git rev-parse --abbrev-ref HEAD) --commit (git rev-parse --short HEAD) --tests "100% green" --apk $apk.Name --status "GREEN"
```

