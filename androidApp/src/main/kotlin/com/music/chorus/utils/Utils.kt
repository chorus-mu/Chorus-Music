package pushkar.chorus.music.utils

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape
import androidx.compose.ui.graphics.Shape
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** Converts a TextStyle's lineHeight to Dp safely without throwing when lineHeight is Unspecified or Em. */
fun TextStyle.lineHeightDp(
    density: Density,
    fallbackFontSize: TextUnit = 16.sp,
): Dp = with(density) {
    when {
        lineHeight.isSp -> lineHeight.toDp()
        fontSize.isSp -> fontSize.toDp() * 1.35f
        else -> fallbackFontSize.toDp() * 1.35f
    }
}

fun setAppLocale(context: Context, locale: Locale) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        context.getSystemService(LocaleManager::class.java)?.applicationLocales = LocaleList(locale)
    } else {
        val config = Configuration(context.resources.configuration)
        config.setLocale(locale)
        @Suppress("DEPRECATION")
        context.resources.updateConfiguration(config, context.resources.displayMetrics)
    }
}

private val cachedListItemShapes = ConcurrentHashMap<Long, Shape>()

fun listItemShape(index: Int, count: Int, radius: Dp = 24.dp): Shape {
    val kind = when {
        count == 1 -> 0L
        index == 0 -> 1L
        index == count - 1 -> 2L
        else -> return RectangleShape
    }
    val key = (radius.value.toRawBits().toLong() shl 2) or kind
    return cachedListItemShapes.getOrPut(key) {
        val smoothness = 60
        when (kind) {
            0L -> AbsoluteSmoothCornerShape(
                cornerRadiusTL = radius, smoothnessAsPercentTL = smoothness,
                cornerRadiusTR = radius, smoothnessAsPercentTR = smoothness,
                cornerRadiusBL = radius, smoothnessAsPercentBL = smoothness,
                cornerRadiusBR = radius, smoothnessAsPercentBR = smoothness
            )
            1L -> AbsoluteSmoothCornerShape(
                cornerRadiusTL = radius, smoothnessAsPercentTL = smoothness,
                cornerRadiusTR = radius, smoothnessAsPercentTR = smoothness,
                cornerRadiusBL = 0.dp, smoothnessAsPercentBL = 0,
                cornerRadiusBR = 0.dp, smoothnessAsPercentBR = 0
            )
            else -> AbsoluteSmoothCornerShape(
                cornerRadiusTL = 0.dp, smoothnessAsPercentTL = 0,
                cornerRadiusTR = 0.dp, smoothnessAsPercentTR = 0,
                cornerRadiusBL = radius, smoothnessAsPercentBL = smoothness,
                cornerRadiusBR = radius, smoothnessAsPercentBR = smoothness
            )
        }
    }
}
