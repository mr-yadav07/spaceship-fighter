package app.espcontrol.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

enum class AppTheme(val id: Int, val title: String, val description: String) {
    MIDNIGHT(0, "Midnight", "Balanced dark graphite with soft periwinkle accents."),
    AMOLED(1, "AMOLED", "True black surfaces with restrained neon teal highlights."),
    LIGHT(2, "Light", "Clean paper-white surfaces, calm blue accents and dark readable text."),
    OCEAN(3, "Ocean", "Deep blue-green surfaces with vibrant aqua accents.");

    companion object {
        fun fromId(id: Int): AppTheme = entries.firstOrNull { it.id == id } ?: MIDNIGHT
    }
}

private data class Palette(
    val isLight: Boolean,
    val bg1: Color, val bg2: Color, val card: Color, val cardAlt: Color,
    val text: Color, val muted: Color, val accent: Color, val accentSoft: Color, val onAccent: Color,
    val orange: Color, val green: Color, val red: Color, val greenChannel: Color, val blueChannel: Color,
    val off: Color, val warn: Color, val danger: Color, val line: Color, val track: Color,
    val glass: Color, val overlay: Color, val sideActive: Color, val lineSoft: Color,
    val aquaBg: Color, val aquaNav: Color, val aquaSurface: Color, val aquaSurfaceAlt: Color,
    val aquaSelected: Color, val aquaText: Color, val aquaMuted: Color, val aquaAccent: Color,
    val aquaBorder: Color, val aquaGood: Color, val aquaWarn: Color, val aquaTrack: Color,
    val waterTop: Color, val waterBottom: Color,
)

private object Palettes {
    val midnight = Palette(
        false, Color(0xFF161924), Color(0xFF0B0C10), Color(0xFF1E212D), Color(0xFF282D3B),
        Color(0xFFF2F3F7), Color(0xFF9AA0B2), Color(0xFF7AA2FF), Color(0x267AA2FF), Color(0xFF0A1020),
        Color(0xFFFF9B00), Color(0xFF4ADE80), Color(0xFFFF3B30), Color(0xFF34C759), Color(0xFF3B6BFF),
        Color(0xFF4A4D5A), Color(0xFFFFB454), Color(0xFFFF8A80), Color(0x24FFFFFF), Color(0x1AFFFFFF),
        Color(0xB812141C), Color(0x50101420), Color(0xFF1E2740), Color(0x18FFFFFF),
        Color(0xFF07131D), Color(0xFF0B1D29), Color(0xFF102936), Color(0xFF153746),
        Color(0xFF123B4D), Color(0xFFE4F8FF), Color(0xFF91ADBA), Color(0xFF63D8F5),
        Color(0xFF234656), Color(0xFF4BE0B2), Color(0xFFFFC36B), Color(0xFF29495A),
        Color(0xFF9AF3FF), Color(0xFF0879B9),
    )

    val amoled = Palette(
        false, Color(0xFF000000), Color(0xFF000000), Color(0xFF080A0D), Color(0xFF11161B),
        Color(0xFFF4FAF9), Color(0xFF899994), Color(0xFF00DCC2), Color(0x2600DCC2), Color(0xFF00110E),
        Color(0xFFFFC857), Color(0xFF62F5B0), Color(0xFFFF665C), Color(0xFF4CE0A0), Color(0xFF65BFFF),
        Color(0xFF3B4645), Color(0xFFFFD166), Color(0xFFFF837B), Color(0x3324E8CE), Color(0x1FBAFFF2),
        Color(0xE6000000), Color(0x99000000), Color(0xFF092522), Color(0x1F00DCC2),
        Color(0xFF000000), Color(0xFF050707), Color(0xFF090F10), Color(0xFF10191A),
        Color(0xFF082D2B), Color(0xFFE8FFFA), Color(0xFF89AAA3), Color(0xFF00E6CA),
        Color(0xFF1E4944), Color(0xFF4DFFB5), Color(0xFFFFD166), Color(0xFF193B38),
        Color(0xFF86FFE7), Color(0xFF00A98E),
    )

    val light = Palette(
        true, Color(0xFFE9EEF6), Color(0xFFF7F9FC), Color(0xFFFFFFFF), Color(0xFFEFF3F8),
        Color(0xFF17243A), Color(0xFF5B687D), Color(0xFF315FCB), Color(0x26315FCB), Color.White,
        Color(0xFF9B5700), Color(0xFF16834A), Color(0xFFC62828), Color(0xFF218A54), Color(0xFF315FCB),
        Color(0xFF9BA7B7), Color(0xFF965000), Color(0xFFB3261E), Color(0x261B2E4B), Color(0x141B2E4B),
        Color(0xF2FFFFFF), Color(0x550F1B2D), Color(0xFFDCE7F8), Color(0x1F17243A),
        Color(0xFFF1F6FA), Color(0xFFE5EEF6), Color(0xFFFFFFFF), Color(0xFFF5F8FB),
        Color(0xFFE2F0F8), Color(0xFF182B3D), Color(0xFF5C7082), Color(0xFF176A9C),
        Color(0xFFBBD1E0), Color(0xFF167B53), Color(0xFF925400), Color(0xFFDDEAF2),
        Color(0xFF9BDDF5), Color(0xFF1686BC),
    )

    val ocean = Palette(
        false, Color(0xFF0B3540), Color(0xFF05232D), Color(0xFF103B47), Color(0xFF174B58),
        Color(0xFFE8FAFC), Color(0xFF93B9C2), Color(0xFF39D9C8), Color(0x2639D9C8), Color(0xFF052C30),
        Color(0xFFF4BE6A), Color(0xFF65E0A7), Color(0xFFFF6B67), Color(0xFF40C994), Color(0xFF5DB7F2),
        Color(0xFF42636A), Color(0xFFFFC477), Color(0xFFFF918D), Color(0x2E9AE0E7), Color(0x1F9AE0E7),
        Color(0xE6092630), Color(0x6600151D), Color(0xFF15515A), Color(0x1F9AE0E7),
        Color(0xFF031E29), Color(0xFF052B37), Color(0xFF0B3B48), Color(0xFF12505D),
        Color(0xFF0D5361), Color(0xFFE7FAFF), Color(0xFF8FC2CE), Color(0xFF39D9C8),
        Color(0xFF226170), Color(0xFF65E0A7), Color(0xFFFFC477), Color(0xFF20515C),
        Color(0xFF9FF8EA), Color(0xFF0E93B8),
    )
}

object C {
    var palette by mutableStateOf(Palettes.midnight)
        private set

    fun apply(themeId: Int) {
        val next = when (AppTheme.fromId(themeId)) {
            AppTheme.MIDNIGHT -> Palettes.midnight
            AppTheme.AMOLED -> Palettes.amoled
            AppTheme.LIGHT -> Palettes.light
            AppTheme.OCEAN -> Palettes.ocean
        }
        if (palette != next) palette = next
    }

    val Accent get() = palette.accent
    val AccentSoft get() = palette.accentSoft
    val OnAccent get() = palette.onAccent
    val Orange get() = palette.orange
    val Muted get() = palette.muted
    val Text get() = palette.text
    val Green get() = palette.green
    val RedCh get() = palette.red
    val GreenCh get() = palette.greenChannel
    val BlueCh get() = palette.blueChannel
    val Off get() = palette.off
    val Warn get() = palette.warn
    val Danger get() = palette.danger
    val Glass get() = palette.glass
    val Line get() = palette.line
    val Card get() = palette.card
    val CardAlt get() = palette.cardAlt
    val Track get() = palette.track
    val Bg1 get() = palette.bg1
    val Bg2 get() = palette.bg2
    val Overlay get() = palette.overlay
    val SideActive get() = palette.sideActive
    val LineSoft get() = palette.lineSoft
    val AquaBg get() = palette.aquaBg
    val AquaNav get() = palette.aquaNav
    val AquaSurface get() = palette.aquaSurface
    val AquaSurfaceAlt get() = palette.aquaSurfaceAlt
    val AquaSelected get() = palette.aquaSelected
    val AquaText get() = palette.aquaText
    val AquaMuted get() = palette.aquaMuted
    val AquaAccent get() = palette.aquaAccent
    val AquaBorder get() = palette.aquaBorder
    val AquaGood get() = palette.aquaGood
    val AquaWarn get() = palette.aquaWarn
    val AquaTrack get() = palette.aquaTrack
    val WaterTop get() = palette.waterTop
    val WaterBottom get() = palette.waterBottom
}

@Composable
fun EspTheme(themeId: Int = 0, content: @Composable () -> Unit) {
    SideEffect { C.apply(themeId) }
    val palette = C.palette
    MaterialTheme(
        colorScheme = if (palette.isLight) lightColorScheme(
            primary = palette.accent,
            onPrimary = Color.White,
            secondary = palette.orange,
            onSecondary = Color.White,
            background = palette.bg2,
            onBackground = palette.text,
            surface = palette.card,
            onSurface = palette.text,
            surfaceVariant = palette.cardAlt,
            onSurfaceVariant = palette.muted,
            outline = palette.line,
        ) else darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            secondary = palette.orange,
            onSecondary = palette.onAccent,
            background = palette.bg2,
            onBackground = palette.text,
            surface = palette.card,
            onSurface = palette.text,
            surfaceVariant = palette.cardAlt,
            onSurfaceVariant = palette.muted,
            outline = palette.line,
        ),
        content = content,
    )
}
