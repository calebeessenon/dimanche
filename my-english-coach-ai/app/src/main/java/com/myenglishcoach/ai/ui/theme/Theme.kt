package com.myenglishcoach.ai.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Vert de course britannique, avec le rouge des boîtes aux lettres réservé aux corrections et aux alertes. */
private val Light = lightColorScheme(
    primary = Color(0xFF0E5A49), onPrimary = Color.White,
    primaryContainer = Color(0xFFD3EBE2), onPrimaryContainer = Color(0xFF06382D),
    secondary = Color(0xFF47635A), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE2ECE7), onSecondaryContainer = Color(0xFF1B302A),
    error = Color(0xFFB3261E), onError = Color.White,
    errorContainer = Color(0xFFFBE4E1), onErrorContainer = Color(0xFF6B140E),
    background = Color(0xFFF4F8F6), onBackground = Color(0xFF14211D),
    surface = Color(0xFFFFFFFF), onSurface = Color(0xFF14211D),
    surfaceVariant = Color(0xFFE7EFEB), onSurfaceVariant = Color(0xFF50625B),
    surfaceContainer = Color(0xFFFFFFFF), surfaceContainerHigh = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainerHighest = Color(0xFFE7EFEB),
    outline = Color(0xFF7D8F88), outlineVariant = Color(0xFFD3DED9),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF7BD3B8), onPrimary = Color(0xFF00382B),
    primaryContainer = Color(0xFF164C3E), onPrimaryContainer = Color(0xFFCBEFE2),
    secondary = Color(0xFFB0CCC1), onSecondary = Color(0xFF1B352C),
    secondaryContainer = Color(0xFF263832), onSecondaryContainer = Color(0xFFD3E5DD),
    error = Color(0xFFFFB4A9), onError = Color(0xFF680F08),
    errorContainer = Color(0xFF53201B), onErrorContainer = Color(0xFFFFDAD5),
    background = Color(0xFF0D1614), onBackground = Color(0xFFE2EBE7),
    surface = Color(0xFF16221F), onSurface = Color(0xFFE2EBE7),
    surfaceVariant = Color(0xFF22312C), onSurfaceVariant = Color(0xFFA9BBB3),
    surfaceContainer = Color(0xFF16221F), surfaceContainerHigh = Color(0xFF1C2A26), surfaceContainerLow = Color(0xFF16221F),
    surfaceContainerHighest = Color(0xFF22312C),
    outline = Color(0xFF80938B), outlineVariant = Color(0xFF30413B),
)

data class ExtraColors(val good: Color, val warn: Color, val bar: Color)

val LocalExtra = staticCompositionLocalOf { ExtraColors(Color.Green, Color.Yellow, Color.Green) }

private val Type = Typography().run {
    copy(
        displaySmall = TextStyle(fontSize = 40.sp, lineHeight = 44.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp),
        headlineMedium = TextStyle(fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
        headlineSmall = TextStyle(fontSize = 21.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
        titleLarge = titleLarge.copy(fontSize = 19.sp, fontWeight = FontWeight.SemiBold),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold),
        bodyLarge = bodyLarge.copy(lineHeight = 24.sp, letterSpacing = 0.sp),
        bodyMedium = bodyMedium.copy(lineHeight = 21.sp, letterSpacing = 0.sp),
    )
}

@Composable
fun CoachTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val extra = if (dark) ExtraColors(Color(0xFF7BD3B8), Color(0xFFF0C26B), Color(0xFF3E9E85))
    else ExtraColors(Color(0xFF0E7A5F), Color(0xFF8A5A00), Color(0xFF1F7A64))
    CompositionLocalProvider(LocalExtra provides extra) {
        MaterialTheme(
            colorScheme = if (dark) Dark else Light,
            typography = Type,
            shapes = Shapes(small = RoundedCornerShape(10.dp), medium = RoundedCornerShape(16.dp), large = RoundedCornerShape(22.dp)),
            content = content,
        )
    }
}
