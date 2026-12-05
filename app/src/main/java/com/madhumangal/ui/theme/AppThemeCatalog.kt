package com.madhumangal.ui.theme

import androidx.compose.ui.graphics.Color

data class AppThemeOption(
    val id: String,
    val name: String,
    val description: String,
    val primaryColor: Color,
    val backgroundColor: Color,
    val surfaceColor: Color,
    val accentColor: Color
)

internal val ALL_APP_THEMES = listOf(
    AppThemeOption(
        id = "MATERIAL_YOU",
        name = "Material You (Dynamic Monet)",
        description = "Adaptive colors matched dynamically to your Android wallpaper (Android 12+)",
        primaryColor = Color(0xFF0284C7),
        backgroundColor = Color(0xFF0F172A),
        surfaceColor = Color(0xFF1E293B),
        accentColor = Color(0xFF38BDF8)
    ),
    AppThemeOption(
        id = "GRADIENT_BLACK",
        name = "Obsidian Gradient Black",
        description = "Silky gradient black tones, zero neon, high-contrast slate",
        primaryColor = Color(0xFF38BDF8),
        backgroundColor = Color(0xFF07090E),
        surfaceColor = Color(0xFF10141D),
        accentColor = Color(0xFF94A3B8)
    ),
    AppThemeOption(
        id = "LIGHT",
        name = "Light Mode",
        description = "Crisp corporate light palette with high legibility",
        primaryColor = Color(0xFF0284C7),
        backgroundColor = Color(0xFFF8FAFC),
        surfaceColor = Color(0xFFFFFFFF),
        accentColor = Color(0xFF7C3AED)
    ),
    AppThemeOption(
        id = "DARK",
        name = "Dark Mode",
        description = "Clean deep dark slate for high contrast",
        primaryColor = Color(0xFF38BDF8),
        backgroundColor = Color(0xFF0B0F17),
        surfaceColor = Color(0xFF151D2A),
        accentColor = Color(0xFFA855F7)
    ),
    AppThemeOption(
        id = "SYSTEM",
        name = "System Default",
        description = "Adapts automatically to Android system dark/light theme",
        primaryColor = Color(0xFF38BDF8),
        backgroundColor = Color(0xFF0F172A),
        surfaceColor = Color(0xFF1E293B),
        accentColor = Color(0xFFA855F7)
    ),
    AppThemeOption(
        id = "AMOLED_HIGH",
        name = "AMOLED High",
        description = "True pitch black pixels, zero gray haze, ultra-minimal styling",
        primaryColor = Color(0xFF38BDF8),
        backgroundColor = Color(0xFF000000),
        surfaceColor = Color(0xFF000000),
        accentColor = Color(0xFFA855F7)
    ),
    AppThemeOption(
        id = "AMOLED_BLACK",
        name = "AMOLED Pitch",
        description = "Pitch black background with subtle dark gray accents",
        primaryColor = Color(0xFF38BDF8),
        backgroundColor = Color(0xFF000000),
        surfaceColor = Color(0xFF121212),
        accentColor = Color(0xFFA855F7)
    ),
    AppThemeOption(
        id = "TELEGRAM",
        name = "Telegram Dark",
        description = "Authentic Telegram slate blue & dark chat surface aesthetic",
        primaryColor = Color(0xFF5288C1),
        backgroundColor = Color(0xFF0E1621),
        surfaceColor = Color(0xFF17212B),
        accentColor = Color(0xFF2B5278)
    ),
    AppThemeOption(
        id = "MIDNIGHT_BLUE",
        name = "Midnight Blue",
        description = "Modern dark slate & sky blue",
        primaryColor = Color(0xFF38BDF8),
        backgroundColor = Color(0xFF0F172A),
        surfaceColor = Color(0xFF1E293B),
        accentColor = Color(0xFFA855F7)
    ),
    AppThemeOption(
        id = "DRACULA",
        name = "Dracula",
        description = "Developer dark theme with pastel purple & green",
        primaryColor = Color(0xFFBD93F9),
        backgroundColor = Color(0xFF282A36),
        surfaceColor = Color(0xFF44475A),
        accentColor = Color(0xFF50FA7B)
    ),
    AppThemeOption(
        id = "EMERALD_FOREST",
        name = "Emerald Forest",
        description = "Calming deep pine green & mint emerald",
        primaryColor = Color(0xFF10B981),
        backgroundColor = Color(0xFF05201A),
        surfaceColor = Color(0xFF0A362C),
        accentColor = Color(0xFF34D399)
    ),
    AppThemeOption(
        id = "CYBERPUNK",
        name = "Cyberpunk Neon",
        description = "Electric neon yellow, cyan & magenta",
        primaryColor = Color(0xFFFFE600),
        backgroundColor = Color(0xFF0D0221),
        surfaceColor = Color(0xFF1B1035),
        accentColor = Color(0xFF00F0FF)
    ),
    AppThemeOption(
        id = "CUSTOM",
        name = "Custom Theme (Clone & Create)",
        description = "Personalized custom palette cloned from any preset or created from scratch",
        primaryColor = Color(0xFF38BDF8),
        backgroundColor = Color(0xFF0F172A),
        surfaceColor = Color(0xFF1E293B),
        accentColor = Color(0xFFA855F7)
    )
)
