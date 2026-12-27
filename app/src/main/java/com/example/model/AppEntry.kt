package com.example.model

/**
 * Represents a launchable application installed on the device.
 */
data class AppEntry(
    val packageName: String,
    val activityName: String,
    val label: String,
    val isSystemApp: Boolean
) {
    /** Stable key stored in SharedPreferences for pins, favorites, and hidden lists. */
    val componentKey: String
        get() = "$packageName/$activityName"

    val isBuiltinMiniApp: Boolean
        get() = packageName == BUILTIN_MINI_APP_PKG

    companion object {
        const val BUILTIN_MINI_APP_PKG = "kit.app"
    }
}

/**
 * Represents a user-created folder on the Home workspace.
 */
data class FolderData(
    val id: String,
    val name: String,
    val appKeys: List<String>
) {
    val itemKey: String
        get() = "$FOLDER_PREFIX$id"

    companion object {
        const val FOLDER_PREFIX = "folder:"
        fun isFolderKey(key: String): Boolean = key.startsWith(FOLDER_PREFIX)
        fun extractId(key: String): String = key.removePrefix(FOLDER_PREFIX)
    }
}

enum class DrawerTab {
    ALL,
    FAVORITES,
    HIDDEN
}

enum class GridPreset(val cols: Int, val homeRows: Int, val label: String) {
    COMPACT_4X4(4, 3, "4×4"),
    CLASSIC_4X5(4, 3, "4×5"),
    DENSE_5X5(5, 3, "5×5");

    companion object {
        fun fromName(name: String?): GridPreset =
            values().firstOrNull { it.name == name } ?: CLASSIC_4X5
    }
}

enum class IconSizePreset(val iconDp: Int, val labelDp: Int) {
    SMALL(44, 11),
    MEDIUM(52, 12),
    LARGE(58, 12);

    companion object {
        fun fromName(name: String?): IconSizePreset =
            values().firstOrNull { it.name == name } ?: MEDIUM
    }
}

enum class ClockStyle {
    KITKAT_THIN,
    CLASSIC;

    companion object {
        fun fromName(name: String?): ClockStyle =
            values().firstOrNull { it.name == name } ?: CLASSIC
    }
}

enum class DrawerTheme {
    DARK,
    AMOLED,
    LIGHT;

    companion object {
        fun fromName(name: String?): DrawerTheme =
            values().firstOrNull { it.name == name } ?: DARK
    }
}

enum class WallpaperMode {
    VIOLET_LIGHTNING,
    BUILTIN_KITKAT,
    CUSTOM_GALLERY,
    SYSTEM;

    companion object {
        fun fromName(name: String?): WallpaperMode =
            values().firstOrNull { it.name == name } ?: VIOLET_LIGHTNING
    }
}

enum class IconStyle {
    KIT_NEON_PACK,
    VIOLET_GLASS,
    ORIGINAL_ROUNDED;

    companion object {
        fun fromName(name: String?): IconStyle =
            values().firstOrNull { it.name == name } ?: KIT_NEON_PACK
    }
}

enum class LauncherStyle {
    PIXEL_LIGHT,
    PIXEL_DARK,
    N1X_GLASS;

    val isDark: Boolean get() = this != PIXEL_LIGHT
    val isGlass: Boolean get() = this == N1X_GLASS

    companion object {
        fun fromName(name: String?): LauncherStyle =
            values().firstOrNull { it.name == name } ?: N1X_GLASS
    }
}

enum class SpringStiffness(val stiffness: Float, val dampingRatio: Float) {
    SOFT(250f, 0.70f),
    PIXEL(420f, 0.80f),
    SNAPPY(650f, 0.88f);

    companion object {
        fun fromName(name: String?): SpringStiffness =
            values().firstOrNull { it.name == name } ?: PIXEL
    }
}

data class AccentTheme(
    val color: Int,
    val bgDeep: Int,
    val bgSurface: Int,
    val label: String,
    val isCustom: Boolean = false
) {
    companion object {
        fun fromPreset(preset: AccentPreset): AccentTheme =
            AccentTheme(preset.color, preset.bgDeep, preset.bgSurface, preset.label, isCustom = false)

        /** Generates harmonious dark background and card surface shades from any chosen accent color. */
        fun fromCustomColor(rawColor: Int, label: String = "Свой"): AccentTheme {
            val opaque = rawColor or 0xFF000000.toInt()
            val hsv = FloatArray(3)
            android.graphics.Color.colorToHSV(opaque, hsv)
            val hue = hsv[0]
            val baseSat = hsv[1]
            // Keep neutral grays neutral, tint saturated hues subtly for deep glass aesthetic
            val deepSat = (baseSat * 0.72f).coerceIn(0f, 0.78f)
            val surfSat = (baseSat * 0.65f).coerceIn(0f, 0.72f)
            val bgDeep = android.graphics.Color.HSVToColor(floatArrayOf(hue, deepSat, 0.08f))
            val bgSurface = android.graphics.Color.HSVToColor(floatArrayOf(hue, surfSat, 0.16f))
            return AccentTheme(opaque, bgDeep, bgSurface, label, isCustom = true)
        }

        fun formatHex(color: Int): String = String.format("#%06X", 0xFFFFFF and color)
    }
}

enum class AccentPreset(
    val color: Int,
    val bgDeep: Int,
    val bgSurface: Int,
    val label: String
) {
    VIOLET_GLOW(0xFFC084FC.toInt(), 0xFF090410.toInt(), 0xFF150C26.toInt(), "Неон"),
    HOLO_BLUE(0xFF33B5E5.toInt(), 0xFF040D16.toInt(), 0xFF0A1A2B.toInt(), "Holo"),
    TEAL(0xFF00E5FF.toInt(), 0xFF031216.toInt(), 0xFF082028.toInt(), "Кибер"),
    EMERALD(0xFF34D399.toInt(), 0xFF04120D.toInt(), 0xFF09221A.toInt(), "Изумруд"),
    MINT_LIME(0xFFA3E635.toInt(), 0xFF0A1204.toInt(), 0xFF15240A.toInt(), "Лайм"),
    AMBER(0xFFFFA726.toInt(), 0xFF140C04.toInt(), 0xFF23160A.toInt(), "Янтарь"),
    SUNSET_ORANGE(0xFFFF6B35.toInt(), 0xFF170804.toInt(), 0xFF28120B.toInt(), "Закат"),
    CRIMSON(0xFFF43F5E.toInt(), 0xFF16050A.toInt(), 0xFF250B13.toInt(), "Рубин"),
    CYBER_PINK(0xFFFF4FD8.toInt(), 0xFF150413.toInt(), 0xFF240A21.toInt(), "Роза"),
    KITKAT_WHITE(0xFFF1F5F9.toInt(), 0xFF090C12.toInt(), 0xFF131924.toInt(), "Лёд");

    companion object {
        fun fromName(name: String?): AccentPreset =
            values().firstOrNull { it.name == name } ?: VIOLET_GLOW
    }
}
