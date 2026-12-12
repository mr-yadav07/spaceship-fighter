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

object C {
    var Accent by mutableStateOf(Color(0xFF7AA2FF))
    var Orange by mutableStateOf(Color(0xFFFF9B00))
    var Muted by mutableStateOf(Color(0xFF9AA0B2))
    var Text by mutableStateOf(Color(0xFFF2F3F7))
    var Green by mutableStateOf(Color(0xFF4ADE80))
    var RedCh by mutableStateOf(Color(0xFFFF3B30))
    var GreenCh by mutableStateOf(Color(0xFF34C759))
    var BlueCh by mutableStateOf(Color(0xFF3B6BFF))
    var Off by mutableStateOf(Color(0xFF4A4D5A))
    var Warn by mutableStateOf(Color(0xFFFFB454))
    var Danger by mutableStateOf(Color(0xFFFF8A80))
    var Glass by mutableStateOf(Color(0xB812141C))
    var Line by mutableStateOf(Color(0x24FFFFFF))
    var Card by mutableStateOf(Color(0xDB1E212D))
    var Track by mutableStateOf(Color(0x1AFFFFFF))
    var Bg1 by mutableStateOf(Color(0xFF161924))
    var Bg2 by mutableStateOf(Color(0xFF0B0C10))

    fun apply(light: Boolean) {
        Accent = if (light) Color(0xFF315FCB) else Color(0xFF7AA2FF)
        Orange = if (light) Color(0xFFB85B00) else Color(0xFFFF9B00)
        Muted = if (light) Color(0xFF626B7B) else Color(0xFF9AA0B2)
        Text = if (light) Color(0xFF172033) else Color(0xFFF2F3F7)
        Green = if (light) Color(0xFF16834A) else Color(0xFF4ADE80)
        RedCh = Color(0xFFFF3B30)
        GreenCh = Color(0xFF34C759)
        BlueCh = Color(0xFF3B6BFF)
        Off = if (light) Color(0xFF9AA3B2) else Color(0xFF4A4D5A)
        Warn = if (light) Color(0xFF965000) else Color(0xFFFFB454)
        Danger = if (light) Color(0xFFB3261E) else Color(0xFFFF8A80)
        Glass = if (light) Color(0xEFFFFFFF) else Color(0xB812141C)
        Line = if (light) Color(0x330F1B2D) else Color(0x24FFFFFF)
        Card = if (light) Color(0xFFF2F4F8) else Color(0xDB1E212D)
        Track = if (light) Color(0x1F172033) else Color(0x1AFFFFFF)
        Bg1 = if (light) Color(0xFFEAF0F8) else Color(0xFF161924)
        Bg2 = if (light) Color(0xFFF8FAFD) else Color(0xFF0B0C10)
    }
}

@Composable
fun EspTheme(light: Boolean = false, content: @Composable () -> Unit) {
    SideEffect { C.apply(light) }
    MaterialTheme(
        colorScheme = if (light) lightColorScheme(
            primary = C.Accent, background = C.Bg2, surface = C.Bg2,
            onBackground = C.Text, onSurface = C.Text,
        ) else darkColorScheme(primary = C.Accent, background = C.Bg2, surface = C.Bg2),
        content = content,
    )
}
