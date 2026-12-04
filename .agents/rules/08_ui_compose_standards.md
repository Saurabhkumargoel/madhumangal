---
trigger: glob
globs: "**/ui/**"
---
# Jetpack Compose UI & UX Standards

1. **Thin UI Layer & File Cap:** Every UI `.kt` file MUST stay `<= 400 lines`. Composables must remain stateless/thin, observing immutable `StateFlow` UI models exposed by ViewModels (zero repository/network/SQL calls in Composables).
2. **Curated Aesthetic Palette:**
   - Zero garish neon colors.
   - Dark theme: deep charcoal OLED gradients (`#0F141C` -> `#07090E`), calm slate borders (`#222F3E`), muted emerald active states (`#10B981`).
   - Support Material You dynamic color (Android 12+) plus high-contrast corporate Light theme.
3. **Primary User Surfaces:**
   - Prominent Operating Mode Switcher (`Interrupt | Reply | Record`).
   - Single master `Personalised Mode` checkbox/toggle.
   - Dedicated Plugin Manager screen (reflecting real `healthCheck()` telemetry).
   - Speaker ID (`SPEAKER_XXX`) naming & cluster merge screen.
4. **Developer Mode Meta-Controls:**
   - **Active Option Safeguard:** Visibility toggles next to currently selected/active options must be disabled/grayed out so active functionality cannot be hidden.
   - **Gesture Isolation:** Tapping a visibility checkbox toggles visibility; tapping the row body selects the option.
5. **Lists, Ergonomics & Safety:**
   - Use stable, namespaced `LazyColumn` keys (`"${groupId}_${itemId}"`).
   - Maintain comfortable touch targets (`>= 44.dp`).
   - Guard destructive or multi-stage pipeline runs with explicit confirmation dialogs.
6. **Priority Back Navigation:**
   - (1) Clear active multi-selection or open dialogs ->
   - (2) Clear active search query ->
   - (3) Return from secondary tab to Home tab ->
   - (4) Double-back within 5 seconds on Home tab with Toast prompt before finishing activity.
