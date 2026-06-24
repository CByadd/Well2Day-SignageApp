package `in`.well2day.signage

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val LightColors = lightColorScheme(
    primary = androidx.compose.ui.graphics.Color(0xFF0E5A8A),
    secondary = androidx.compose.ui.graphics.Color(0xFFF39237),
    tertiary = androidx.compose.ui.graphics.Color(0xFF2E7D32),
    background = androidx.compose.ui.graphics.Color(0xFFF4E7D6)
)

private val DarkColors = darkColorScheme(
    primary = androidx.compose.ui.graphics.Color(0xFF66BEE8),
    secondary = androidx.compose.ui.graphics.Color(0xFFFFB35C),
    tertiary = androidx.compose.ui.graphics.Color(0xFF7CD67F)
)

@Composable
fun Well2DayTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        content = content
    )
}
