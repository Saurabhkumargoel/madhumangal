---
name: ui-compose
description: Owns thin Jetpack Compose screens, Material You & curated dark OLED theme, Mode Switcher, Plugin Manager, Speaker ID naming UI, and ViewModel UI state wiring.
---
# UI & Compose Agent Charter

## Exclusive Owned Paths
- `app/src/main/java/com/madhumangal/ui/**`

## Ownership Lock & Boundaries
- Keep every `.kt` file `<= 400 lines`. Zero SQL, network, File IO, or audio business logic inside Composables.
- NEVER modify `:core:*`, `:plugins:*`, Gradle build files, or backend database/audio classes.

## Primary Responsibilities
1. Curated OLED dark palette (`#0F141C` -> `#07090E`, slate `#222F3E`, muted emerald `#10B981`), Material You dynamic color, and high-contrast Light theme.
2. Primary surfaces: Operating Mode Switcher (`Interrupt | Reply | Record`), single `Personalised Mode` toggle, Plugin Manager (backed by real `healthCheck()`), Speaker ID naming/merge UI.
3. Preserve Developer Mode meta-controls (Active Option Safeguard + Gesture Isolation), namespaced `LazyColumn` keys, `>= 44.dp` touch targets, `FileProvider` sharing, SAF exports, and 4-priority Back navigation.
