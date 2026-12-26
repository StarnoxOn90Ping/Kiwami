package nox.kiwami.ui.theme

import android.content.Context
import androidx.appcompat.R as AppCompatR
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.google.android.material.R as MaterialR
import com.google.android.material.color.MaterialColors

@Immutable
data class KiwamiColors(
    val background: Color,
    val surface: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    val error: Color,
    val onError: Color,
    val onPrimary: Color,
    val outline: Color
) {
    val card = onSurface.copy(alpha = 20f / 255f)
    val divider = onSurface.copy(alpha = 18f / 255f)
    val iconTile = primary.copy(alpha = 46f / 255f)
}

private fun resolveColors(host: Context): KiwamiColors {
    fun color(attribute: Int) = Color(MaterialColors.getColor(host, attribute, "KiwamiTheme"))

    return KiwamiColors(
        background = color(android.R.attr.colorBackground),
        surface = color(MaterialR.attr.colorSurface),
        onSurface = color(MaterialR.attr.colorOnSurface),
        onSurfaceVariant = color(MaterialR.attr.colorOnSurfaceVariant),
        primary = color(AppCompatR.attr.colorPrimary),
        secondary = color(MaterialR.attr.colorSecondary),
        tertiary = color(MaterialR.attr.colorTertiary),
        error = color(AppCompatR.attr.colorError),
        onError = color(MaterialR.attr.colorOnError),
        onPrimary = color(MaterialR.attr.colorOnPrimary),
        outline = color(MaterialR.attr.colorOutline)
    )
}

private val LocalColors = staticCompositionLocalOf<KiwamiColors> {
    error("Wrap this content in KiwamiTheme")
}

private val LocalTypography = staticCompositionLocalOf<KiwamiTypography> {
    error("Wrap this content in KiwamiTheme")
}

object Kiwami {
    val spacing = KiwamiSpacing
    val shapes = KiwamiShapes
    val elevation = KiwamiElevation

    val typography: KiwamiTypography
        @Composable @ReadOnlyComposable get() = LocalTypography.current

    val colors: KiwamiColors
        @Composable @ReadOnlyComposable get() = LocalColors.current
}

@Composable
fun KiwamiTheme(
    host: Context = LocalContext.current,
    content: @Composable () -> Unit
) {
    val configuration = LocalConfiguration.current
    val colors = remember(host, configuration) { resolveColors(host) }
    val typography = remember(host, configuration) {
        val family = android.util.TypedValue()
        host.theme.resolveAttribute(android.R.attr.fontFamily, family, true)
        KiwamiTypography(systemFont = family.string?.toString() == "sans-serif")
    }
    CompositionLocalProvider(
        LocalColors provides colors,
        LocalTypography provides typography,
        content = content
    )
}
