package dev.clemiz.workout.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val Green = Color(0xFF1F6F4A)
private val GreenLight = Color(0xFF8FD8AE)

/** Colour of the Finish button, kept fixed so it always stands out. */
val FinishGreen = Color(0xFF2E9D5B)

/** Colours of the streak circle, fixed for the same reason; mid-tones that show on the light and the dark card. */
val StreakBlue = Color(0xFF1E88E5)
val StreakGray = Color(0xFF858585)

@Composable
fun WorkoutTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val colors = when {
        Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColorScheme(primary = GreenLight, secondary = GreenLight)
        else -> lightColorScheme(primary = Green, secondary = Green)
    }
    MaterialTheme(colorScheme = colors, content = content)
}
