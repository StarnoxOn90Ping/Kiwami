package nox.kiwami.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nox.kiwami.R

private val poppins by lazy {
    FontFamily(
        Font(R.font.poppins, FontWeight.Normal),
        Font(R.font.poppins_semi_bold, FontWeight.SemiBold),
        Font(R.font.poppins_bold, FontWeight.Bold)
    )
}

@Immutable
class KiwamiTypography internal constructor(systemFont: Boolean) {
    private val family = if (systemFont) FontFamily.Default else poppins

    private fun style(size: Int, height: Int, weight: FontWeight) = TextStyle(
        fontFamily = family,
        fontWeight = weight,
        fontSize = size.sp,
        lineHeight = height.sp
    )

    val pageTitle = style(24, 32, FontWeight.Bold)
    val sectionTitle = style(20, 28, FontWeight.Bold)
    val rowTitle = style(16, 24, FontWeight.Bold)
    val body = style(14, 21, FontWeight.Normal)
    val description = style(13, 20, FontWeight.SemiBold)
    val label = style(12, 18, FontWeight.Bold)
}

object KiwamiSpacing {
    val tiny = 4.dp
    val small = 8.dp
    val medium = 12.dp
    val large = 16.dp
    val extraLarge = 24.dp
    val settingsDividerInset = 66.dp
}

object KiwamiShapes {
    val tile = RoundedCornerShape(12.dp)
    val card = RoundedCornerShape(20.dp)
    val sheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val pill = RoundedCornerShape(percent = 50)
}

object KiwamiElevation {
    val flat = 0.dp
    val raised = 2.dp
    val floating = 6.dp
}
